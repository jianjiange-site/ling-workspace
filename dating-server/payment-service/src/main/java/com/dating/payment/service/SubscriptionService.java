package com.dating.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.payment.entity.UserSubscription;
import com.dating.payment.mapper.UserSubscriptionMapper;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 订阅模块（设计文档 §7）。
 * tier: 1=FREE 2=WEEKLY 3=MONTHLY 4=YEARLY。
 * 续订「只升不降 + 时长顺延」，不亏用户。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    public static final int TIER_FREE = 1;

    private final UserSubscriptionMapper mapper;

    /** 给 match-service 算配额：过期 / 无记录 → FREE。 */
    public SubscriptionView getSubscription(long userId) {
        UserSubscription sub = activeOf(userId);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (sub == null || sub.getTier() == null || sub.getTier() <= TIER_FREE
                || sub.getExpiresAt() == null || sub.getExpiresAt().isBefore(now)) {
            return new SubscriptionView(TIER_FREE, false, 0L);
        }
        return new SubscriptionView(sub.getTier(), true, sub.getExpiresAt().toInstant().toEpochMilli());
    }

    /**
     * 发奖时激活 / 续期订阅。
     * newTier ≤ FREE 忽略；未过期续订 tier 只升不降、时长从原到期日顺延；已过期从 now 重算。
     */
    @Transactional
    public void activateSubscription(long userId, int newTier, int durationDays, String source) {
        if (newTier <= TIER_FREE) return;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        UserSubscription sub = activeOf(userId);

        if (sub == null) {
            UserSubscription fresh = new UserSubscription();
            fresh.setUserId(userId);
            fresh.setTier(newTier);
            fresh.setExpiresAt(now.plusDays(durationDays));
            fresh.setSource(source);
            mapper.insert(fresh);
            return;
        }

        boolean active = sub.getExpiresAt() != null && sub.getExpiresAt().isAfter(now);
        if (active) {
            // 续订：档位只升不降，时长从当前到期日顺延
            sub.setTier(Math.max(sub.getTier(), newTier));
            sub.setExpiresAt(sub.getExpiresAt().plusDays(durationDays));
        } else {
            // 已过期：档位重置为新档，时长从 now 重算
            sub.setTier(newTier);
            sub.setExpiresAt(now.plusDays(durationDays));
        }
        sub.setSource(source);
        mapper.updateById(sub);
    }

    private UserSubscription activeOf(long userId) {
        return mapper.selectOne(new LambdaQueryWrapper<UserSubscription>()
                .eq(UserSubscription::getUserId, userId)
                .last("LIMIT 1"));
    }

    @Value
    public static class SubscriptionView {
        int     tier;
        boolean active;
        long    expiresAtMs;
    }
}
