package com.dating.match.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * match 远程副作用 outbox。RPC 失败落此表，MatchOutboxRetry 指数退避重试。
 */
@Data
@TableName("match_outbox")
public class MatchOutbox {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long matchId;

    /** ENSURE_CONVERSATION | SYSTEM_MSG | DH_OPENING，见 OutboxAction */
    private String action;

    /** JSONB：{"userIdLow":..,"userIdHigh":..,"dhUserId":..,"toUserId":..} 按 action 取用 */
    private String payloadJson;

    private Integer attempts;

    private OffsetDateTime nextRetryAt;

    /** PENDING | DONE | DEAD */
    private String status;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
