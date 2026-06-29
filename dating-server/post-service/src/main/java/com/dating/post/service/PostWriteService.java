package com.dating.post.service;

import com.dating.post.client.UserClient;
import com.dating.post.config.PostCacheKey;
import com.dating.post.config.SnowflakeIdGenerator;
import com.dating.post.constant.ErrorCode;
import com.dating.post.constant.PostStatus;
import com.dating.post.entity.Post;
import com.dating.post.entity.PostImage;
import com.dating.post.exception.BizException;
import com.dating.post.manager.PostManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PostWriteService {

    private final PostManager          postManager;
    private final SnowflakeIdGenerator snowflake;
    private final StringRedisTemplate  redis;
    private final PostCacheKey         cacheKey;
    private final UserClient           userClient;
    private final PostFanoutService    fanoutService;

    private static final Duration TTL_7D = Duration.ofDays(7);

    public long createPost(long userId, String content, List<String> imageKeys) {
        if (content == null || content.isBlank()) {
            throw BizException.of(ErrorCode.CONTENT_EMPTY);
        }
        if (content.length() > 1024) {
            throw BizException.of(ErrorCode.CONTENT_TOO_LONG);
        }
        if (imageKeys != null && imageKeys.size() > 9) {
            throw BizException.of(ErrorCode.IMAGE_COUNT_EXCEEDED);
        }

        long postId = snowflake.nextId();

        // Step 3: 事务写库（posts + post_images + post_stats）
        Post post = new Post();
        post.setPostId(postId);
        post.setUserId(userId);
        post.setContent(content);
        post.setStatus(PostStatus.NORMAL.getCode());
        post.setDeleted(0);

        List<PostImage> images = new ArrayList<>();
        if (imageKeys != null) {
            for (int i = 0; i < imageKeys.size(); i++) {
                PostImage img = new PostImage();
                img.setPostId(postId);
                img.setSortOrder(i);
                img.setImageKey(imageKeys.get(i));
                images.add(img);
            }
        }
        postManager.createPost(post, images);

        // Step 4: Redis 缓存帖子详情（best-effort，失败不影响主流程）
        try {
            cachePostDetail(postId, userId, content, imageKeys);
        } catch (Exception e) {
            log.warn("Cache post detail failed, postId={}", postId, e);
        }

        // Step 5: 同步写冷启动池（毫秒级，无需异步）
        try {
            boolean isMale = userClient.isMale(userId);
            String poolKey = cacheKey.feedColdStart(isMale ? "male" : "female");
            double score   = System.currentTimeMillis() / 1000.0;
            redis.opsForZSet().add(poolKey, String.valueOf(postId), score);
            redis.expire(poolKey, TTL_7D);
            Long size = redis.opsForZSet().size(poolKey);
            if (size != null && size > 10_000) {
                redis.opsForZSet().removeRange(poolKey, 0, size - 10_001);
            }
        } catch (Exception e) {
            log.warn("Cold-start pool update failed, postId={}", postId, e);
        }

        // Step 6: 异步写扩散到关注者 timeline
        fanoutService.fanoutToFollowers(postId, userId, System.currentTimeMillis() / 1000L);

        log.info("Post created: postId={} userId={} images={}", postId, userId,
                imageKeys == null ? 0 : imageKeys.size());
        return postId;
    }

    public void deletePost(long postId, long operatorId) {
        Post post = postManager.getByPostId(postId);
        if (post == null) throw BizException.postNotFound();
        if (!post.getUserId().equals(operatorId)) throw BizException.permissionDenied();

        postManager.softDeletePost(postId);

        // 删除详情缓存
        redis.delete(cacheKey.postDetail(postId));

        // 从冷启动池移除（无需关心性别，两个池都尝试删）
        redis.opsForZSet().remove(cacheKey.feedColdStart("male"),   String.valueOf(postId));
        redis.opsForZSet().remove(cacheKey.feedColdStart("female"), String.valueOf(postId));

        // 移出待刷盘集合
        redis.opsForSet().remove(cacheKey.updatedSet(), String.valueOf(postId));

        log.info("Post deleted: postId={} by userId={}", postId, operatorId);
    }

    private void cachePostDetail(long postId, long userId, String content, List<String> imageKeys) {
        String key = cacheKey.postDetail(postId);
        redis.opsForHash().put(key, "postId",    String.valueOf(postId));
        redis.opsForHash().put(key, "userId",    String.valueOf(userId));
        redis.opsForHash().put(key, "content",   content);
        redis.opsForHash().put(key, "imageKeys", imageKeys == null ? "" : String.join(",", imageKeys));
        redis.opsForHash().put(key, "createdAt", String.valueOf(System.currentTimeMillis() / 1000L));
        redis.expire(key, TTL_7D);
    }
}
