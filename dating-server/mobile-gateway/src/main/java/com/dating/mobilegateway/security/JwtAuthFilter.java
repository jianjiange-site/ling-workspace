package com.dating.mobilegateway.security;

import com.dating.mobilegateway.common.Result;
import com.dating.mobilegateway.constant.AuthConstants;
import com.dating.mobilegateway.context.RequestContext;
import com.dating.mobilegateway.exception.BizException;
import com.dating.mobilegateway.exception.ErrorCodes;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * JWT 验签 Filter（design §5.1 鉴权请求流）。在 TraceIdFilter 之后执行。
 *   1. 本地 RS256 验签（公钥内存命中，不走 RPC）
 *   2. 查 Redis 黑名单 gateway:auth:blacklist:&lt;jti&gt;
 *   3. 解析 userId / deviceId 注入 RequestContext，下游经 gRPC Metadata 透传
 *
 * 放行：/api/v1/auth/**（登录/刷新/短信，自带鉴权语义）、actuator、swagger、OPTIONS 预检。
 */
@Component
@Order(10)
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtIssuer    jwtIssuer;
    private final JwtBlacklist blacklist;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String p = request.getRequestURI();
        return p.startsWith("/api/v1/auth/")
                || p.startsWith("/actuator")
                || p.startsWith("/swagger-ui")
                || p.startsWith("/v3/api-docs")
                || p.equals("/favicon.ico");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            String token = resolveBearer(request);
            Jws<Claims> jws = jwtIssuer.verifyAccess(token);
            Claims claims = jws.getPayload();

            if (blacklist.contains(claims.getId())) {
                throw BizException.of(ErrorCodes.TOKEN_REVOKED);
            }

            long userId = claims.get(AuthConstants.CLAIM_UID, Number.class).longValue();
            String deviceId = claims.get(AuthConstants.CLAIM_DID, String.class);
            RequestContext.setUser(userId, deviceId);
            MDC.put("userId", String.valueOf(userId));
            if (deviceId != null) MDC.put("deviceId", deviceId);

            chain.doFilter(request, response);
        } catch (BizException e) {
            writeError(response, e);
        }
    }

    private static String resolveBearer(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(AuthConstants.BEARER_PREFIX)) {
            throw BizException.of(ErrorCodes.UNAUTHENTICATED);
        }
        String token = header.substring(AuthConstants.BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw BizException.of(ErrorCodes.UNAUTHENTICATED);
        }
        return token;
    }

    /** Filter 抛错走不到 @RestControllerAdvice，这里直接落 JSON（统一 Result，HTTP 401） */
    private void writeError(HttpServletResponse response, BizException e) throws IOException {
        response.setStatus(e.getHttpStatus());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), Result.fail(e.getCode(), e.getMessage()));
    }
}
