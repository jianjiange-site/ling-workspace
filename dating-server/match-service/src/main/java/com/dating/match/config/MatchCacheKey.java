package com.dating.match.config;

import lombok.RequiredArgsConstructor;

/**
 * 统一 Redis key 生成器，所有 key 以 {prefix}: 开头（个人拼音隔离前缀）。
 * key 设计见 docs/match-service-prd-tech.md §7.3。
 */
@RequiredArgsConstructor
public class MatchCacheKey {

    private final String prefix;

    /** HASH：right_swipe / cards / super_hi 字段累加，TTL 36h */
    public String quota(long userId, String yyyymmdd) {
        return prefix + ":match:quota:" + userId + ":" + yyyymmdd;
    }

    /** LIST：元素 "<target_user_id>:<target_user_type>"，TTL 7 天 */
    public String feed(long userId) {
        return prefix + ":match:feed:" + userId;
    }

    /** SET：该用户所有已 swipe 的 target_user_id，永久（白名单） */
    public String swiped(long userId) {
        return prefix + ":match:swiped:" + userId;
    }

    /** HASH：用户偏好画像 cache，TTL 24h */
    public String pref(long userId) {
        return prefix + ":match:pref:" + userId;
    }

    /** Redisson：D1 cron 分布式锁 */
    public String lockD1(String yyyymmdd) {
        return prefix + ":lock:match:d1:" + yyyymmdd;
    }

    /** Redisson：单次 swipe 串行化 */
    public String lockSwipe(long userId, long targetId) {
        return prefix + ":lock:match:swipe:" + userId + ":" + targetId;
    }

    /** STRING：OnlinePlanGenerator 游标（epoch ms） */
    public String dhPlanCursorOnline() {
        return prefix + ":match:dh_plan:cursor:online";
    }

    /** STRING：OfflinePlanGenerator 游标（epoch ms） */
    public String dhPlanCursorOffline() {
        return prefix + ":match:dh_plan:cursor:offline";
    }

    /** STRING：ONLINE 计划 cooldown，TTL 2h */
    public String dhPlanCooldown(long userId) {
        return prefix + ":match:dh_plan:cooldown:" + userId;
    }

    /** STRING：值 ONLINE / OFFLINE，OfflinePlanGenerator 单次离线期闸 */
    public String dhPlanLastScene(long userId) {
        return prefix + ":match:dh_plan:last_scene:" + userId;
    }

    public String lockDhPlanOnlineSweep() {
        return prefix + ":lock:match:dh_plan:online_sweep";
    }

    public String lockDhPlanOfflineSweep() {
        return prefix + ":lock:match:dh_plan:offline_sweep";
    }

    public String lockDhPlanExecutor() {
        return prefix + ":lock:match:dh_plan:executor";
    }
}
