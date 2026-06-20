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
 * 每 60 秒把 Redis 评论数增量批量刷盘到 post_stats。
 * 与 LikeFlushJob 逻辑相同，共用同一个待刷盘集合 updated_set。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommentFlushJob {

    private final StringRedisTemplate redis;
    private final PostCacheKey        cacheKey;
    private final PostStatManager     statManager;

    private static final DefaultRedisScript<Long> GET_AND_RESET = new DefaultRedisScript<>(
            "local v = redis.call('GET', KEYS[1]); " +
            "if v then redis.call('SET', KEYS[1], '0') end; " +
            "return v and tonumber(v) or 0",
            Long.class
    );

    private static final int BATCH_SIZE = 100;

    @Scheduled(fixedRate = 60_000, initialDelay = 15_000)
    @SchedulerLock(name = "post.commentFlush", lockAtMostFor = "PT2M", lockAtLeastFor = "PT5S")
    public void flushComments() {
        Set<String> postIdStrs = redis.opsForSet()
                .distinctRandomMembers(cacheKey.updatedSet(), BATCH_SIZE);
        if (postIdStrs == null || postIdStrs.isEmpty()) return;

        int processed = 0;
        for (String postIdStr : postIdStrs) {
            try {
                long postId = Long.parseLong(postIdStr);
                String key  = cacheKey.commentIncr(postId);
                Long delta  = redis.execute(GET_AND_RESET, Collections.singletonList(key));
                if (delta != null && delta != 0) {
                    statManager.incrementCommentCount(postId, delta);
                }
                processed++;
            } catch (Exception e) {
                log.error("CommentFlushJob failed for postId={}", postIdStr, e);
            }
        }
        log.info("Comment flush completed, processed={}", processed);
    }
}
