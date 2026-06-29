package com.dating.post.job;

import com.dating.post.service.FeedService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 每 5 分钟全量重建全网热门推荐池（Hacker News 热度打分 + 性别分桶）。
 * ShedLock 保证多实例只有一个跑，防重复 Job 浪费 PG。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedScoreJob {

    private final FeedService feedService;

    @Scheduled(fixedRate = 300_000, initialDelay = 30_000)
    @SchedulerLock(name = "post.feedScoreRebuild", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    public void rebuildPool() {
        long start = System.currentTimeMillis();
        try {
            feedService.rebuildRecommendPool();
        } catch (Exception e) {
            log.error("FeedScoreJob failed", e);
        }
        log.info("Feed score rebuild done, cost={}ms", System.currentTimeMillis() - start);
    }
}
