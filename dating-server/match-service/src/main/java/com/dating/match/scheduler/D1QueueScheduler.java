package com.dating.match.scheduler;

import com.dating.match.config.MatchCacheKey;
import com.dating.match.recommend.D1Generator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;

/**
 * D1 日更队列 cron（PRD §4.2 / §7.5）。
 * PRD: 每日美东 03:00；实现: UTC 07:00 固定 cron（DST 期间实际美东 02:00，
 * 接受半年期 1h 漂移，避免冬令时切换日跑两次或跳过）。
 * Redisson 锁 lock:match:d1:<date>：多实例只有抢到锁的跑。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class D1QueueScheduler {

    private final D1Generator    d1Generator;
    private final RedissonClient redisson;
    private final MatchCacheKey  cacheKey;

    // PRD: 每日美东 03:00 跑 D1 队列生成
    // 实现: UTC 07:00 固定 cron (DST 期间实际美东 02:00, 接受半年期 1h 漂移)
    @Scheduled(cron = "0 0 7 * * *", zone = "UTC")
    public void runDailyQueueGen() {
        String date = LocalDate.now(ZoneOffset.UTC).toString().replace("-", "");
        RLock lock = redisson.getLock(cacheKey.lockD1(date));
        boolean locked = false;
        try {
            locked = lock.tryLock(0, 1, TimeUnit.HOURS);
            if (!locked) {
                log.info("D1 cron skipped, another instance holds lock: date={}", date);
                return;
            }
            d1Generator.runDaily();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("D1 cron failed: date={}", date, e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
