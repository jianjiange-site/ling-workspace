package com.dating.user.exception;

import lombok.Getter;

/**
 * 业务异常。grpc 层捕获后写入响应的 BaseResponse.code（design §5.8）。
 * 与 post-service 一致：业务错误经响应体 code 返回，gRPC status 保持 OK。
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCodes errorCode;

    public BizException(ErrorCodes errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BizException(ErrorCodes errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public static BizException of(ErrorCodes errorCode) {
        return new BizException(errorCode);
    }

    public int getCode() {
        return errorCode.getCode();
    }
}
