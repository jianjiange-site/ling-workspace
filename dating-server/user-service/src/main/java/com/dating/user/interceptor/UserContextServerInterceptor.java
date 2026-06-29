package com.dating.user.interceptor;

import io.grpc.*;
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor;
import org.slf4j.MDC;

import java.util.UUID;

/**
 * 全局 gRPC ServerInterceptor（design §5.1 / 落地清单 §4）。
 * 从 Metadata 读取 x-user-id / x-device-id / x-trace-id，注入 gRPC Context 与 MDC。
 * trace 缺失时生成 UUID，保证每条请求可追踪。
 */
@GrpcGlobalServerInterceptor
public class UserContextServerInterceptor implements ServerInterceptor {

    @Override
    public <Q, R> ServerCall.Listener<Q> interceptCall(
            ServerCall<Q, R> call, Metadata headers, ServerCallHandler<Q, R> next) {

        long userId = parseUserId(headers.get(UserContext.USER_ID_KEY));
        String deviceId = headers.get(UserContext.DEVICE_ID_KEY);
        String traceId  = headers.get(UserContext.TRACE_ID_KEY);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }

        MDC.put("userId", String.valueOf(userId));
        MDC.put("traceId", traceId);
        if (deviceId != null) MDC.put("deviceId", deviceId);

        Context ctx = Context.current()
                .withValue(UserContext.USER_ID_CTX_KEY, userId)
                .withValue(UserContext.DEVICE_ID_CTX_KEY, deviceId)
                .withValue(UserContext.TRACE_ID_CTX_KEY, traceId);
        try {
            return Contexts.interceptCall(ctx, call, headers, next);
        } finally {
            MDC.clear();
        }
    }

    private static long parseUserId(String raw) {
        if (raw == null || raw.isBlank()) return 0L;
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
