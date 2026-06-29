package com.dating.post.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("post_stats")
public class PostStat {

    @TableId
    private Long postId;

    /** 已刷盘点赞数；实时值 = likeCount + Redis incr */
    private Integer likeCount;

    /** 已刷盘评论数；实时值 = commentCount + Redis incr */
    private Integer commentCount;

    private OffsetDateTime updatedAt;
}
