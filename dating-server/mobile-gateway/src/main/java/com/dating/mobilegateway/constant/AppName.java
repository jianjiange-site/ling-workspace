package com.dating.mobilegateway.constant;

/**
 * App 来源标识（design §5.1：app_name 走 proto 请求体）。
 * 客户端经 HTTP 头 X-App-Name 传入；缺省回落 DEFAULT。
 * 同号在不同 App 各自独立用户（见 user-service user_login_phone 唯一约束）。
 */
public final class AppName {

    private AppName() {}

    public static final String HEADER = "X-App-Name";
    public static final String DEFAULT = "dating";

    public static String resolve(String headerValue) {
        return (headerValue == null || headerValue.isBlank()) ? DEFAULT : headerValue.trim();
    }
}
