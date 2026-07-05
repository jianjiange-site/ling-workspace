package com.dating.match.constant;

/**
 * match.source 枚举（入口动作维度，与 BH/DH 正交）。
 * 用常量 String 不用 Java enum：后续新入口（推荐位 / 活动 / 系统配对）加值不跑 migration（PRD §7.2）。
 */
public final class MatchSource {

    /** 首页划卡常规匹配（BH 互划 / DH 延迟回调） */
    public static final String SWIPE_MATCH = "SWIPE_MATCH";

    /** 首页划卡 Super Hi（订阅赠送或金币购买，无视对方意愿） */
    public static final String SWIPE_SUPER_HI = "SWIPE_SUPER_HI";

    private MatchSource() {
    }
}
