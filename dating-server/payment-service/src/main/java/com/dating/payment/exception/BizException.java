package com.dating.payment.exception;

import com.dating.payment.constant.ErrorCode;
import lombok.Getter;

@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public static BizException of(ErrorCode errorCode) {
        return new BizException(errorCode);
    }

    /** gRPC 响应时直接取 int code */
    public int getCode() {
        return errorCode.getCode();
    }
}
