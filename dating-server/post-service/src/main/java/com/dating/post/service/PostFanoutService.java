package com.dating.post.service;

import com.dating.post.client.UserClient;
import com.dating.post.config.PostCacheKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

/**
 * 写扩散：发帖后异步把 postId 推送到所有关注者的 timeline ZSet。
 * 约会场景好友数有上限（≤几百），选写扩散（push），读 Feed 时 O(1) ZREVRANGE。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostFanoutService {

    private final UserClient          userClient;
    private final StringRedisTemplate redis;
    private final PostCacheKey        cacheKey;

    private static final int      MAX_TIMELINE = 100;
    private static final Duration TTL_7D       = Duration.ofDays(7);

    @Async
    public void fanoutToFollowers(long postId, long authorId, long epochSeconds) {
        List<Long> followers;
        try {
            followers = userClient.getFriendUserIds(authorId);
        } catch (Exception e) {
            log.warn("Fanout skipped: userClient.getFriendUserIds failed, authorId={}", authorId, e);
            return;
        }
        if (followers.isEmpty()) return;

        for (Long followerId : followers) {
            try {
                String key = cacheKey.userTimeline(followerId);
                redis.opsForZSet().add(key, String.valueOf(postId), epochSeconds);
                Long size = redis.opsForZSet().size(key);
                if (size != null && size > MAX_TIMELINE) {
                    redis.opsForZSet().removeRange(key, 0, size - MAX_TIMELINE - 1);
                }
                redis.expire(key, TTL_7D);
            } catch (Exception e) {
                log.warn("Fanout failed for followerId={}, postId={}", followerId, postId, e);
            }
        }
        log.info("Fanout complete: postId={} followers={}", postId, followers.size());
    }
}
