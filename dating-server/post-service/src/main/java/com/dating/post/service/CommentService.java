package com.dating.post.service;

import com.dating.post.config.PostCacheKey;
import com.dating.post.config.SnowflakeIdGenerator;
import com.dating.post.constant.ErrorCode;
import com.dating.post.entity.PostComment;
import com.dating.post.exception.BizException;
import com.dating.post.manager.PostCommentManager;
import com.dating.post.manager.PostManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class CommentService {

    private final PostCommentManager  commentManager;
    private final PostManager         postManager;
    private final StringRedisTemplate redis;
    private final PostCacheKey        cacheKey;
    private final SnowflakeIdGenerator snowflake;

    private static final int  MAX_ZSET_SIZE = 200;
    private static final Duration TTL_7D   = Duration.ofDays(7);

    public long createComment(long userId, long postId, String content,
                              long rootId, long parentId) {
        if (content == null || content.isBlank()) {
            throw BizException.of(ErrorCode.COMMENT_EMPTY);
        }
        if (content.length() > 512) {
            throw BizException.of(ErrorCode.COMMENT_TOO_LONG);
        }
        if (postManager.getByPostId(postId) == null) throw BizException.postNotFound();

        long commentId = snowflake.nextId();
        PostComment c  = new PostComment();
        c.setCommentId(commentId);
        c.setPostId(postId);
        c.setUserId(userId);
        c.setRootId(rootId);
        c.setParentId(parentId);
        c.setReplyToUserId(0L);
        c.setContent(content);
        c.setStatus(1);
        c.setDeleted(0);
        commentManager.insert(c);

        // Redis ZSet 最新 200 条窗口
        String zsetKey = cacheKey.commentZset(postId);
        redis.opsForZSet().add(zsetKey, String.valueOf(commentId), commentId);
        Long size = redis.opsForZSet().size(zsetKey);
        if (size != null && size > MAX_ZSET_SIZE) {
            redis.opsForZSet().removeRange(zsetKey, 0, size - MAX_ZSET_SIZE - 1);
        }
        redis.expire(zsetKey, TTL_7D);

        // 更新评论计数增量
        String incrKey = cacheKey.commentIncr(postId);
        redis.opsForValue().increment(incrKey);
        redis.expire(incrKey, TTL_7D);
        redis.opsForSet().add(cacheKey.updatedSet(), String.valueOf(postId));
        redis.expire(cacheKey.updatedSet(), TTL_7D);

        return commentId;
    }

    public List<PostComment> listComments(long postId, long cursor, int pageSize) {
        String zsetKey = cacheKey.commentZset(postId);
        double maxScore = cursor > 0 ? cursor - 1 : Double.MAX_VALUE;
        Set<String> ids = redis.opsForZSet()
                .reverseRangeByScore(zsetKey, Double.MIN_VALUE, maxScore, 0, pageSize);

        if (ids != null && !ids.isEmpty()) {
            List<PostComment> result = new ArrayList<>();
            for (String id : ids) {
                PostComment c = commentManager.getByCommentId(Long.parseLong(id));
                if (c != null) result.add(c);
            }
            return result;
        }
        // 冷路：回源 DB
        return commentManager.listByPostId(postId, cursor, pageSize);
    }

    public void deleteComment(long commentId, long operatorId) {
        PostComment c = commentManager.getByCommentId(commentId);
        if (c == null) throw BizException.commentNotFound();
        if (!c.getUserId().equals(operatorId)) throw BizException.permissionDenied();

        commentManager.softDelete(commentId);

        // 从 ZSet 移除
        redis.opsForZSet().remove(cacheKey.commentZset(c.getPostId()), String.valueOf(commentId));

        // 评论计数减 1
        String incrKey = cacheKey.commentIncr(c.getPostId());
        redis.opsForValue().decrement(incrKey);
        redis.opsForSet().add(cacheKey.updatedSet(), String.valueOf(c.getPostId()));
    }
}
