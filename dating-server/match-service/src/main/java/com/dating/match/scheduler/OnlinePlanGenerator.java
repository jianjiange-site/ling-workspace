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

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * ONLINE 场景 DH 计划生成（PRD §6.3.1）：每分钟扫 im-service 在线增量，
 * 给刚上线的 BH 用户生成 drip 式 DH like/visit 任务。
 * 信号源：im-service.ListOnlineUserIds（OpenIM 上线回调驱动，天然只含 BH）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OnlinePlanGenerator {

    private static final int  BATCH_LIMIT        = 5000;
    private static final long MAX_LOOKBACK_MS    = Duration.ofMinutes(30).toMillis();
    private static final long INITIAL_LOOKBACK_MS = Duration.ofMinutes(1).toMillis();

    private final ImServiceClient          imClient;
    private final DhPlanService            dhPlanService;
    private final DhInteractionTaskManager taskManager;
    private final RedissonClient           redisson;
    private final StringRedisTemplate      redis;
    private final MatchCacheKey            cacheKey;
    private final MatchProperties          props;

    @Scheduled(fixedDelay = 60_000)
    public void run() {
        RLock lock = redisson.getLock(cacheKey.lockDhPlanOnlineSweep());
        boolean locked = false;
        try {
            // 抢不到直接 skip 本轮，不阻塞等待（PRD §7.6）
            locked = lock.tryLock(0, 60, TimeUnit.SECONDS);
            if (!locked) return;
            sweep();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("OnlinePlanGenerator sweep failed", e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private void sweep() {
        long now = System.currentTimeMillis();
        long cursor = readCursor(now);
        // 游标长期不动（超 30min）→ 告警 + 重置，防堆积扫不动（PRD §8）
        if (now - cursor > MAX_LOOKBACK_MS) {
            log.warn("online cursor lag over 30min ({}ms), reset to now-1min", now - cursor);
            cursor = now - INITIAL_LOOKBACK_MS;
        }

        List<Long> userIds = imClient.listOnlineUserIds(cursor, now, BATCH_LIMIT);
        // RPC 返回完成立即推进游标：同一用户单个 sweep 内只处理一次（PRD §6.3.1-b）
        redis.opsForValue().set(cacheKey.dhPlanCursorOnline(), String.valueOf(now));

        int generated = 0;
        for (Long userId : userIds) {
            try {
                // 三道闸（PRD §6.3.1-c）：cooldown / 任务表去重 / 类型闸（im 返回天然只含 BH）
                if (Boolean.TRUE.equals(redis.hasKey(cacheKey.dhPlanCooldown(userId)))) continue;
                if (taskManager.existsPending(userId, DhTaskConst.SCENE_ONLINE)) continue;

                if (dhPlanService.generateFor(userId, DhTaskConst.SCENE_ONLINE) > 0) {
                    generated++;
                    redis.opsForValue().set(cacheKey.dhPlanCooldown(userId), "1",
                            props.getDhPlan().getOnlineCooldownSeconds(), TimeUnit.SECONDS);
                    redis.opsForValue().set(cacheKey.dhPlanLastScene(userId), DhTaskConst.LAST_SCENE_ONLINE);
                }
            } catch (Exception e) {
                log.error("online plan failed for userId={}", userId, e);
            }
        }
        if (!userIds.isEmpty()) {
            log.info("OnlinePlanGenerator: scanned={} generated={}", userIds.size(), generated);
        }
    }

    private long readCursor(long now) {
        String raw = redis.opsForValue().get(cacheKey.dhPlanCursorOnline());
        if (raw == null) {
            return now - INITIAL_LOOKBACK_MS;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            return now - INITIAL_LOOKBACK_MS;
        }
    }
}
