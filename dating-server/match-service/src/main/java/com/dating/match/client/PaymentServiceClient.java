package com.dating.match.client;

import com.dating.match.constant.SubscriptionTier;
import com.dating.match.dto.SubscriptionInfo;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * payment-service gRPC 客户端封装。
 *
 * 订阅档位缓存 5 分钟（PRD §3.1；订阅变更 invalidate 事件接入后调 evict）。
 *
 * 当前为桩实现（payment-service 尚未提供 proto）：
 *   - getSubscription → 一律 FREE
 *   - consumeCoins    → 一律成功
 * TODO: payment-proto 发布后注入 @GrpcClient("payment-service") stub 替换桩方法体。
 */
@Slf4j
@Component
public class PaymentServiceClient {

    private final Cache<Long, SubscriptionInfo> subscriptionCache = Caffeine.newBuilder()
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .maximumSize(100_000)
            .build();

    public SubscriptionInfo getSubscription(long userId) {
        return subscriptionCache.get(userId, this::fetchSubscription);
    }

    /** payment-service 推送订阅变更 invalidate 事件时调用 */
    public void evictSubscription(long userId) {
        subscriptionCache.invalidate(userId);
    }

    /**
     * 扣金币（Super Hi 100 金币，内部走 payment 自己的事务）。
     * @return true 扣减成功；false 余额不足
     */
    public boolean consumeCoins(long userId, int amount, String reason) {
        // TODO: 替换为真实 gRPC 调用 payment.ConsumeCoins(user_id, amount, reason)
        log.debug("PaymentServiceClient.consumeCoins stub: userId={} amount={} reason={}", userId, amount, reason);
        return true;
    }

    private SubscriptionInfo fetchSubscription(long userId) {
        // TODO: 替换为真实 gRPC 调用 payment.GetSubscription(user_id)
        log.debug("PaymentServiceClient.getSubscription stub: userId={}", userId);
        return new SubscriptionInfo(SubscriptionTier.FREE, 0L);
    }
}
