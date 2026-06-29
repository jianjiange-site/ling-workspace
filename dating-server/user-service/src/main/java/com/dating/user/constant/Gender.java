package com.dating.user.constant;

/** 性别 DB 取值（与 proto 一致：0 未知 / 1 男 / 2 女），转换走 GenderMapping。 */
public final class Gender {
    public static final int UNKNOWN = 0;
    public static final int MALE    = 1;
    public static final int FEMALE  = 2;

    private Gender() {}

    public static boolean isValid(int v) {
        return v == UNKNOWN || v == MALE || v == FEMALE;
    }
}
