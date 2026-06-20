package com.dating.post.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("post_comments")
public class PostComment {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 业务主键，对外暴露 */
    private Long commentId;

    private Long postId;

    private Long userId;

    /** 根评论 ID；自身是根评论则为 0 */
    private Long rootId;

    /** 直接父评论 ID；一级评论为 0 */
    private Long parentId;

    /** 被回复人 user_id；一级评论为 0 */
    private Long replyToUserId;

    private String content;

    /** 1=正常 0=已删 */
    private Integer status;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
