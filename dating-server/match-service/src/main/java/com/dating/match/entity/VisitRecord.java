package com.dating.match.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 主页访问记录。UNIQUE (from_user_id, to_user_id)，UPSERT 累加 visit_count。
 */
@Data
@TableName("visit_record")
public class VisitRecord {

    @TableId(type = IdType.INPUT)
    private Long id;

    private Long fromUserId;

    private Long toUserId;

    /** 1=BH 2=DH */
    private Integer fromUserType;

    /** 1=PROFILE_VIEW 2=DH_PLAN_ONLINE 3=DH_PLAN_OFFLINE，见 VisitSource */
    private Integer source;

    private Integer visitCount;

    private OffsetDateTime visitedAt;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
