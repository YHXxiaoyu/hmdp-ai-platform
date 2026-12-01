from fastapi import APIRouter, Depends

from app.core.security import require_internal_token
from app.modules.skill import service
from app.modules.skill.schema import SkillRunRequest

router = APIRouter(
    prefix="/internal/v1/skill",
    tags=["skill"],
    dependencies=[Depends(require_internal_token)],
)


@router.post("/run")
async def run_skill(req: SkillRunRequest) -> dict:
    data = await service.run_skill(req.skill_code, req.params)
    return {"success": True, "data": data}