package com.dating.post.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    OK(0,    "success"),

    CONTENT_EMPTY(4001,        "帖子内容不能为空"),
    CONTENT_TOO_LONG(4002,     "帖子内容超过 1024 字符"),
    IMAGE_COUNT_EXCEEDED(4003, "图片数量不能超过 9 张"),
    IMAGE_KEY_EMPTY(4004,      "图片 key 不能为空"),
    POST_NOT_FOUND(4005,       "帖子不存在"),
    COMMENT_NOT_FOUND(4006,    "评论不存在"),
    COMMENT_EMPTY(4007,        "评论内容不能为空"),
    COMMENT_TOO_LONG(4008,     "评论内容超过 512 字符"),
    PERMISSION_DENIED(4030,    "权限不足"),

    INTERNAL_ERROR(5000, "内部错误");

    private final int    code;
    private final String message;
}
