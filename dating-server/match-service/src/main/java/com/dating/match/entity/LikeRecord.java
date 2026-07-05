package com.dating.match.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 单向未回应的喜欢。UNIQUE (from_user_id, to_user_id)，UPSERT 更新 source / liked_at。
 * 一旦触发 match，createMatch 同事务 DELETE 双向 like_record。
 */
@Data
@TableName("like_record")
public class LikeRecord {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long fromUserId;

    private Long toUserId;

    /** 1=BH 2=DH */
    private Integer fromUserType;

    /** 1=SWIPE_RIGHT 2=DH_PLAN_ONLINE 3=DH_PLAN_OFFLINE，见 LikeSource */
    private Integer source;

    /** DH 任务携带的文案；真人 swipe 为 NULL */
    private String likeContent;

    private OffsetDateTime likedAt;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
