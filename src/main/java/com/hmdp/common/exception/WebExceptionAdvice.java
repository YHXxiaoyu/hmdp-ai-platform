package com.hmdp.common.exception;

import com.hmdp.common.Result;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 全局异常处理。
 *
 * 原则：
 * 1. 预期内的错误（业务异常、参数错误）按 warn 记录，不打堆栈
 * 2. 预期外的错误按 error 记录，带完整堆栈（日志已有 traceId）
 * 3. 对外只返回 Result，不把异常类名、SQL 之类的内部信息暴露给前端
 */
@Slf4j
@RestControllerAdvice
public class WebExceptionAdvice {

    /** 业务异常：错误码是设计好的，不算故障 */
    @ExceptionHandler(BizException.class)
    public Result handleBiz(BizException e) {
        log.warn("业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** AI 服务异常：把 Python 返回的原因透传给前端 */
    @ExceptionHandler(AiServiceException.class)
    public Result handleAiServiceException(AiServiceException e) {
        log.warn("AI 服务调用失败: {}", e.getMessage());
        return Result.fail(ErrorCode.AI_SERVICE_UNAVAILABLE.getCode(), e.getMessage());
    }

    /** @RequestBody 上的 @Valid 校验失败（JSON 里字段不合规） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result handleBodyValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("；"));
        log.warn("请求体校验失败: {}", msg);
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), msg);
    }

    /** query 参数绑定到对象时的校验失败 */
    @ExceptionHandler(BindException.class)
    public Result handleBind(BindException e) {
        String msg = e.getFieldErrors().stream()
                .map(this::formatFieldError)
                .collect(Collectors.joining("；"));
        log.warn("参数绑定校验失败: {}", msg);
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), msg);
    }

    /** 方法参数上的约束（@Validated + @RequestParam 上的 @Pattern / @Min 等） */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result handleConstraint(ConstraintViolationException e) {
        String msg = e.getConstraintViolations().stream()
                .map(this::formatConstraint)
                .collect(Collectors.joining("；"));
        log.warn("方法参数校验失败: {}", msg);
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), msg);
    }

    /** Spring 6.1+ 内置的方法参数校验异常 */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public Result handleMethodValidation(HandlerMethodValidationException e) {
        String msg = e.getAllErrors().stream()
                .map(err -> err.getDefaultMessage())
                .filter(Objects::nonNull)
                .collect(Collectors.joining("；"));
        if (msg.isBlank()) {
            msg = ErrorCode.BAD_REQUEST.getMessage();
        }
        log.warn("方法参数校验失败: {}", msg);
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), msg);
    }

    /** 少传了必填参数 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result handleMissingParam(MissingServletRequestParameterException e) {
        log.warn("缺少请求参数: {}", e.getParameterName());
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), "缺少参数: " + e.getParameterName());
    }

    /** 参数类型不对，例如 /shop/abc 想把 abc 转成 Long */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        log.warn("参数类型不匹配: name={}, value={}", e.getName(), e.getValue());
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), "参数格式不正确: " + e.getName());
    }

    /** 请求体不是合法 JSON */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result handleNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体解析失败: {}", e.getMessage());
        return Result.fail(ErrorCode.BAD_REQUEST.getCode(), "请求体不是合法的 JSON");
    }

    /** 405：例如用 GET 调了只支持 POST 的接口 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方法不支持: {}", e.getMessage());
        return Result.fail(ErrorCode.METHOD_NOT_ALLOWED);
    }

    /** 404：访问了不存在的静态资源 */
    @ExceptionHandler(NoResourceFoundException.class)
    public Result handleNoResource(NoResourceFoundException e) {
        log.warn("资源不存在: {}", e.getResourcePath());
        return Result.fail(ErrorCode.NOT_FOUND.getCode(), "资源不存在: " + e.getResourcePath());
    }

    /** 唯一索引冲突：通常是重复提交或幂等没做好 */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result handleDuplicateKey(DuplicateKeyException e) {
        log.warn("唯一索引冲突: {}", e.getMostSpecificCause().getMessage());
        return Result.fail(ErrorCode.CONFLICT);
    }

    /** 兜底：没预料到的异常，必须打完整堆栈 */
    @ExceptionHandler(Exception.class)
    public Result handleException(Exception e) {
        log.error("未处理的异常", e);
        return Result.fail(ErrorCode.INTERNAL_ERROR);
    }

    private String formatFieldError(FieldError error) {
        return error.getField() + ": " + error.getDefaultMessage();
    }

    private String formatConstraint(ConstraintViolation<?> violation) {
        String path = violation.getPropertyPath().toString();
        int dot = path.lastIndexOf('.');
        String field = dot >= 0 ? path.substring(dot + 1) : path;
        return field + ": " + violation.getMessage();
    }
}