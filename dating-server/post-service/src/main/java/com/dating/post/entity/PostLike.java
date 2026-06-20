package com.dating.post.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 点赞幂等记录。
 * 联合主键 (user_id, post_id)；取消点赞 UPDATE status=0，不 DELETE。
 */
@Data
@TableName("post_likes")
public class PostLike {

    private Long userId;

    private Long postId;

    /** 1=已赞 0=已取消 */
    private Integer status;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;
}
