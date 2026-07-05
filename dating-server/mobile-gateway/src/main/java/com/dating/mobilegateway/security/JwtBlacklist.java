package com.dating.mobilegateway.security;

import com.dating.mobilegateway.constant.GatewayCacheKey;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * JWT 黑名单（design §5.1）。key=gateway:auth:blacklist:&lt;jti&gt;，TTL=token 剩余有效期。
 * 强制登出 / 风控触发时写入；验签链路命中即拒（HTTP 401）。
 */
@Component
@RequiredArgsConstructor
public class JwtBlacklist {

    private final StringRedisTemplate redis;

    /** 拉黑某 jti，TTL 取 token 剩余有效期（&le;0 视为已过期，无需写） */
    public void blacklist(String jti, long remainingSeconds) {
        if (jti == null || remainingSeconds <= 0) {
            return;
        }
        redis.opsForValue().set(GatewayCacheKey.blacklist(jti), "1", Duration.ofSeconds(remainingSeconds));
    }

    public boolean contains(String jti) {
        return jti != null && Boolean.TRUE.equals(redis.hasKey(GatewayCacheKey.blacklist(jti)));
    }
}
