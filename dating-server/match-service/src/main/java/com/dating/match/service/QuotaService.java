package com.dating.match.service;

import com.dating.match.client.PaymentServiceClient;
import com.dating.match.config.MatchCacheKey;
import com.dating.match.config.MatchProperties;
import com.dating.match.constant.ErrorCode;
import com.dating.match.constant.SubscriptionTier;
import com.dating.match.exception.BizException;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 配额查/扣。Redis HASH（{prefix}:match:quota:<uid>:<yyyymmdd>）即权威，
 * HINCRBY 原子累加，超额 HINCRBY -1 回滚（PRD §7.6）。
 * 不做 PG 双写 / EOD reconcile；AOF everysec 最坏丢 1s（可接受）。
 * 配额刷新 = key 按 UTC 日期滚动，每天 UTC 00:00 自然切换。
 */
@Service
@RequiredArgsConstructor
public class QuotaService {

    public static final String F_RIGHT   = "right_swipe";
    public static final String F_CARDS   = "cards";
    public static final String F_SUPERHI = "super_hi";

    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final long TTL_HOURS = 36;

    private final StringRedisTemplate  redis;
    private final MatchCacheKey        cacheKey;
    private final PaymentServiceClient paymentClient;
    private final MatchProperties      props;

    public SubscriptionTier tierOf(long userId) {
        return paymentClient.getSubscription(userId).getTier();
    }

    /**
     * 一次 swipe 扣配额（PRD §7.6 顺序：先 right_swipe 后 cards，失败逐级回滚）。
     * LEFT 只扣 cards；RIGHT / SUPER_HI 扣 right_swipe + cards。
     */
    public void consumeSwipe(long userId, SubscriptionTier tier, boolean right) {
        String key = todayKey(userId);
        if (right) {
            long rights = incr(key, F_RIGHT);
            if (rights > tier.getRightSwipeLimit()) {
                decr(key, F_RIGHT);
                throw BizException.of(ErrorCode.QUOTA_RIGHT_SWIPE_EXCEEDED);
            }
        }
        long cards = incr(key, F_CARDS);
        if (cards > tier.getCardLimit()) {
            decr(key, F_CARDS);
            if (right) {
                decr(key, F_RIGHT);
            }
            throw BizException.of(ErrorCode.QUOTA_CARD_EXCEEDED);
        }
    }

    /** swipe 后续步骤失败时回滚本次已扣配额 */
    public void rollbackSwipe(long userId, boolean right) {
        String key = todayKey(userId);
        decr(key, F_CARDS);
        if (right) {
            decr(key, F_RIGHT);
        }
    }

    /** 尝试消耗一次订阅赠送 Super Hi；超限回滚返回 false（调用方转金币流程） */
    public boolean tryConsumeSuperHiGrant(long userId, SubscriptionTier tier) {
        String key = todayKey(userId);
        long used = incr(key, F_SUPERHI);
        if (used > tier.getSuperHiLimit()) {
            decr(key, F_SUPERHI);
            return false;
        }
        return true;
    }

    public void rollbackSuperHiGrant(long userId) {
        decr(todayKey(userId), F_SUPERHI);
    }

    /** 当日卡片是否已耗尽（GetTodayFeed 入口判断） */
    public boolean cardsExhausted(long userId, SubscriptionTier tier) {
        return usedOf(F_CARDS, userId) >= tier.getCardLimit();
    }

    /** 剩余可下发卡片数 */
    public int remainingCards(long userId, SubscriptionTier tier) {
        return (int) Math.max(0, tier.getCardLimit() - usedOf(F_CARDS, userId));
    }

    /** GetQuota 快照 */
    public QuotaSnapshot snapshot(long userId) {
        SubscriptionTier tier = tierOf(userId);
        List<Object> vals = redis.opsForHash()
                .multiGet(todayKey(userId), List.of(F_RIGHT, F_CARDS, F_SUPERHI));
        return new QuotaSnapshot(tier,
                parse(vals.get(0)), parse(vals.get(1)), parse(vals.get(2)),
                props.getQuota().getSuperHiCoinPrice());
    }

    @Value
    public static class QuotaSnapshot {
        SubscriptionTier tier;
        int rightSwipeUsed;
        int cardsUsed;
        int superHiUsed;
        int superHiCoinPrice;
    }

    // ── 内部 ─────────────────────────────────────────────────

    private String todayKey(long userId) {
        return cacheKey.quota(userId, OffsetDateTime.now(ZoneOffset.UTC).format(DAY_FMT));
    }

    private long incr(String key, String field) {
        Long v = redis.opsForHash().increment(key, field, 1);
        redis.expire(key, TTL_HOURS, TimeUnit.HOURS);
        return v;
    }

    private void decr(String key, String field) {
        redis.opsForHash().increment(key, field, -1);
    }

    private long usedOf(String field, long userId) {
        Object v = redis.opsForHash().get(todayKey(userId), field);
        return parse(v);
    }

    private static int parse(Object v) {
        if (v == null) return 0;
        try {
            return Integer.parseInt(v.toString());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
