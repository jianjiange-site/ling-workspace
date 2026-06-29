package com.dating.post.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.post.entity.PostLike;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PostLikeMapper extends BaseMapper<PostLike> {

    /**
     * 幂等 upsert 点赞记录。
     * 影响行数=0 表示状态未变（幂等）；影响行数=1 表示状态真变化。
     */
    int upsert(@Param("userId") Long userId,
               @Param("postId") Long postId,
               @Param("status") Integer status);
}
