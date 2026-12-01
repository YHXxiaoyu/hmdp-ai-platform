from pydantic import BaseModel, ConfigDict, Field


class SearchRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    query: str = Field(min_length=1, max_length=200)
    shop_id: int | None = Field(default=None, alias="shopId")
    doc_types: list[str] | None = Field(default=None, alias="docTypes")
    top_k: int = Field(default=5, ge=1, le=20, alias="topK")