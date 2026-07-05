package com.dating.match.interceptor;

import io.grpc.Context;
import io.grpc.Metadata;

/**
 * gRPC 请求级用户上下文。x-user-id 由 GrpcUserInterceptor 从 Metadata 注入。
 */
public final class UserContext {

    public static final Metadata.Key<String> USER_ID_KEY =
            Metadata.Key.of("x-user-id", Metadata.ASCII_STRING_MARSHALLER);

    public static final Context.Key<Long> USER_ID_CTX_KEY = Context.key("userId");

    private UserContext() {
    }

    /** 当前请求 userId；未注入返回 0 */
    public static long currentUserId() {
        Long userId = USER_ID_CTX_KEY.get();
        return userId == null ? 0L : userId;
    }
}
