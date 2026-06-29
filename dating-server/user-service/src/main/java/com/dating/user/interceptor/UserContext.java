package com.dating.user.interceptor;

import io.grpc.Context;
import io.grpc.Metadata;

/**
 * gRPC 请求上下文（design §5.1）。
 * 调用方（mobile-gateway）通过 Metadata 注入 x-user-id / x-device-id / x-trace-id，
 * 由 {@link UserContextServerInterceptor} 读出后写入 gRPC Context + MDC。
 *
 * 注意：app_name 与目标 user_id 走 proto 请求体，不在 Metadata。
 * 身份解析类 RPC（ResolveOrCreate*）此时尚无 userId，callerUserId 可能为 null。
 */
public final class UserContext {

    public static final Metadata.Key<String> USER_ID_KEY =
            Metadata.Key.of("x-user-id", Metadata.ASCII_STRING_MARSHALLER);
    public static final Metadata.Key<String> DEVICE_ID_KEY =
            Metadata.Key.of("x-device-id", Metadata.ASCII_STRING_MARSHALLER);
    public static final Metadata.Key<String> TRACE_ID_KEY =
            Metadata.Key.of("x-trace-id", Metadata.ASCII_STRING_MARSHALLER);

    public static final Context.Key<Long>   USER_ID_CTX_KEY   = Context.key("user-id");
    public static final Context.Key<String> DEVICE_ID_CTX_KEY = Context.key("device-id");
    public static final Context.Key<String> TRACE_ID_CTX_KEY  = Context.key("trace-id");

    private UserContext() {}

    /** 调用方 userId；身份解析阶段可能为 null（design §5.1） */
    public static Long callerUserId() {
        Long id = USER_ID_CTX_KEY.get();
        return id != null && id > 0 ? id : null;
    }

    public static String deviceId() {
        return DEVICE_ID_CTX_KEY.get();
    }

    public static String traceId() {
        return TRACE_ID_CTX_KEY.get();
    }
}
