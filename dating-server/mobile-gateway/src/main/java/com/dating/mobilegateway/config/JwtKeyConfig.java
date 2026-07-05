package com.dating.mobilegateway.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * RS256 公私钥加载（design §5.1）。
 * 启动时把 base64(DER) 解码为内存 Key 对象，私钥不落盘。
 * 轮换：Nacos 推送新 base64 → 应用重启 / 监听刷新（当前阶段重启生效，钩子留在 JwtProperties）。
 */
@Configuration
@RequiredArgsConstructor
public class JwtKeyConfig {

    private final JwtProperties props;

    @Bean
    public RSAPrivateKey jwtPrivateKey() throws Exception {
        byte[] der = Base64.getDecoder().decode(require(props.getPrivateKeyBase64(), "gateway.jwt.private-key-base64"));
        return (RSAPrivateKey) KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    @Bean
    public RSAPublicKey jwtPublicKey() throws Exception {
        byte[] der = Base64.getDecoder().decode(require(props.getPublicKeyBase64(), "gateway.jwt.public-key-base64"));
        return (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(der));
    }

    private static String require(String v, String name) {
        if (v == null || v.isBlank()) {
            throw new IllegalStateException(name + " 未配置：JWT 密钥必须经 Nacos Config / 环境变量注入（红线 5）");
        }
        return v;
    }
}
