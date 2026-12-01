"""客服 Agent 的工具。

业务逻辑在 app/tools/business.py，MCP Server 用的是同一批函数。
这里只负责两件事：给模型看的工具说明，以及把 dict 转成 JSON 字符串。
"""

import json

from langchain_core.tools import tool

from app.tools import business


def _dumps(data: dict) -> str:
    """工具返回值统一转 JSON 字符串，模型读起来最稳。"""
    return json.dumps(data, ensure_ascii=False)


@tool
async def search_knowledge(query: str, shop_id: int | None = None) -> str:
    """在店铺、探店笔记、用户评论、优惠券里做语义检索。

    用户问「哪家好吃」「有什么推荐」这类没有明确目标的问题时用这个。
    返回结果里带 shopId，拿到后可以再调 get_shop / list_vouchers 查详情。

    Args:
        query: 一句能独立看懂的完整问题。多轮对话里用户只说「那家店」「还有呢」时，
            必须结合上文补全，例如「海底捞水晶城店有没有优惠券」，不要把半句直接当 query。
        shop_id: 已知店铺 id 时填上，只在这家店范围内检索。
    """
    return _dumps(await business.search_knowledge(query, shop_id))


@tool
async def get_shop(shop_id: int) -> str:
    """按 id 查店铺详情：名称、商圈、地址、人均消费、评分、营业时间。

    Args:
        shop_id: 店铺 id，可以从 search_knowledge 的结果里拿到。
    """
    return _dumps(await business.get_shop(shop_id))


@tool
async def list_vouchers(shop_id: int) -> str:
    """查某家店当前在售的优惠券：面额、售价、使用规则、库存、有效期。

    Args:
        shop_id: 店铺 id，可以从 search_knowledge 的结果里拿到。
    """
    return _dumps(await business.list_vouchers(shop_id))


@tool
async def get_blog(blog_id: int) -> str:
    """按 id 查探店笔记的完整正文。

    Args:
        blog_id: 笔记 id，可以从 search_knowledge 的结果里拿到。
    """
    return _dumps(await business.get_blog(blog_id))