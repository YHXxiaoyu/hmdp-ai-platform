package com.hmdp.common.exception;

/**
 * 调用 Python AI 服务失败（连不上、返回错误、降级异常等）。
 */
public class AiServiceException extends RuntimeException {

    public AiServiceException(String message) {
        super(message);
    }
}