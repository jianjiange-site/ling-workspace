package com.dating.mobilegateway.config;

import com.dating.mobilegateway.interceptor.GrpcClientMetadataInterceptor;
import lombok.RequiredArgsConstructor;
import net.devh.boot.grpc.client.interceptor.GlobalClientInterceptorConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 把 {@link GrpcClientMetadataInterceptor} 注册为全局客户端拦截器，
 * 所有 @GrpcClient stub 自动透传 metadata（design §5.1）。
 */
@Configuration
@RequiredArgsConstructor
public class GrpcClientConfig {

    private final GrpcClientMetadataInterceptor metadataInterceptor;

    @Bean
    public GlobalClientInterceptorConfigurer metadataInterceptorConfigurer() {
        return registry -> registry.add(metadataInterceptor);
    }
}
