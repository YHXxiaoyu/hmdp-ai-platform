package com.hmdp.common.exception;

import com.hmdp.common.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class WebExceptionAdvice {

    /** AI 服务异常：把 Python 返回的原因透传给前端 */
    @ExceptionHandler(AiServiceException.class)
    public Result handleAiServiceException(AiServiceException e) {
        log.warn("AI 服务调用失败: {}", e.getMessage());
        return Result.fail(e.getMessage());
    }

    @ExceptionHandler(RuntimeException.class)
    public Result handleRuntimeException(RuntimeException e) {
        log.error(e.toString(), e);
        return Result.fail("服务器异常");
    }
}