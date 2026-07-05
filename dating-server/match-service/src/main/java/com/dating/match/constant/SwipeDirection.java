package com.dating.match.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 划卡方向（DB direction 列取值） */
@Getter
@RequiredArgsConstructor
public enum SwipeDirection {

    LEFT(1),
    RIGHT(2),
    SUPER_HI(3);

    private final int code;
}
