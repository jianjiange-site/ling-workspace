package com.dating.user.constant;

import java.util.Set;

/**
 * 监管状态 DB 取值（design §5.7）。
 * DB 比 proto RegulationStatus 小 1：DB 2=Banned/5=Suspended ↔ proto BANNED=3/SUSPENDED=6。
 * 转换只走 {@code converter.RegulationStatusMapping}；封禁判定固定 IN (2,5)。
 */
public final class RegulationStatus {
    public static final int NORMAL    = 0;
    public static final int BANNED    = 2;
    public static final int SUSPENDED = 5;

    /** 用户级封禁集合（design §5.7） */
    public static final Set<Integer> BANNED_DB_VALUES = Set.of(BANNED, SUSPENDED);

    private RegulationStatus() {}

    public static boolean isBanned(Integer dbStatus) {
        return dbStatus != null && BANNED_DB_VALUES.contains(dbStatus);
    }
}
