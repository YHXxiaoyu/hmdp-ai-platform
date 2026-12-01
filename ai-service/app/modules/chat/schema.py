from pydantic import BaseModel, ConfigDict, Field


class ChatRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    thread_id: str = Field(alias="threadId", min_length=1, max_length=64)
    message: str = Field(min_length=1, max_length=1000)
    shop_id: int | None = Field(default=None, alias="shopId")