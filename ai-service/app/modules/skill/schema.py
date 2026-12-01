from pydantic import BaseModel, ConfigDict, Field


class SkillRunRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    skill_code: str = Field(alias="skillCode")
    params: dict = Field(default_factory=dict)