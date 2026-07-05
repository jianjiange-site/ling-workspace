package com.dating.mobilegateway.interceptor;

import com.dating.mobilegateway.context.RequestContext;
import io.grpc.*;
import org.springframework.stereotype.Component;

/**
 * gRPC 客户端拦截器（design §5.1 / §5.7）。
 * 把网关解析出的 x-user-id / x-device-id / x-trace-id 透传到下游 Metadata，
 * 下游凭此识别调用方，不持有 token。
 *
 * 身份解析类 RPC（登录时）此时尚无 userId，仅透传 trace / device；下游按 0 处理。
 */
@Component
public class GrpcClientMetadataInterceptor implements ClientInterceptor {

    @Override
    public <Q, R> ClientCall<Q, R> interceptCall(
            MethodDescriptor<Q, R> method, CallOptions options, Channel next) {

        return new ForwardingClientCall.SimpleForwardingClientCall<>(next.newCall(method, options)) {
            @Override
            public void start(Listener<R> responseListener, Metadata headers) {
                Long userId = RequestContext.userId();
                if (userId != null && userId > 0) {
                    headers.put(GrpcMetadataKeys.USER_ID, String.valueOf(userId));
                }
                putIfPresent(headers, GrpcMetadataKeys.DEVICE_ID, RequestContext.deviceId());
                putIfPresent(headers, GrpcMetadataKeys.TRACE_ID, RequestContext.traceId());
                super.start(responseListener, headers);
            }
        };
    }

    private static void putIfPresent(Metadata headers, Metadata.Key<String> key, String value) {
        if (value != null && !value.isBlank()) {
            headers.put(key, value);
        }
    }
}
