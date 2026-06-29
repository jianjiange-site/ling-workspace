package com.dating.post.service;

import com.dating.post.config.PostCacheKey;
import com.dating.post.entity.Post;
import com.dating.post.entity.PostImage;
import com.dating.post.entity.PostStat;
import com.dating.post.exception.BizException;
import com.dating.post.manager.PostManager;
import com.dating.post.manager.PostStatManager;
import lombok.Builder;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PostReadService {

    private final PostManager       postManager;
    private final PostStatManager   statManager;
    private final StringRedisTemplate redis;
    private final PostCacheKey      cacheKey;

    @Data
    @Builder
    public static class PostDetail {
        private long   postId;
        private long   userId;
        private String content;
        private List<String> imageKeys;
        private long   likeCount;
        private long   commentCount;
        private long   createdAt;
    }

    public PostDetail getPostDetail(long postId) {
        // 先查缓存
        String key = cacheKey.postDetail(postId);
        String cachedUserId = (String) redis.opsForHash().get(key, "userId");
        if (cachedUserId != null) {
            return buildFromCache(key, postId);
        }
        // 缓存未命中，回源 DB
        Post post = postManager.getByPostId(postId);
        if (post == null) throw BizException.postNotFound();

        List<PostImage> images = postManager.getImagesByPostId(postId);
        PostStat stat = statManager.getByPostId(postId);

        long likeIncr    = getLongFromRedis(cacheKey.likeIncr(postId));
        long commentIncr = getLongFromRedis(cacheKey.commentIncr(postId));

        long likeCount    = (stat == null ? 0L : stat.getLikeCount())    + likeIncr;
        long commentCount = (stat == null ? 0L : stat.getCommentCount()) + commentIncr;

        return PostDetail.builder()
                .postId(post.getPostId())
                .userId(post.getUserId())
                .content(post.getContent())
                .imageKeys(images.stream().map(PostImage::getImageKey).toList())
                .likeCount(likeCount)
                .commentCount(commentCount)
                .createdAt(post.getCreatedAt() == null ? 0L
                        : post.getCreatedAt().toEpochSecond())
                .build();
    }

    public List<PostDetail> listUserPosts(long targetUserId, long cursor, int pageSize) {
        List<Post> posts = postManager.listByUserId(targetUserId, cursor, pageSize);
        List<PostDetail> result = new ArrayList<>();
        for (Post p : posts) {
            try {
                result.add(getPostDetail(p.getPostId()));
            } catch (Exception e) {
                log.warn("Skip deleted post: postId={}", p.getPostId());
            }
        }
        return result;
    }

    private PostDetail buildFromCache(String key, long postId) {
        String imageKeysRaw = (String) redis.opsForHash().get(key, "imageKeys");
        List<String> imageKeys = (imageKeysRaw == null || imageKeysRaw.isBlank())
                ? Collections.emptyList()
                : Arrays.asList(imageKeysRaw.split(","));

        PostStat stat = statManager.getByPostId(postId);
        long likeIncr    = getLongFromRedis(cacheKey.likeIncr(postId));
        long commentIncr = getLongFromRedis(cacheKey.commentIncr(postId));

        return PostDetail.builder()
                .postId(postId)
                .userId(parseLong(redis.opsForHash().get(key, "userId")))
                .content((String) redis.opsForHash().get(key, "content"))
                .imageKeys(imageKeys)
                .likeCount((stat == null ? 0L : stat.getLikeCount())    + likeIncr)
                .commentCount((stat == null ? 0L : stat.getCommentCount()) + commentIncr)
                .createdAt(parseLong(redis.opsForHash().get(key, "createdAt")))
                .build();
    }

    private long getLongFromRedis(String key) {
        String val = redis.opsForValue().get(key);
        if (val == null) return 0L;
        try { return Long.parseLong(val); } catch (NumberFormatException e) { return 0L; }
    }

    private long parseLong(Object val) {
        if (val == null) return 0L;
        try { return Long.parseLong(val.toString()); } catch (NumberFormatException e) { return 0L; }
    }
}
