package com.dating.match.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 平台用户类型（PRD §1）：BH 真人 / DH 数字人 */
@Getter
@RequiredArgsConstructor
public enum UserType {

    BH(1),
    DH(2);

    private final int code;

    public static UserType of(int code) {
        return code == 2 ? DH : BH;
    }
}
