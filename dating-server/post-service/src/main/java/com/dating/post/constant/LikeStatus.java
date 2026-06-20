package com.dating.post.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LikeStatus {

    CANCELLED(0, "已取消"),
    LIKED(1,     "已赞");

    private final int    code;
    private final String desc;
}
