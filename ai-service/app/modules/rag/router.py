import asyncio

from fastapi import APIRouter, Depends

from app.core.security import require_internal_token
from app.modules.rag import service
from app.modules.rag.schema import SearchRequest

router = APIRouter(
    prefix="/internal/v1/rag",
    tags=["rag"],
    dependencies=[Depends(require_internal_token)],
)


@router.post("/search")
async def search(req: SearchRequest) -> dict:
    hits = await service.search(
        req.query,
        shop_id=req.shop_id,
        doc_types=req.doc_types,
        top_k=req.top_k,
    )
    return {"success": True, "data": hits}


@router.get("/stats")
async def rag_stats() -> dict:
    data = await asyncio.to_thread(service.stats)
    return {"success": True, "data": data}