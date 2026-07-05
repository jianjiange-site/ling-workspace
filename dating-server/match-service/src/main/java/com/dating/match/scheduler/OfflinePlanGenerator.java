package com.dating.match.scheduler;

import com.dating.match.client.ImServiceClient;
import com.dating.match.config.MatchCacheKey;
import com.dating.match.config.MatchProperties;
import com.dating.match.constant.DhTaskConst;
import com.dating.match.manager.DhInteractionTaskManager;
import com.dating.match.service.DhPlanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * OFFLINE 场景 DH 计划生成（PRD §6.3.2）：每 20 分钟扫已收口的下线会话，
 * 给离线满 20min 的 BH 用户生成一波集中 DH 互动（下次打开 App 看到）。
 * 信号源：im-service.ListRecentOfflineUsers（读 PG user_online_session）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OfflinePlanGenerator {

    private static final int BATCH_LIMIT = 5000;

    private final ImServiceClient          imClient;
    private final DhPlanService            dhPlanService;
    private final DhInteractionTaskManager taskManager;
    private final RedissonClient           redisson;
    private final StringRedisTemplate      redis;
    private final MatchCacheKey            cacheKey;
    private final MatchProperties          props;

    @Scheduled(fixedDelay = 1_200_000)
    public void run() {
        RLock lock = redisson.getLock(cacheKey.lockDhPlanOfflineSweep());
        boolean locked = false;
        try {
            locked = lock.tryLock(0, 30, TimeUnit.MINUTES);
            if (!locked) return;
            sweep();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("OfflinePlanGenerator sweep failed", e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private void sweep() {
        MatchProperties.DhPlan plan = props.getDhPlan();
        long now = System.currentTimeMillis();
        long lookbackMs  = plan.getOfflineLookbackSeconds() * 1000;
        long thresholdMs = plan.getOfflineThresholdSeconds() * 1000;

        // minLowerBound = max(cursor, now - 3h) 硬底；until = now - 20min（刚下线不抓）
        long since = Math.max(readCursor(now - lookbackMs), now - lookbackMs);
        long until = now - thresholdMs;
        if (until <= since) {
            return;
        }

        List<Long> userIds = imClient.listRecentOfflineUsers(since, until, BATCH_LIMIT);
        // 留 20 分钟重叠窗口：长期离线用户能被反复评估，直到打中 lastScene 闸（PRD §6.3.2-b）
        redis.opsForValue().set(cacheKey.dhPlanCursorOffline(), String.valueOf(now - thresholdMs));

        int generated = 0;
        for (Long userId : userIds) {
            try {
                // 三道闸（PRD §6.3.2-c，无 cooldown）：lastScene / 任务表去重 / 类型闸（im 天然只含 BH）
                if (DhTaskConst.LAST_SCENE_OFFLINE.equals(
                        redis.opsForValue().get(cacheKey.dhPlanLastScene(userId)))) continue;
                if (taskManager.existsPending(userId, DhTaskConst.SCENE_OFFLINE)) continue;

                if (dhPlanService.generateFor(userId, DhTaskConst.SCENE_OFFLINE) > 0) {
                    generated++;
                    redis.opsForValue().set(cacheKey.dhPlanLastScene(userId), DhTaskConst.LAST_SCENE_OFFLINE);
                }
            } catch (Exception e) {
                log.error("offline plan failed for userId={}", userId, e);
            }
        }
        if (!userIds.isEmpty()) {
            log.info("OfflinePlanGenerator: scanned={} generated={}", userIds.size(), generated);
        }
    }

    private long readCursor(long fallback) {
        String raw = redis.opsForValue().get(cacheKey.dhPlanCursorOffline());
        if (raw == null) {
            return fallback;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
