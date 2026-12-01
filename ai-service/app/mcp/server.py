"""给 Claude Desktop 用的 MCP Server。

只暴露只读能力：检索、查店铺、查券、查笔记。
写入类操作（下单、发券、改库存）不放这里——
MCP 是外部客户端的入口，不该有副作用。
"""

import logging

from fastmcp import FastMCP

from app.tools import business

logger = logging.getLogger(__name__)

mcp = FastMCP("hmdp-business")


@mcp.tool
async def search_knowledge(query: str, shop_id: int | None = None) -> dict:
    """在店铺、探店笔记、用户评论、优惠券里做语义检索。

    Args:
        query: 一句能独立看懂的完整问题，例如「海底捞有没有优惠券」。
        shop_id: 已知店铺 id 时填上，只在这家店范围内检索。
    """
    return await business.search_knowledge(query, shop_id)


@mcp.tool
async def get_shop(shop_id: int) -> dict:
    """按 id 查店铺详情：名称、商圈、地址、人均消费、评分、营业时间。

    Args:
        shop_id: 店铺 id，可以从 search_knowledge 的结果里拿到。
    """
    return await business.get_shop(shop_id)


@mcp.tool
async def list_vouchers(shop_id: int) -> dict:
    """查某家店当前在售的优惠券：面额、售价、使用规则、库存、有效期。

    Args:
        shop_id: 店铺 id，可以从 search_knowledge 的结果里拿到。
    """
    return await business.list_vouchers(shop_id)


@mcp.tool
async def get_blog(blog_id: int) -> dict:
    """按 id 查探店笔记的完整正文。

    Args:
        blog_id: 笔记 id，可以从 search_knowledge 的结果里拿到。
    """
    return await business.get_blog(blog_id)