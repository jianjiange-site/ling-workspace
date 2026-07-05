package com.dating.mobilegateway.security;

/**
 * 签发的 access token 及其元数据（design §5.1）。
 * jti 用于黑名单（强制登出时写 gateway:auth:blacklist:&lt;jti&gt;）。
 */
public record AccessToken(String token, String jti, long expiresInSeconds) {}
