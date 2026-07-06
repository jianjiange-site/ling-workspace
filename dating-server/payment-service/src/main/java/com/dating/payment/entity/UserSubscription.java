package com.dating.payment.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 订阅记录，生效中（deleted=0）每用户仅一条（部分唯一索引）。
 * tier 取值 1=FREE 2=WEEKLY 3=MONTHLY 4=YEARLY，对齐 payment.proto SubscriptionTier。
 */
@Data
@TableName("user_subscription")
public class UserSubscription {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    private Integer tier;

    /** 到期时间；NULL 或 < now() 视为过期 */
    private OffsetDateTime expiresAt;

    /** IAP_APPLE / IAP_GOOGLE / TEST / ADMIN */
    private String source;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
