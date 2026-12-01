"""MCP 工具和 LangChain 工具共用的业务函数。

为什么单独抽这一层：
同样的能力有两个入口——
  ① 智能客服的 Agent（LangChain @tool，给模型调）
  ② 给 Claude Desktop 用的 MCP Server（给外部客户端调）
两边如果各写一遍，改一个地方忘了另一个，
就会出现「客服查得到、MCP 查不到」这种最难查的问题。

这里只保留纯粹的 async 函数，返回值是 dict，
谁要谁自己包装（Agent 转成 JSON 字符串，MCP 直接序列化）。
"""

import logging

from app.infra.java_client import java_client
from app.modules.rag import service as rag_service

logger = logging.getLogger(__name__)

TOP_K = 4


async def search_knowledge(query: str, shop_id: int | None = None) -> dict:
    """在店铺、探店笔记、用户评论、优惠券里做语义检索。"""
    logger.info("知识检索: query=%r shop_id=%s", query, shop_id)
    try:
        docs = await rag_service.search(query, shop_id=shop_id, top_k=TOP_K)
    except Exception as exc:
        logger.exception("检索失败")
        return {"error": f"检索失败: {exc}"}

    if not docs:
        return {"results": [], "hint": "没有检索到相关内容，换个说法再试一次"}
    return {"results": docs}


async def get_shop(shop_id: int) -> dict:
    """按 id 查店铺详情：名称、商圈、地址、人均、评分、营业时间。"""
    logger.info("查询店铺: shop_id=%s", shop_id)
    try:
        return await java_client.get_shop(shop_id)
    except Exception as exc:
        logger.exception("查询店铺失败")
        return {"error": f"查询店铺失败: {exc}"}


async def list_vouchers(shop_id: int) -> dict:
    """查某家店当前在售的优惠券：面额、售价、规则、库存、有效期。"""
    logger.info("查询优惠券: shop_id=%s", shop_id)
    try:
        return {"vouchers": await java_client.list_vouchers(shop_id)}
    except Exception as exc:
        logger.exception("查询优惠券失败")
        return {"error": f"查询优惠券失败: {exc}"}


async def get_blog(blog_id: int) -> dict:
    """按 id 查探店笔记原文。"""
    logger.info("查询笔记: blog_id=%s", blog_id)
    try:
        return await java_client.get_blog(blog_id)
    except Exception as exc:
        logger.exception("查询笔记失败")
        return {"error": f"查询笔记失败: {exc}"}