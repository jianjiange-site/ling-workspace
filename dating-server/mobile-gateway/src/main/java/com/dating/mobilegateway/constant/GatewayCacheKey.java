package com.dating.mobilegateway.constant;

/**
 * Redis key 约定（design §5.1 / §5.4，统一前缀 gateway:，必带 TTL）。
 * 与学员隔离前缀正交：本服务所有 key 都在 gateway: 命名空间下，不碰业务 key。
 */
public final class GatewayCacheKey {

    private GatewayCacheKey() {}

    /** 短信验证码：gateway:auth:sms:<phoneE164>，TTL=codeTtlMinutes */
    public static String smsCode(String phoneE164) {
        return "gateway:auth:sms:" + phoneE164;
    }

    /** 短信下发节流：gateway:auth:sms:throttle:<phoneE164>，TTL=sendIntervalSeconds */
    public static String smsThrottle(String phoneE164) {
        return "gateway:auth:sms:throttle:" + phoneE164;
    }

    /** JWT 黑名单：gateway:auth:blacklist:<jti>，TTL=token 剩余有效期（design §5.1） */
    public static String blacklist(String jti) {
        return "gateway:auth:blacklist:" + jti;
    }

    /** 用户级限流滑动窗口：gateway:rate:<userId>:<api>（design §5.4） */
    public static String userRate(long userId, String api) {
        return "gateway:rate:" + userId + ":" + api;
    }
}
