package com.dating.post.manager;

import com.dating.post.mapper.PostLikeMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PostLikeManager {

    private final PostLikeMapper postLikeMapper;

    /**
     * 幂等 upsert。
     * @return true 表示状态真的变化了（影响行数=1），false 表示幂等（影响行数=0）
     */
    public boolean upsert(long userId, long postId, int status) {
        return postLikeMapper.upsert(userId, postId, status) == 1;
    }
}
