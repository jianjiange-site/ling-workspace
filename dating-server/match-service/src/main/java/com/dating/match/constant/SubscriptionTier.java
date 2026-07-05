package com.dating.match.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 订阅档位 + 每日配额（PRD §3.1）。
 * 档位由 payment-service 维护，match-service 查询后按此表取限额。
 * 配额刷新：每天 UTC 00:00。
 */
@Getter
@RequiredArgsConstructor
public enum SubscriptionTier {

    FREE(5, 50, 0),
    WEEKLY(10, 80, 0),
    MONTHLY(15, 120, 1),
    YEARLY(15, 120, 1);

    /** 每日右划次数硬上限（Super Hi 也消耗） */
    private final int rightSwipeLimit;
    /** 每日可划卡片硬上限（左划 + 右划 + Super Hi 全部计数） */
    private final int cardLimit;
    /** 每日订阅赠送 Super Hi 数（用完可花金币购买） */
    private final int superHiLimit;

    public static SubscriptionTier of(String tier) {
        if (tier == null) return FREE;
        try {
            return valueOf(tier);
        } catch (IllegalArgumentException e) {
            return FREE;
        }
    }
}
