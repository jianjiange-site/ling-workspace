package com.dating.user.constant;

/** 兴趣标签类型 DB 取值（与 proto InterestType 数值对齐：1 图片 / 2 文字）。 */
public final class InterestType {
    public static final int IMAGE = 1;
    public static final int TEXT  = 2;

    private InterestType() {}

    public static boolean isValid(int v) {
        return v == IMAGE || v == TEXT;
    }
}
