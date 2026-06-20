package com.dating.post.manager;

import com.dating.post.entity.PostStat;
import com.dating.post.mapper.PostStatMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class PostStatManager {

    private final PostStatMapper postStatMapper;

    public PostStat getByPostId(long postId) {
        return postStatMapper.selectById(postId);
    }

    public List<PostStat> batchGetByPostIds(List<Long> postIds) {
        return postStatMapper.selectBatchIds(postIds);
    }

    public void incrementLikeCount(long postId, long delta) {
        postStatMapper.incrementLikeCount(postId, delta);
    }

    public void incrementCommentCount(long postId, long delta) {
        postStatMapper.incrementCommentCount(postId, delta);
    }
}
