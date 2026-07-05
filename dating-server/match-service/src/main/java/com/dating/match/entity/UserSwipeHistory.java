package com.dating.match.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

@Data
@TableName("user_swipe_history")
public class UserSwipeHistory {

    /** 雪花 ID，应用层生成 */
    @TableId(type = IdType.INPUT)
    private Long id;

    private Long userId;

    private Long targetUserId;

    /** 1=BH 2=DH，见 UserType */
    private Integer targetUserType;

    /** 1=LEFT 2=RIGHT 3=SUPER_HI，见 SwipeDirection */
    private Integer direction;

    private OffsetDateTime swipedAt;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
