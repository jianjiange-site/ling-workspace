package com.dating.match.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 匹配关系。(user_id_low, user_id_high) UNIQUE，(a,b) 与 (b,a) 视为同一对。
 * 类名带 Record 后缀避免与 java.lang.Object#match 语义混淆；表名仍为 match。
 */
@Data
@TableName("match")
public class MatchRecord {

    @TableId(type = IdType.INPUT)
    private Long id;

    /** min(uid1, uid2) */
    private Long userIdLow;

    /** max(uid1, uid2) */
    private Long userIdHigh;

    private OffsetDateTime matchedAt;

    /** 入口动作维度：SWIPE_MATCH / SWIPE_SUPER_HI，见 MatchSource */
    private String source;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
