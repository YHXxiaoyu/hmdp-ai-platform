package com.hmdp.common;

import com.hmdp.common.exception.ErrorCode;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 统一响应结构。
 *
 * 字段：
 *   code     业务码，200 为成功
 *   success  兼容老前端：它们只看这个字段
 *   errorMsg 失败原因
 *   data     业务数据
 *   total    分页总数
 */
@Data
@NoArgsConstructor
public class Result {

    private Integer code;
    private Boolean success;
    private String errorMsg;
    private Object data;
    private Long total;

    private Result(Integer code, Boolean success, String errorMsg, Object data, Long total) {
        this.code = code;
        this.success = success;
        this.errorMsg = errorMsg;
        this.data = data;
        this.total = total;
    }

    public static Result ok() {
        return new Result(ErrorCode.OK.getCode(), true, null, null, null);
    }

    public static Result ok(Object data) {
        return new Result(ErrorCode.OK.getCode(), true, null, data, null);
    }

    public static Result ok(List<?> data, Long total) {
        return new Result(ErrorCode.OK.getCode(), true, null, data, total);
    }

    /**
     * 旧代码沿用的简化失败。
     * 没有具体错误码时统一按 400 处理，后续可以逐步换成 fail(ErrorCode)。
     */
    public static Result fail(String errorMsg) {
        return new Result(ErrorCode.BAD_REQUEST.getCode(), false, errorMsg, null, null);
    }

    public static Result fail(int code, String errorMsg) {
        return new Result(code, false, errorMsg, null, null);
    }

    public static Result fail(ErrorCode errorCode) {
        return new Result(errorCode.getCode(), false, errorCode.getMessage(), null, null);
    }
}