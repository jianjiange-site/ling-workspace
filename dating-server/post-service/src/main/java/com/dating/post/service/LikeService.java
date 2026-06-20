package com.dating.post.service;

import com.dating.post.config.PostCacheKey;
import com.dating.post.constant.LikeStatus;
import com.dating.post.exception.BizException;
import com.dating.post.manager.PostLikeManager;
import com.dating.post.manager.PostManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Slf4j
@Service
@RequiredArgsConstructor
public class LikeService {

    private final PostLikeManager    likeManager;
    private final PostManager        postManager;
    private final StringRedisTemplate redis;
    private final PostCacheKey        cacheKey;

    private static final Duration TTL_7D = Duration.ofDays(7);

    /**
     * @param action true=点赞 false=取消
     */
    public void actionLike(long userId, long postId, boolean action) {
        if (postManager.getByPostId(postId) == null) throw BizException.postNotFound();

        int status  = action ? LikeStatus.LIKED.getCode() : LikeStatus.CANCELLED.getCode();
        boolean changed = likeManager.upsert(userId, postId, status);

        if (changed) {
            // 写 Redis 增量（+1 / -1），由 LikeFlushJob 批量刷盘到 post_stats
            String incrKey = cacheKey.likeIncr(postId);
            if (action) {
                redis.opsForValue().increment(incrKey);
            } else {
                redis.opsForValue().decrement(incrKey);
            }
            redis.expire(incrKey, TTL_7D);
            // 标记此帖有待刷盘增量
            redis.opsForSet().add(cacheKey.updatedSet(), String.valueOf(postId));
            redis.expire(cacheKey.updatedSet(), TTL_7D);
        }

        log.info("Like action: userId={} postId={} liked={} changed={}", userId, postId, action, changed);
    }
}
