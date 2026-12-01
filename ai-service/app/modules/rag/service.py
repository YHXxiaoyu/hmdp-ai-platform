"""RAG：把店铺 / 笔记 / 评论 / 券写成向量，以及按语义检索。"""

import asyncio
import logging
import time

from app.infra.embedding import embedding_client
from app.infra.java_client import java_client
from app.infra.milvus_client import milvus_store
from app.modules.rag.chunker import split_text

logger = logging.getLogger(__name__)

DOC_SHOP = "shop"
DOC_BLOG = "blog"
DOC_COMMENT = "comment"
DOC_VOUCHER = "voucher"

CHUNK_SIZE = 500
CHUNK_OVERLAP = 50
PAGE_SIZE = 100          # 每次从 Java 拉多少条
COMMENTS_PER_BLOG = 20   # 每篇笔记最多取多少条评论
INSERT_BATCH = 500       # 每次写入 Milvus 多少行


# ┈┈┈┈┈┈ 把业务对象拼成自然语言 ┈┈┈┈┈┈
# 这一步很关键：向量只认文字，字段名（avgPrice）对模型毫无意义，
# 必须写成「人均消费：80 元」这种句子，检索时才可能被「人均多少钱」命中。


def _shop_text(shop: dict) -> str:
    score = (shop.get("score") or 0) / 10
    return "\n".join([
        f"店铺名称：{shop.get('name') or '未命名'}",
        f"所在商圈：{shop.get('area') or '未填写'}",
        f"地址：{shop.get('address') or '未填写'}",
        f"人均消费：{shop.get('avgPrice') or 0} 元",
        f"评分：{score:.1f} 分",
        f"营业时间：{shop.get('openHours') or '未填写'}",
        f"累计销量：{shop.get('sold') or 0}",
        f"评论数量：{shop.get('comments') or 0}",
    ])


def _voucher_text(voucher: dict) -> str:
    pay = (voucher.get("payValue") or 0) / 100
    actual = (voucher.get("actualValue") or 0) / 100
    lines = [
        f"优惠券：{voucher.get('title') or '未命名'}",
        f"副标题：{voucher.get('subTitle') or '无'}",
        f"售价 {pay:.0f} 元，可抵扣 {actual:.0f} 元",
    ]
    if voucher.get("rules"):
        lines.append(f"使用规则：{voucher['rules']}")
    if voucher.get("stock") is not None:
        lines.append(f"剩余库存：{voucher['stock']}")
    if voucher.get("beginTime") and voucher.get("endTime"):
        lines.append(f"有效期：{voucher['beginTime']} 至 {voucher['endTime']}")
    return "\n".join(lines)


def _blog_header(shop_name: str, blog_title: str) -> str:
    """每篇笔记 / 评论共享的上下文行。

    拼到**每一块**的开头，而不只是第一块：
    长文切分后，第二块起就脱离了标题和店名，搜「这家店的笔记说了什么」时召不回来。
    """
    return f"店铺：{shop_name}｜笔记标题：{blog_title or '无标题'}"


# ┈┈┈┈┈┈ 第一阶段：收集 ┈┈┈┈┈┈


async def _fetch_all(fetcher) -> list[dict]:
    """按 id 游标把 Java 的数据拉完。"""
    result: list[dict] = []
    after_id = 0
    while True:
        batch = await fetcher(after_id=after_id, size=PAGE_SIZE)
        if not batch:
            break
        result.extend(batch)
        after_id = batch[-1]["id"]
        if len(batch) < PAGE_SIZE:
            break
    return result


