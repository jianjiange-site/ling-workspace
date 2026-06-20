package com.dating.post.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.post.entity.PostStat;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface PostStatMapper extends BaseMapper<PostStat> {

    /** 增量加法刷盘点赞数（非覆盖，Job 乱序重叠安全） */
    @Update("UPDATE post_stats SET like_count = like_count + #{delta}, updated_at = NOW() WHERE post_id = #{postId}")
    int incrementLikeCount(@Param("postId") Long postId, @Param("delta") long delta);

    /** 增量加法刷盘评论数 */
    @Update("UPDATE post_stats SET comment_count = comment_count + #{delta}, updated_at = NOW() WHERE post_id = #{postId}")
    int incrementCommentCount(@Param("postId") Long postId, @Param("delta") long delta);
}
