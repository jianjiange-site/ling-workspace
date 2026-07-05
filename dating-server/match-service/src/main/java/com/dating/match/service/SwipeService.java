package com.dating.match.service;

import com.dating.match.client.PaymentServiceClient;
import com.dating.match.client.UserServiceClient;
import com.dating.match.config.MatchCacheKey;
import com.dating.match.config.MatchProperties;
import com.dating.match.config.SnowflakeIdGenerator;
import com.dating.match.constant.*;
import com.dating.match.entity.MatchRecord;
import com.dating.match.entity.UserSwipeHistory;
import com.dating.match.exception.BizException;
import com.dating.match.manager.LikeRecordManager;
import com.dating.match.manager.MatchManager;
import com.dating.match.manager.SwipeHistoryManager;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;

/**
 * 划卡 + Super Hi（PRD §3.2 / §5.1 / §7.6）。
 *
 * 并发：Redisson 锁 lock:match:swipe:<user>:<target> 串行化。
 * 幂等：同 (user, target) 第二次 swipe 返回上次结果，不重复扣配额
 * （正常不发生 —— 召回已过滤 user_swipe_history；命中打 WARN）。
 * 配额：Redis HINCRBY 即权威，超额回滚。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SwipeService {

    private final SwipeHistoryManager   swipeHistoryManager;
    private final MatchManager          matchManager;
    private final LikeRecordManager     likeRecordManager;
    private final MatchService          matchService;
    private final DhDelayedMatchService dhDelayedMatchService;
    private final QuotaService          quotaService;
    private final UserServiceClient     userClient;
    private final PaymentServiceClient  paymentClient;
    private final RedissonClient        redisson;
    private final StringRedisTemplate   redis;
    private final MatchCacheKey         cacheKey;
    private final MatchProperties       props;
    private final SnowflakeIdGenerator  idGen;
    private final TransactionTemplate   txTemplate;

    /** 普通 swipe（LEFT / RIGHT） */
    public SwipeResult swipe(long userId, long targetUserId, SwipeDirection direction) {
        if (direction == SwipeDirection.SUPER_HI) {
            throw BizException.of(ErrorCode.INVALID_DIRECTION);   // Super Hi 走独立 API
        }
        return doSwipe(userId, targetUserId, direction, false);
    }

    /** Super Hi：1 张卡 + 1 次右划 + (订阅赠送 / 100 金币)，BH/DH 都立即 match */
    public SwipeResult superHi(long userId, long targetUserId) {
        return doSwipe(userId, targetUserId, SwipeDirection.SUPER_HI, true);
    }

    private SwipeResult doSwipe(long userId, long targetUserId, SwipeDirection direction, boolean superHi) {
        if (userId == targetUserId) {
            throw BizException.of(ErrorCode.SELF_ACTION_FORBIDDEN);
        }

        RLock lock = redisson.getLock(cacheKey.lockSwipe(userId, targetUserId));
        try {
            if (!lock.tryLock(5, 3, TimeUnit.SECONDS)) {
                throw BizException.of(ErrorCode.CONCURRENT_SWIPE);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BizException.of(ErrorCode.CONCURRENT_SWIPE);
        }
        try {
            // 幂等：返回上次结果，不扣配额（PRD §3.2：纯传输层重试场景才会走到）
            UserSwipeHistory prior = swipeHistoryManager.find(userId, targetUserId);
            if (prior != null) {
                log.warn("Duplicate swipe: user={} target={} priorDirection={} ── 疑似召回过滤失效或 App bug",
                        userId, targetUserId, prior.getDirection());
                MatchRecord existing = matchManager.selectByPair(
                        Math.min(userId, targetUserId), Math.max(userId, targetUserId));
                return new SwipeResult(existing == null ? 0 : existing.getId(), 0, true);
            }

            boolean right = direction != SwipeDirection.LEFT;
            SubscriptionTier tier = quotaService.tierOf(userId);
            quotaService.consumeSwipe(userId, tier, right);

            int coinsUsed = 0;
            try {
                if (superHi) {
                    coinsUsed = consumeSuperHi(userId, tier);
                }
                return execute(userId, targetUserId, direction, coinsUsed);
            } catch (Exception e) {
                quotaService.rollbackSwipe(userId, right);
                throw e;
            }
        } finally {
            lock.unlock();
        }
    }

    /** 订阅赠送优先；用完花金币（不占订阅赠送配额，PRD §3.1） */
    private int consumeSuperHi(long userId, SubscriptionTier tier) {
        if (quotaService.tryConsumeSuperHiGrant(userId, tier)) {
            return 0;
        }
        int price = props.getQuota().getSuperHiCoinPrice();
        if (!paymentClient.consumeCoins(userId, price, "SUPER_HI")) {
            throw BizException.of(ErrorCode.INSUFFICIENT_COINS);
        }
        return price;
    }

    /** 配额已扣完成后的落库 + match 触发。失败由外层回滚配额 */
    private SwipeResult execute(long userId, long targetUserId, SwipeDirection direction, int coinsUsed) {
        UserType targetType = userClient.getUserType(targetUserId);
        boolean targetExists = userClient.exists(targetUserId);

        // 同事务：写 swipe 历史 + （单向右划）UPSERT like_record（PRD §6.2 落库时机）
        boolean mutual = direction == SwipeDirection.RIGHT
                && targetType == UserType.BH
                && swipeHistoryManager.hasRightSwiped(targetUserId, userId);
        txTemplate.executeWithoutResult(status -> {
            UserSwipeHistory history = new UserSwipeHistory();
            history.setId(idGen.nextId());
            history.setUserId(userId);
            history.setTargetUserId(targetUserId);
            history.setTargetUserType(targetType.getCode());
            history.setDirection(direction.getCode());
            history.setSwipedAt(OffsetDateTime.now(ZoneOffset.UTC));
            swipeHistoryManager.insert(history);

            if (direction == SwipeDirection.RIGHT && targetType == UserType.BH && !mutual && targetExists) {
                // 单向右划 → 对方的 "Likes of me"
                likeRecordManager.upsert(idGen.nextId(), userId, targetUserId,
                        UserType.BH.getCode(), InteractionSource.SWIPE_RIGHT, null);
            }
        });

        // 消费阶段二次过滤 cache（PRD §4.3）；user_swipe_history 仍是权威源
        redis.opsForSet().add(cacheKey.swiped(userId), String.valueOf(targetUserId));

        // match 触发矩阵（PRD §5.1）。target 已注销：写历史但跳过 match（PRD §8）
        if (!targetExists || direction == SwipeDirection.LEFT) {
            return new SwipeResult(0, coinsUsed, false);
        }
        if (direction == SwipeDirection.SUPER_HI) {
            long dhUserId = targetType == UserType.DH ? targetUserId : 0;
            MatchRecord match = matchService.createMatch(
                    userId, targetUserId, MatchSource.SWIPE_SUPER_HI, dhUserId);
            return new SwipeResult(match == null ? 0 : match.getId(), coinsUsed, false);
        }
        // RIGHT
        if (targetType == UserType.DH) {
            // 延迟 match：15s-2min 后回调，本次响应 match_id = 0（PRD §5.2）
            dhDelayedMatchService.scheduleDelayedMatch(userId, targetUserId);
            return new SwipeResult(0, coinsUsed, false);
        }
        if (mutual) {
            MatchRecord match = matchService.createMatch(
                    userId, targetUserId, MatchSource.SWIPE_MATCH, 0);
            return new SwipeResult(match == null ? 0 : match.getId(), coinsUsed, false);
        }
        return new SwipeResult(0, coinsUsed, false);
    }

    @Value
    public static class SwipeResult {
        long matchId;
        int coinsUsed;
        boolean idempotentReplay;
    }
}
