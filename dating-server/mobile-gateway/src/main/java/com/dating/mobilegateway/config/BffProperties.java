package com.dating.mobilegateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * BFF 聚合超时配置（design §5.3）。单接口总超时 / 单 RPC 子调用超时，Nacos 可配。
 */
@Data
@Component
@ConfigurationProperties(prefix = "gateway.bff")
public class BffProperties {

    /** 单接口总超时（ms），design §5.3 建议 800 */
    private long requestTimeoutMs = 800;

    /** 单 RPC 子调用超时（ms），design §5.3 建议 500 */
    private long rpcTimeoutMs = 500;
}
