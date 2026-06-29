package com.dating.post.job;

import com.dating.post.config.PostCacheKey;
import com.dating.post.manager.PostStatManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;

/**
 * 每 60 秒把 Redis 点赞增量批量刷盘到 post_stats。
 * 使用 Lua 脚本原子执行 GET + SET 0，防止并发点赞丢失。
 * ShedLock 保证多实例部署时只有一个实例执行。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LikeFlushJob {

    private final StringRedisTemplate redis;
    private final PostCacheKey        cacheKey;
    private final PostStatManager     statManager;

    /** Lua: 原子取走增量并归零，期间新点赞写回 1 不会丢 */
    private static final DefaultRedisScript<Long> GET_AND_RESET = new DefaultRedisScript<>(
            "local v = redis.call('GET', KEYS[1]); " +
            "if v then redis.call('SET', KEYS[1], '0') end; " +
            "return v and tonumber(v) or 0",
            Long.class
    );

    private static final int BATCH_SIZE = 100;

    @Scheduled(fixedRate = 60_000)
    @SchedulerLock(name = "post.likeFlush", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void flushLikes() {
        Set<String> postIdStrs = redis.opsForSet()
                .distinctRandomMembers(cacheKey.updatedSet(), BATCH_SIZE);
        if (postIdStrs == null || postIdStrs.isEmpty()) return;

        int processed = 0;
        for (String postIdStr : postIdStrs) {
            try {
                long postId = Long.parseLong(postIdStr);
                String key  = cacheKey.likeIncr(postId);
                Long delta  = redis.execute(GET_AND_RESET, Collections.singletonList(key));
                if (delta != null && delta != 0) {
                    statManager.incrementLikeCount(postId, delta);
                }
                redis.opsForSet().remove(cacheKey.updatedSet(), postIdStr);
                processed++;
            } catch (Exception e) {
                log.error("LikeFlushJob failed for postId={}", postIdStr, e);
            }
        }
        log.info("Like flush completed, processed={}", processed);
    }
}
