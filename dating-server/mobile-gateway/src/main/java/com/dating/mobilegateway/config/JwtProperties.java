package com.dating.mobilegateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置（design §5.1）。公私钥 base64(DER) 由 Nacos Config / 环境变量注入，不入仓（红线 5）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "gateway.jwt")
public class JwtProperties {

    /** 签发者标识，写入 JWT iss */
    private String issuer = "mobile-gateway";

    /** access token 有效期（分钟），design §5.1 默认 15min */
    private int accessTtlMinutes = 15;

    /** refresh token 有效期（天），design §5.1 默认 7d */
    private int refreshTtlDays = 7;

    /** RS256 私钥 base64(PKCS8 DER)，仅 gateway 节点持有 */
    private String privateKeyBase64;

    /** RS256 公钥 base64(X509 DER)，本地验签用 */
    private String publicKeyBase64;
}
