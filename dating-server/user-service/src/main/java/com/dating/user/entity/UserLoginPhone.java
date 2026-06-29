package com.dating.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/** user_login_phone：手机号 ↔ userId 绑定，唯一 (phone_e164, app_name)。 */
@Data
@TableName("user_login_phone")
public class UserLoginPhone {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String phoneE164;

    private String appName;

    private OffsetDateTime verifiedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
