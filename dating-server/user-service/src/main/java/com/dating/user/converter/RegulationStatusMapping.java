package com.dating.user.converter;

/**
 * 监管状态枚举收口（design §5.7）：DB SMALLINT ↔ proto RegulationStatus。
 * DB 0 正常 / 2 Banned / 5 Suspended  ↔  proto NORMAL=1 / BANNED=3 / SUSPENDED=6。
 * 只在此处转换，不散落到各 service。
 */
public final class RegulationStatusMapping {

    // proto RegulationStatus 取值（与 user.proto 对齐）
    public static final int PROTO_UNSPECIFIED = 0;
    public static final int PROTO_NORMAL      = 1;
    public static final int PROTO_BANNED      = 3;
    public static final int PROTO_SUSPENDED   = 6;

    private RegulationStatusMapping() {}

    public static int dbToProto(Integer db) {
        if (db == null) return PROTO_UNSPECIFIED;
        return switch (db) {
            case 0 -> PROTO_NORMAL;
            case 2 -> PROTO_BANNED;
            case 5 -> PROTO_SUSPENDED;
            default -> PROTO_UNSPECIFIED;
        };
    }

    public static int protoToDb(int proto) {
        return switch (proto) {
            case PROTO_NORMAL    -> 0;
            case PROTO_BANNED    -> 2;
            case PROTO_SUSPENDED -> 5;
            default              -> 0;
        };
    }
}
