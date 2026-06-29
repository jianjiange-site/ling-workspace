package com.dating.post.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PostStatus {

    DELETED(0,  "已删"),
    NORMAL(1,   "正常"),
    AUDITING(2, "审核中");

    private final int    code;
    private final String desc;
}
