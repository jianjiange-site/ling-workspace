package com.dating.mobilegateway.exception;

import lombok.Getter;

/**
 * 网关业务异常（design §5.6）。
 * 携带最终对外的 code / message / httpStatus：
 *   - 网关自身错误：用 ErrorCodes 构造（10500+ 段位）；
 *   - 下游 gRPC 业务错误（BaseResponse.code≠0，user-service 10001–10499 段位）：
 *     用 {@link #upstream} 透传原始 code/message，看码即知归属（design §5.6 段位约定）。
 * gRPC StatusRuntimeException 同样在 client/ 层捕获后转本异常，业务代码不接触 gRPC 类型。
 */
@Getter
public class BizException extends RuntimeException {

    private final int code;
    private final int httpStatus;

    public BizException(ErrorCodes errorCode) {
        this(errorCode, errorCode.getMessage());
    }

    public BizException(ErrorCodes errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
        this.httpStatus = errorCode.getHttpStatus();
    }

    private BizException(int code, int httpStatus, String message) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public static BizException of(ErrorCodes errorCode) {
        return new BizException(errorCode);
    }

    /** 透传下游业务错误码/文案（HTTP 200 + body code），保留来源服务段位 */
    public static BizException upstream(int code, String message) {
        return new BizException(code, 200, message);
    }
}
