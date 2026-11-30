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


settings = Settings()