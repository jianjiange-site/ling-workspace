package com.dating.mobilegateway.context;

/**
 * 请求级上下文（design §5.1 / §5.7）。
 * JwtAuthFilter 验签后写入 userId/deviceId；TraceIdFilter 写入 traceId。
 * 虚拟线程下每请求一线程，ThreadLocal 安全；Filter finally 必须 clear()。
 *
 * 下游传递：GrpcClientMetadataInterceptor 从这里取值塞进 gRPC Metadata
 * （x-user-id / x-device-id / x-trace-id），下游不感知 token（design §5.1）。
 */
public final class RequestContext {

    private record Ctx(Long userId, String deviceId, String traceId) {}

    private static final ThreadLocal<Ctx> HOLDER = new ThreadLocal<>();

    private RequestContext() {}

    public static void setTrace(String traceId) {
        Ctx c = HOLDER.get();
        HOLDER.set(new Ctx(c == null ? null : c.userId(), c == null ? null : c.deviceId(), traceId));
    }

    public static void setUser(Long userId, String deviceId) {
        Ctx c = HOLDER.get();
        HOLDER.set(new Ctx(userId, deviceId, c == null ? null : c.traceId()));
    }

    public static Long userId() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.userId();
    }

    public static String deviceId() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.deviceId();
    }

    public static String traceId() {
        Ctx c = HOLDER.get();
        return c == null ? null : c.traceId();
    }

    /** 已登录用户 id；未登录抛 401（鉴权后接口用） */
    public static long requireUserId() {
        Long id = userId();
        if (id == null || id <= 0) {
            throw new com.dating.mobilegateway.exception.BizException(
                    com.dating.mobilegateway.exception.ErrorCodes.UNAUTHENTICATED);
        }
        return id;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
