package com.dating.payment.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 金币账户，每用户一行。免费 balance + 付费 paid_balance 双账户，乐观锁 version。
 */
@Data
@TableName("coin_accounts")
public class CoinAccount {

    /** 用户 id 即主键（非雪花） */
    @TableId(type = IdType.INPUT)
    private Long userId;

    /** 免费金币余额 */
    private Long balance;

    /** 付费金币余额 */
    private Long paidBalance;

    @Version
    private Integer version;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
