package com.dating.match.interceptor;

import io.grpc.*;
import net.devh.boot.grpc.server.interceptor.GrpcGlobalServerInterceptor;
import org.slf4j.MDC;

/**
 * 全局 gRPC ServerInterceptor：从 Metadata 读取 x-user-id，注入 gRPC Context 和 MDC。
 */
@GrpcGlobalServerInterceptor
public class GrpcUserInterceptor implements ServerInterceptor {

    @Override
    public <Q, R> ServerCall.Listener<Q> interceptCall(
            ServerCall<Q, R> call, Metadata headers, ServerCallHandler<Q, R> next) {

        String raw = headers.get(UserContext.USER_ID_KEY);
        long userId = 0L;
        if (raw != null && !raw.isBlank()) {
            try {
                userId = Long.parseLong(raw);
            } catch (NumberFormatException ignored) {
            }
        }

        MDC.put("userId", String.valueOf(userId));
        Context ctx = Context.current().withValue(UserContext.USER_ID_CTX_KEY, userId);
        return Contexts.interceptCall(ctx, call, headers, next);
    }
}
