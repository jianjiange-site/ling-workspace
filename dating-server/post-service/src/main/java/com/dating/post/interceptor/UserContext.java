package com.dating.post.interceptor;

import io.grpc.Context;
import io.grpc.Metadata;

/**
 * gRPC 请求上下文，存储 mobile-gateway 注入的 user_id。
 * 读取：UserContext.currentUserId()
 */
public final class UserContext {

    public static final Metadata.Key<String> USER_ID_KEY =
            Metadata.Key.of("x-user-id", Metadata.ASCII_STRING_MARSHALLER);

    public static final Context.Key<Long> USER_ID_CTX_KEY =
            Context.key("user-id");

    private UserContext() {}

    public static Long currentUserId() {
        return USER_ID_CTX_KEY.get();
    }

    public static Long currentUserIdOrNull() {
        Long id = USER_ID_CTX_KEY.get();
        return id != null && id > 0 ? id : null;
    }
}
