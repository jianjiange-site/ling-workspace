package com.dating.mobilegateway.common;

import com.dating.mobilegateway.exception.ErrorCodes;
import lombok.Data;

import java.io.Serializable;

/**
 * 统一响应包装 {code, message, data}（design §5.6）。
 * HTTP status 默认 200，鉴权/限流/系统异常由 GlobalExceptionHandler 升 HTTP 状态。
 */
@Data
public class Result<T> implements Serializable {

    private int    code;
    private String message;
    private T      data;
    /** 系统异常时回传，便于 Loki 按 traceId 聚合（design §5.7） */
    private String traceId;

    public static <T> Result<T> ok(T data) {
        Result<T> r = new Result<>();
        r.code = ErrorCodes.OK.getCode();
        r.message = ErrorCodes.OK.getMessage();
        r.data = data;
        return r;
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String message) {
        Result<T> r = new Result<>();
        r.code = code;
        r.message = message;
        return r;
    }

    public static <T> Result<T> fail(ErrorCodes ec) {
        return fail(ec.getCode(), ec.getMessage());
    }
}
