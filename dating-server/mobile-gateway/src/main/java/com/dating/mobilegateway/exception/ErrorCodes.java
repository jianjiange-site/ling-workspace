package com.dating.mobilegateway.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * mobile-gateway 错误码（design §5.6）。
 * 业务段独占 10500+，与 user-service 的 10001–10499 互不重叠，看码即知归属。
 *   105xx Token / 106xx 短信·三方 / 109xx 上游
 *
 * httpStatus：design §5.6 约定「HTTP status 默认 200，例外 401 / 429 / 500」。
 * 这里把每个码映射到最终 HTTP 状态，由 GlobalExceptionHandler 直接采用。
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCodes {

    OK(0, "success", 200),

    // ── 通用段（业务错误默认包在 200 body 里，见 design §5.6） ──
    INVALID_ARGUMENT(400, "参数非法", 200),
    UNAUTHENTICATED(401, "未认证", 401),
    FORBIDDEN(403, "无权限", 200),
    NOT_FOUND(404, "资源不存在", 200),
    TOO_MANY_REQUESTS(429, "请求过于频繁", 429),
    INTERNAL_ERROR(500, "系统错误", 500),

    // ── 105xx Token（鉴权失败一律 HTTP 401，design §5.6） ──
    TOKEN_INVALID(10501, "登录态无效，请重新登录", 401),
    TOKEN_EXPIRED(10502, "登录态已过期，请重新登录", 401),
    TOKEN_REVOKED(10503, "登录态已被吊销，请重新登录", 401),
    REFRESH_TOKEN_REUSED(10504, "refresh token 已被使用", 401),
    REFRESH_TOKEN_DEVICE_MISMATCH(10505, "refresh token 与设备不匹配", 401),

    // ── 106xx 短信 / 三方（业务校验失败，HTTP 200 + code） ──
    SMS_CODE_INVALID(10601, "验证码错误", 200),
    SMS_CODE_EXPIRED(10602, "验证码已过期", 200),
    SMS_SEND_TOO_FREQUENT(10603, "验证码发送过于频繁", 429),
    THIRD_PARTY_TOKEN_INVALID(10604, "第三方登录凭证无效", 200),

    // ── 109xx 上游（下游 gRPC 不可用，对外 500，design §5.6） ──
    UPSTREAM_UNAVAILABLE(10901, "服务繁忙，请稍后再试", 500);

    private final int    code;
    private final String message;
    /** 最终对外 HTTP 状态码 */
    private final int    httpStatus;
}
