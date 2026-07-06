package com.dating.mobilegateway.constant;

/**
 * 鉴权相关常量（design §5.1）。
 */
public final class AuthConstants {

    private AuthConstants() {}

    /** Authorization 头前缀 */
    public static final String BEARER_PREFIX = "Bearer ";

    /** 手机号正则：中国大陆 11 位手机号（1 开头，第二位 3-9），入参校验用 */
    public static final String PHONE_REGEX = "^1[3-9]\\d{9}$";

    // ── JWT 自定义 claim ──
    /** userId */
    public static final String CLAIM_UID = "uid";
    /** deviceId（refresh 轮换时校验 deviceId 一致，design §5.1） */
    public static final String CLAIM_DID = "did";
    /** token 类型：access（refresh 为 opaque，不签 JWT，design §5.1） */
    public static final String CLAIM_TYP = "typ";

    public static final String TYP_ACCESS = "access";

    /** refresh token 状态（auth_refresh_token.status） */
    public static final int REFRESH_ACTIVE  = 1;
    public static final int REFRESH_USED     = 2;  // 轮换后标记
    public static final int REFRESH_REVOKED  = 3;  // 强制登出
}
