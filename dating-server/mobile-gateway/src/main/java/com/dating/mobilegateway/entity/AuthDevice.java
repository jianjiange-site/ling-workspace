package com.dating.mobilegateway.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/** auth_device：网关设备指纹，唯一 (user_id, device_id)。 */
@Data
@TableName("auth_device")
public class AuthDevice {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String deviceId;

    /** 0 未知 / 1 iOS / 2 Android */
    private Integer platform;

    private String appName;

    private OffsetDateTime lastLoginAt;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