async def _collect_documents() -> list[dict]:
    """把所有要入库的文档拼好，但不嵌入——嵌入留到最后统一批量做。"""
    docs: list[dict] = []

    shops = await _fetch_all(java_client.list_shops)
    logger.info("拉到店铺 %d 家", len(shops))
    shop_names = {shop["id"]: shop.get("name") or "未知店铺" for shop in shops}
    for shop in shops:
        docs.append({
            "type": DOC_SHOP,
            "shop_id": shop["id"],
            "text": _shop_text(shop),
        })

    blogs = await _fetch_all(java_client.list_blogs)
    logger.info("拉到笔记 %d 篇", len(blogs))
    for blog in blogs:
        shop_id = blog.get("shopId") or 0
        header = _blog_header(shop_names.get(shop_id, "未知店铺"), (blog.get("title") or "").strip())

        docs.append({
            "type": DOC_BLOG,
            "shop_id": shop_id,
            "text": f"{header}\n{(blog.get('content') or '').strip()}",
        })

        comments = await java_client.list_comments(blog["id"], limit=COMMENTS_PER_BLOG)
        # 一篇笔记的评论合成一块，而不是每条一块：
        # 单条评论只有十几个字，语义上跟任何查询都「有点像」，
        # 几百条会直接霸占 top-k；聚合后既保留社会证明，又不制造噪声。
        snippets = [(c.get("content") or "").strip() for c in comments]
        snippets = [s for s in snippets if s]
        if snippets:
            docs.append({
                "type": DOC_COMMENT,
                "shop_id": shop_id,
                "text": f"{header}\n用户评论摘录：" + "；".join(snippets),
            })

    for shop in shops:
        header = f"店铺：{shop.get('name') or '未知店铺'}"
        for voucher in await java_client.list_vouchers(shop["id"]):
            docs.append({
                "type": DOC_VOUCHER,
                "shop_id": shop["id"],
                "text": f"{header}\n{_voucher_text(voucher)}",
            })

    return docs


# ┈┈┈┈┈┈ 第二阶段：切分 → 批量嵌入 → 批量写入 ┈┈┈┈┈┈


async def ingest() -> dict:
    """把业务数据全量灌进向量库。

    每次先清空同类旧数据再写，重复执行结果一致（幂等）。

    为什么分成三步而不是「边查边灌」：
    切分和函数调用是解耦的两件事。先切完再一次性嵌入，
    embedding 接口一次能带 10 条文本，调用次数直接降到 1/10。
    """
    started = time.perf_counter()
    stats = {DOC_SHOP: 0, DOC_BLOG: 0, DOC_COMMENT: 0, DOC_VOUCHER: 0}

    for doc_type in stats:
        await asyncio.to_thread(milvus_store.delete_by_type, doc_type)

    docs = await _collect_documents()
    logger.info("待入库文档 %d 条", len(docs))

    # 切分
    rows: list[dict] = []
    now = int(time.time())
    for doc in docs:
        for chunk in split_text(doc["text"], size=CHUNK_SIZE, overlap=CHUNK_OVERLAP):
            rows.append({
                "shop_id": doc["shop_id"],
                "doc_type": doc["type"],
                "content": chunk,
                "created_at": now,
            })
    logger.info("切分后共 %d 个分块", len(rows))
    if not rows:
        stats["total"] = 0
        stats["elapsedSec"] = round(time.perf_counter() - started, 1)
        return stats

    # 批量嵌入（embed() 内部按 EMBEDDING_BATCH_SIZE 分批）
    vectors = await embedding_client.embed([row["content"] for row in rows])
    if len(vectors) != len(rows):
        raise RuntimeError(f"向量条数不匹配: {len(vectors)} != {len(rows)}")

    for row, vector in zip(rows, vectors):
        row["embedding"] = vector

    # 分批写入
    for start in range(0, len(rows), INSERT_BATCH):
        await asyncio.to_thread(milvus_store.insert, rows[start : start + INSERT_BATCH])

    for row in rows:
        stats[row["doc_type"]] += 1

    stats["total"] = len(rows)
    stats["elapsedSec"] = round(time.perf_counter() - started, 1)
    logger.info("RAG 入库完成: %s", stats)
    return stats


# ┈┈┈┈┈┈ 检索 ┈┈┈┈┈┈


async def search(
    query: str,
    *,
    shop_id: int | None = None,
    doc_types: list[str] | None = None,
    top_k: int = 5,
) -> list[dict]:
    vectors = await embedding_client.embed([query])
    if not vectors:
        return []
    return await asyncio.to_thread(
        milvus_store.search,
        vectors[0],
        top_k=top_k,
        shop_id=shop_id,
        doc_types=doc_types,
    )


def stats() -> dict:
    """各类文档当前条数，用来验证灌库结果。"""
    return {
        "shop": milvus_store.count(DOC_SHOP),
        "blog": milvus_store.count(DOC_BLOG),
        "comment": milvus_store.count(DOC_COMMENT),
        "voucher": milvus_store.count(DOC_VOUCHER),
    }