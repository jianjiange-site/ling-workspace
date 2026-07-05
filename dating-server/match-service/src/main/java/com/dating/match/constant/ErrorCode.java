package com.dating.match.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * match-service 业务错误码，段位 11001-11499。
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    OK(0, "success"),

    QUOTA_RIGHT_SWIPE_EXCEEDED(11001, "今日右划次数已用完"),
    QUOTA_CARD_EXCEEDED(11002,        "今日卡片已看完"),
    QUOTA_SUPER_HI_EXCEEDED(11003,    "今日 Super Hi 已用完"),
    INSUFFICIENT_COINS(11004,         "金币不足"),
    CONCURRENT_SWIPE(11005,           "操作太快，请稍后再试"),
    TARGET_NOT_FOUND(11006,           "对方不存在或已注销"),
    INVALID_DIRECTION(11007,          "无效的划卡方向"),
    SELF_ACTION_FORBIDDEN(11008,      "不能对自己操作"),
    PAGE_SIZE_EXCEEDED(11009,         "page_size 超出上限"),

    INTERNAL_ERROR(11500, "内部错误");

    private final int    code;
    private final String message;
}
