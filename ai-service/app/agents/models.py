"""模型工厂：DeepSeek / DashScope 都是 OpenAI 兼容协议，换环境变量就能切换。"""

from langchain_openai import ChatOpenAI

from app.core.config import settings


def build_chat_model(*, streaming: bool = True) -> ChatOpenAI:
    """创建聊天模型。

    timeout 必须设：不设的话网络卡住会把整条链路拖死。
    max_retries=0：重试交给上层，否则一次请求可能挂三倍时间。
    """
    if not settings.model_api_key or settings.model_api_key == "change-me":
        raise RuntimeError("未配置 MODEL_API_KEY，请在 .env 中填写")

    return ChatOpenAI(
        model=settings.model_name,
        api_key=settings.model_api_key,
        base_url=settings.model_base_url,
        timeout=settings.model_timeout,
        max_retries=0,
        disable_streaming=not streaming,
    )