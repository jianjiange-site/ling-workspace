package com.dating.match.service;

import com.dating.match.client.UserServiceClient;
import com.dating.match.constant.MatchSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

/**
 * DH 延迟匹配（PRD §5.2）：右划 DH 后 15s ~ 2min 均匀随机延迟触发 match，
 * 避免"一秒回应露馅"。进程内 TaskScheduler 小顶堆调度；
 * 服务重启丢 in-flight 任务是接受的 trade-off，不做持久化兜底。
 *
 * Super Hi 对 DH 不走这里（立即 match，见 SwipeService.superHi）。
 */
@Slf4j
@Component
public class DhDelayedMatchService {

    private static final long DELAY_MIN_MS = 15_000;
    private static final long DELAY_MAX_MS = 120_001;

    private final TaskScheduler     scheduler;
    private final MatchService      matchService;
    private final UserServiceClient userClient;

    public DhDelayedMatchService(@Qualifier("dhMatchScheduler") TaskScheduler scheduler,
                                 MatchService matchService,
                                 UserServiceClient userClient) {
        this.scheduler = scheduler;
        this.matchService = matchService;
        this.userClient = userClient;
    }

    /** swipe RIGHT 命中 DH 时调用，挂一个 15s-2min 后的回调 */
    public void scheduleDelayedMatch(long userId, long dhId) {
        long delayMs = ThreadLocalRandom.current().nextLong(DELAY_MIN_MS, DELAY_MAX_MS);
        scheduler.schedule(() -> fire(userId, dhId), Instant.now().plusMillis(delayMs));
        log.debug("DH delayed match scheduled: user={} dh={} delayMs={}", userId, dhId, delayMs);
    }

    private void fire(long userId, long dhId) {
        try {
            // 回调时 user / dh 可能已注销：存在性校验，失败丢日志不抛（PRD §8）
            if (!userClient.exists(userId) || !userClient.exists(dhId)) {
                log.info("DH delayed match skipped, user gone: user={} dh={}", userId, dhId);
                return;
            }
            matchService.createMatch(userId, dhId, MatchSource.SWIPE_MATCH, dhId);
        } catch (Exception e) {
            log.error("DH delayed match failed: user={} dh={}", userId, dhId, e);
        }
    }
}
