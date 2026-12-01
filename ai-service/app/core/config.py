"""应用配置：全部从环境变量 / .env 读取，代码里不写死地址和密码。"""

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
    )

    # 服务自身
    app_name: str = "hmdp-ai-service"
    app_host: str = "127.0.0.1"
    app_port: int = 8000

    # 调用 Java 内部接口
    java_base_url: str = "http://127.0.0.1:8083"
    internal_token: str = "change-me"

    # RabbitMQ
    rabbitmq_host: str = "127.0.0.1"
    rabbitmq_port: int = 5672
    rabbitmq_user: str = "hmdp"
    rabbitmq_password: str = "change-me"
    rabbitmq_vhost: str = "/hmdp"

    # Milvus
    milvus_host: str = "127.0.0.1"
    milvus_port: int = 19530
    milvus_database: str = "hmdp"
    milvus_collection: str = "hmdp_doc"

    # PostgreSQL（AI 库）
    postgres_host: str = "127.0.0.1"
    postgres_port: int = 5432
    postgres_user: str = "hmdp_ai"
    postgres_password: str = "change-me"
    postgres_database: str = "hmdp_ai"

    # 大模型（OpenAI 兼容接口：DashScope / DeepSeek 都走这个协议）
    model_api_key: str = ""
    model_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    model_name: str = "qwen-plus"
    model_timeout: float = 60.0

    # 向量化（单独配：DeepSeek 没有 embedding 接口，不能和 model_base_url 混用）
    embedding_api_key: str = ""          # 留空则复用 model_api_key
    embedding_base_url: str = "https://dashscope.aliyuncs.com/compatible-mode/v1"
    embedding_model: str = "text-embedding-v3"
    embedding_dim: int = 1024            # 必须和 Milvus 集合的 dim 一致
    embedding_batch_size: int = 10       # DashScope text-embedding-v3 单次最多 10 条


settings = Settings()