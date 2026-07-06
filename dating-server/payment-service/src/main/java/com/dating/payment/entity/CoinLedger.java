package com.dating.payment.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 金币流水（append-only）。免费币与付费币变动分列记账。
 * idempotency_key 非空时 (user_id, idempotency_key) 唯一，支撑 ConsumeCoins 幂等。
 */
@Data
@TableName("coin_ledger")
public class CoinLedger {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    /** INCOME / EXPENSE */
    private String type;

    /** 免费币变动量 */
    private Long amount;

    /** 免费币变动后余额 */
    private Long balanceAfter;

    /** 付费币变动量 */
    private Long paidAmount;

    /** 付费币变动后余额 */
    private Long paidBalanceAfter;

    private String reason;

    /** 扩展 KV（JSONB） */
    private String extra;

    /** 幂等键，可空 */
    private String idempotencyKey;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
