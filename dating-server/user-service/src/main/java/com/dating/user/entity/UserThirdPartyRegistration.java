package com.dating.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/** user_third_party_registration：第三方账号 ↔ userId 绑定，唯一 (platform, third_party_user_id)。 */
@Data
@TableName("user_third_party_registration")
public class UserThirdPartyRegistration {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 1 Google / 2 Apple / 3 Facebook */
    private Integer platform;

    private String thirdPartyUserId;

    private String googleEmail;

    private String appName;

    /** 1 有效 / 0 解绑 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
}
