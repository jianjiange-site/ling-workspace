package com.dating.user.converter;

import com.dating.user.constant.Gender;

/**
 * 性别枚举收口（design §5.7）。DB 与 proto 取值一致（0/1/2），仅做 null 防护。
 */
public final class GenderMapping {

    private GenderMapping() {}

    public static int dbToProto(Integer db) {
        if (db == null || !Gender.isValid(db)) return Gender.UNKNOWN;
        return db;
    }

    public static int protoToDb(int proto) {
        return Gender.isValid(proto) ? proto : Gender.UNKNOWN;
    }
}
