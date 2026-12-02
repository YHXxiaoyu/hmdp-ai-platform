package com.hmdp.common.exception;

import lombok.Getter;

/**
 * 业务异常：错误码 + 提示信息。
 *
 * 业务代码抛出它，由 WebExceptionAdvice 统一转成 Result，
 * 不用在每个 Controller 里写 if/return。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;

    /** 用错误码自带的提示语 */
    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    /** 用自定义提示语，但沿用错误码 */
    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }
}