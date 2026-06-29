package com.dating.post.exception;

import com.dating.post.constant.ErrorCode;
import lombok.Getter;

@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    /** 语义快捷工厂 */
    public static BizException of(ErrorCode errorCode) {
        return new BizException(errorCode);
    }

    public static BizException postNotFound() {
        return new BizException(ErrorCode.POST_NOT_FOUND);
    }

    public static BizException commentNotFound() {
        return new BizException(ErrorCode.COMMENT_NOT_FOUND);
    }

    public static BizException permissionDenied() {
        return new BizException(ErrorCode.PERMISSION_DENIED);
    }

    /** gRPC 响应时直接取 int code */
    public int getCode() {
        return errorCode.getCode();
    }
}
