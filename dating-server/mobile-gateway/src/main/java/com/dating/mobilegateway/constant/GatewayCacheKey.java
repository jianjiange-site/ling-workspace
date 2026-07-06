package com.dating.mobilegateway.constant;

/**
 * Redis key 约定（design §5.1 / §5.4，必带 TTL）。
 * 统一学员隔离前缀 ling:（post-service-design §6 <name>: 规则），本服务再收敛到 gateway: 命名空间，不碰业务 key。
 */
public final class GatewayCacheKey {

    private GatewayCacheKey() {}

    /** 学员隔离前缀（post-service-design §6：<name>:，本仓库 name=ling） */
    private static final String PREFIX = "ling:";

    /** 短信验证码：ling:gateway:auth:sms:<phoneE164>，TTL=codeTtlMinutes */
    public static String smsCode(String phoneE164) {
        return PREFIX + "gateway:auth:sms:" + phoneE164;
    }

    /** 短信下发节流：ling:gateway:auth:sms:throttle:<phoneE164>，TTL=sendIntervalSeconds */
    public static String smsThrottle(String phoneE164) {
        return PREFIX + "gateway:auth:sms:throttle:" + phoneE164;
    }

    /** JWT 黑名单：ling:gateway:auth:blacklist:<jti>，TTL=token 剩余有效期（design §5.1） */
    public static String blacklist(String jti) {
        return PREFIX + "gateway:auth:blacklist:" + jti;
    }

    /** 用户级限流滑动窗口：ling:gateway:rate:<userId>:<api>（design §5.4） */
    public static String userRate(long userId, String api) {
        return PREFIX + "gateway:rate:" + userId + ":" + api;
    }
}
