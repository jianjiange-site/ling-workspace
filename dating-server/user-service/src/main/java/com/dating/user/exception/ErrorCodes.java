package com.dating.user.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * user-service 错误码（design §5.8）。
 * 业务段独占 10001–10499（mobile-gateway 用 10500+，互不重叠）。
 *   100xx 用户 / 101xx 头像 / 102xx 兴趣 / 103xx 身份解析 / 104xx 批量
 * 通用段沿用 HTTP 风格：400/401/403/404/429/500。
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCodes {

    OK(0, "success"),

    // ── 通用段 ──
    INVALID_ARGUMENT(400, "参数非法"),
    UNAUTHENTICATED(401, "未认证"),
    FORBIDDEN(403, "无权限"),
    NOT_FOUND(404, "资源不存在"),
    TOO_MANY_REQUESTS(429, "请求过于频繁"),
    INTERNAL_ERROR(500, "系统错误"),

    // ── 100xx 用户 ──
    USER_NOT_FOUND(10001, "用户不存在"),
    USER_BANNED(10002, "用户已封禁"),
    USER_SUSPENDED(10003, "用户已冻结"),
    OPERATIONAL_BANNED(10004, "用户被运营封禁"),
    NICKNAME_TOO_LONG(10005, "昵称超过 64 字符"),
    BIO_TOO_LONG(10006, "简介超过 500 字符"),
    LOCATION_TOO_LONG(10007, "地区超过 128 字符"),
    EDUCATION_TOO_LONG(10008, "学历超过 128 字符"),

    // ── 101xx 头像 ──
    AVATAR_EXT_NOT_ALLOWED(10101, "头像扩展名不在白名单"),
    AVATAR_OBJECT_NOT_FOUND(10102, "头像对象不存在，请重新上传"),
    AVATAR_KEY_INVALID(10103, "头像 object_key 非法"),

    // ── 102xx 兴趣 ──
    INTEREST_IMAGE_EXCEEDED(10201, "图片标签不能超过 9 个"),
    INTEREST_TEXT_EXCEEDED(10202, "文字标签不能超过 50 个"),
    INTEREST_TYPE_INVALID(10203, "兴趣标签类型非法"),

    // ── 103xx 身份解析 ──
    PHONE_INVALID(10301, "手机号格式非法"),
    APP_NAME_EMPTY(10302, "appName 不能为空"),
    THIRD_PARTY_ID_EMPTY(10303, "第三方账号 id 不能为空"),
    DEVICE_ID_EMPTY(10304, "设备 id 不能为空"),
    PLATFORM_INVALID(10305, "平台取值非法"),

    // ── 104xx 批量 ──
    BATCH_SIZE_EXCEEDED(10401, "批量数量超过上限 200");

    private final int    code;
    private final String message;
}
