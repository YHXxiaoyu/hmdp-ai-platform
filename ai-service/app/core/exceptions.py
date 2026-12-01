"""领域异常：Service 只抛这些，不碰 HTTP。"""


class ApplicationError(Exception):
    """可预期的业务错误，默认对应 HTTP 400。"""

    def __init__(self, message: str, status_code: int = 400) -> None:
        super().__init__(message)
        self.message = message
        self.status_code = status_code

class DownstreamError(ApplicationError):
    """Python 的下游（模型、数据库、向量库）出问题，调用方可重试。"""

    def __init__(self, message: str) -> None:
        super().__init__(message, status_code=502)

class ConfigError(ApplicationError):
    """服务端配置缺失（如没配 API Key），属于服务自身问题，HTTP 500。"""

    def __init__(self, message: str) -> None:
        super().__init__(message, status_code=500)