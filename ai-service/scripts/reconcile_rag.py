"""对账：业务库条数 vs 向量库分块数。

灌库/增量更新之后跑一遍，能第一时间发现「数据没进去」的问题。

检查项：
    shop    分块数 == 店铺数        （店铺文本短，一店一块）
    voucher 分块数 == 券总数        （券文本短，一券一块）
    blog    分块数 >= 笔记数        （长笔记会切多块，只能判断下界）
    覆盖    每家店至少有一个分块

评论只报数量不对账：入库是抽样（每篇最多 20 条），没有可靠对照值。

用法：
    cd ai-service
    .venv/Scripts/python.exe scripts/reconcile_rag.py
"""

import asyncio
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.core.config import settings  # noqa: E402
from app.infra.java_client import java_client  # noqa: E402
from app.modules.rag import service  # noqa: E402
from app.modules.rag.service import PAGE_SIZE  # noqa: E402

from pymilvus import MilvusClient  # noqa: E402


async def fetch_all(fetcher) -> list[dict]:
    """和 service._fetch_all 同一个写法，这里单独写一份避免依赖私有函数。"""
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


def vector_shop_ids() -> set[int]:
    """向量库里出现过 shop_id 集合。"""
    client = MilvusClient(
        uri=f"http://{settings.milvus_host}:{settings.milvus_port}",
        db_name=settings.milvus_database,
    )
    rows = client.query(
        collection_name=settings.milvus_collection,
        filter="",
        output_fields=["shop_id"],
        limit=16384,
    )
    return {int(row["shop_id"]) for row in rows}


async def main() -> None:
    lines: list[str] = []
    problems = 0

    shops = await fetch_all(java_client.list_shops)
    blogs = await fetch_all(java_client.list_blogs)

    voucher_total = 0
    for shop in shops:
        voucher_total += len(await java_client.list_vouchers(shop["id"]))

    vector_stats = service.stats()

    def check(name: str, actual: int, expected: int, op: str = "==") -> None:
        nonlocal problems
        ok = actual == expected if op == "==" else actual >= expected
        if not ok:
            problems += 1
        lines.append(
            f"[{'OK  ' if ok else 'WARN'}] {name:24s} 向量库={actual:<6d} 业务库={expected:<6d} ({op})"
        )

    check("shop 分块", vector_stats["shop"], len(shops), "==")
    check("voucher 分块", vector_stats["voucher"], voucher_total, "==")
    check("blog 分块", vector_stats["blog"], len(blogs), ">=")

    covered = vector_shop_ids()
    missing = [s["id"] for s in shops if s["id"] not in covered]
    if missing:
        problems += 1
        lines.append(f"[WARN] {'店铺覆盖':24s} 这些店铺没有任何分块: {missing}")
    else:
        lines.append(f"[OK  ] {'店铺覆盖':24s} {len(shops)} 家店都有分块")

    lines.append(
        f"[INFO] {'comment 分块':24s} 向量库={vector_stats['comment']:<6d}（抽样入库，不做对账）"
    )
    lines.append(f"[INFO] {'总计':24s} {sum(vector_stats.values())} 个分块")

    text = "\n".join(lines)
    print(text.encode("ascii", "replace").decode())

    result_file = Path(__file__).resolve().parent.parent / "evals" / "last_reconcile.txt"
    result_file.write_text(text + "\n", encoding="utf-8")
    print(f"\n详细结果已写入 {result_file}")

    await java_client.close()


if __name__ == "__main__":
    asyncio.run(main())
