package com.dating.match.scheduler;

import com.dating.match.config.MatchCacheKey;
import com.dating.match.config.SnowflakeIdGenerator;
import com.dating.match.constant.DhTaskConst;
import com.dating.match.constant.InteractionSource;
import com.dating.match.constant.UserType;
import com.dating.match.entity.DhInteractionTask;
import com.dating.match.manager.DhInteractionTaskManager;
import com.dating.match.manager.LikeRecordManager;
import com.dating.match.manager.VisitRecordManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * DH 任务执行器（PRD §6.3.3）：每分钟扫到期任务，UPSERT like/visit 后硬删任务行。
 * 每分钟最多 1000 条；UPSERT 失败不删行，下一轮重试。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LikeVisitorTaskExecutor {

    private static final int BATCH_LIMIT       = 1000;
    private static final int OVERDUE_WARN_MIN  = 5;

    private final DhInteractionTaskManager taskManager;
    private final LikeRecordManager        likeRecordManager;
    private final VisitRecordManager       visitRecordManager;
    private final SnowflakeIdGenerator     idGen;
    private final RedissonClient           redisson;
    private final MatchCacheKey            cacheKey;
    private final TransactionTemplate      txTemplate;

    @Scheduled(fixedDelay = 60_000)
    public void run() {
        RLock lock = redisson.getLock(cacheKey.lockDhPlanExecutor());
        boolean locked = false;
        try {
            locked = lock.tryLock(0, 60, TimeUnit.SECONDS);
            if (!locked) return;
            execute();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.error("LikeVisitorTaskExecutor failed", e);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private void execute() {
        List<DhInteractionTask> tasks = taskManager.dueTasks(BATCH_LIMIT);
        int done = 0;
        for (DhInteractionTask task : tasks) {
            try {
                // 独立短事务：UPSERT + 硬删（PRD §6.3.3）；失败保留行下一轮重试
                txTemplate.executeWithoutResult(status -> {
                    int source = task.getScene() == DhTaskConst.SCENE_ONLINE
                            ? InteractionSource.DH_PLAN_ONLINE : InteractionSource.DH_PLAN_OFFLINE;
                    if (task.getAction() == DhTaskConst.ACTION_LIKE) {
                        likeRecordManager.upsert(idGen.nextId(), task.getFromUserId(), task.getToUserId(),
                                UserType.DH.getCode(), source, task.getLikeContent());
                    } else {
                        visitRecordManager.upsert(idGen.nextId(), task.getFromUserId(), task.getToUserId(),
                                UserType.DH.getCode(), source);
                    }
                    taskManager.deleteById(task.getId());
                });
                done++;
            } catch (Exception e) {
                log.warn("dh task execute failed, will retry: taskId={}", task.getId(), e);
            }
        }
        if (!tasks.isEmpty()) {
            log.info("LikeVisitorTaskExecutor: due={} done={}", tasks.size(), done);
        }

        // 积压监控：到期 5min 仍未执行 → WARN，运营查 DH 池规模 / scheduler 健康（PRD §6.3.3）
        long overdue = taskManager.countOverdue(OVERDUE_WARN_MIN);
        if (overdue > 0) {
            log.warn("dh_interaction_task backlog: {} tasks overdue > {}min", overdue, OVERDUE_WARN_MIN);
        }
    }
}
