package com.dating.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/** user_device_registration：设备 ↔ userId 绑定（快速登录），唯一 (device_id, platform, app_name)。 */
@Data
@TableName("user_device_registration")
public class UserDeviceRegistration {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String deviceId;

    /** 1 iOS / 2 Android */
    private Integer platform;

    private String appName;

    /** 1 有效 / 0 失效 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
