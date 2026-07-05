package com.dating.mobilegateway.interceptor;

import io.grpc.Metadata;

/**
 * gRPC Metadata key 约定（design §5.1，与 user-service UserContext 对齐）。
 * x-user-id / x-device-id / x-trace-id 走 Metadata；app_name 与目标 user_id 走 proto 请求体。
 */
public final class GrpcMetadataKeys {

    public static final Metadata.Key<String> USER_ID =
            Metadata.Key.of("x-user-id", Metadata.ASCII_STRING_MARSHALLER);
    public static final Metadata.Key<String> DEVICE_ID =
            Metadata.Key.of("x-device-id", Metadata.ASCII_STRING_MARSHALLER);
    public static final Metadata.Key<String> TRACE_ID =
            Metadata.Key.of("x-trace-id", Metadata.ASCII_STRING_MARSHALLER);

    private GrpcMetadataKeys() {}
}
