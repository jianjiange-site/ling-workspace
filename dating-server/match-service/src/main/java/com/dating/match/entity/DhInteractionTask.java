package com.dating.match.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * DH 模拟互动任务。短生命周期：generator 写、executor 读+硬删，无逻辑删除。
 */
@Data
@TableName("dh_interaction_task")
public class DhInteractionTask {

    @TableId(type = IdType.INPUT)
    private Long id;

    /** DH user_id（发起方） */
    private Long fromUserId;

    /** 真人 user_id（接收方） */
    private Long toUserId;

    /** 1=LIKE 2=VISIT，见 DhTaskAction */
    private Integer action;

    /** 1=ONLINE 2=OFFLINE，见 DhPlanScene */
    private Integer scene;

    /** 计划执行时刻；executor 扫 WHERE execute_time <= now() */
    private OffsetDateTime executeTime;

    /** action=LIKE 才填；VISIT 为 NULL */
    private String likeContent;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
