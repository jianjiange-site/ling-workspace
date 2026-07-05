package com.dating.mobilegateway.security;

import com.dating.mobilegateway.config.JwtProperties;
import com.dating.mobilegateway.constant.AuthConstants;
import com.dating.mobilegateway.exception.BizException;
import com.dating.mobilegateway.exception.ErrorCodes;
import io.jsonwebtoken.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.UUID;

/**
 * JWT 签发 / 验签（design §5.1）。
 *   - access：RS256 JWT，私钥签发、公钥本地验签，不走 RPC；
 *   - refresh：opaque 随机串（非 JWT），hash 后落 PG，本类只负责生成与 hash。
 */
@Component
@RequiredArgsConstructor
public class JwtIssuer {

    private final RSAPrivateKey jwtPrivateKey;
    private final RSAPublicKey  jwtPublicKey;
    private final JwtProperties props;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** 签发 access token（uid / did / jti / typ=access） */
    public AccessToken issueAccess(long userId, String deviceId) {
        String jti = UUID.randomUUID().toString().replace("-", "");
        Instant now = Instant.now();
        long ttl = Duration.ofMinutes(props.getAccessTtlMinutes()).toSeconds();
        Instant exp = now.plusSeconds(ttl);

        String token = Jwts.builder()
                .issuer(props.getIssuer())
                .subject(String.valueOf(userId))
                .id(jti)
                .claim(AuthConstants.CLAIM_UID, userId)
                .claim(AuthConstants.CLAIM_DID, deviceId)
                .claim(AuthConstants.CLAIM_TYP, AuthConstants.TYP_ACCESS)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(jwtPrivateKey, Jwts.SIG.RS256)
                .compact();

        return new AccessToken(token, jti, ttl);
    }

    /** 本地验签 access token；过期 / 非法分别抛 TOKEN_EXPIRED / TOKEN_INVALID */
    public Jws<Claims> verifyAccess(String token) {
        try {
            Jws<Claims> jws = Jwts.parser()
                    .verifyWith(jwtPublicKey)
                    .requireIssuer(props.getIssuer())
                    .build()
                    .parseSignedClaims(token);
            if (!AuthConstants.TYP_ACCESS.equals(jws.getPayload().get(AuthConstants.CLAIM_TYP, String.class))) {
                throw BizException.of(ErrorCodes.TOKEN_INVALID);
            }
            return jws;
        } catch (ExpiredJwtException e) {
            throw BizException.of(ErrorCodes.TOKEN_EXPIRED);
        } catch (JwtException | IllegalArgumentException e) {
            throw BizException.of(ErrorCodes.TOKEN_INVALID);
        }
    }

    /**
     * 解析 access token 的 claims（验签通过但容忍过期）——登出时用：
     * 即便 access 已过期，仍要拿 jti / exp 写黑名单、拿 userId 撤销 refresh。
     */
    public Claims peekClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(jwtPublicKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            return e.getClaims();   // 签名已验过，仅过期，claims 可用
        } catch (JwtException | IllegalArgumentException e) {
            throw BizException.of(ErrorCodes.TOKEN_INVALID);
        }
    }

    /** 生成 opaque refresh token（256bit 随机，base64url 无填充） */
    public String generateOpaqueRefresh() {
        byte[] buf = new byte[32];
        RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    /** refresh token 落库前 hash（SHA-256 hex，不存明文，design §5.1） */
    public String hashRefresh(String refreshToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(refreshToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public int refreshTtlDays() {
        return props.getRefreshTtlDays();
    }
}
