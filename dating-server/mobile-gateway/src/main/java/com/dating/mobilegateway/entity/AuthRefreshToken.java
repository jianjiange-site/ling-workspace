package com.dating.mobilegateway.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.OffsetDateTime;

/** auth_refresh_token：opaque refresh token 的 SHA-256 hash 记录，唯一 token_hash。 */
@Data
@TableName("auth_refresh_token")
public class AuthRefreshToken {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String deviceId;

    /** refresh token 的 SHA-256 hex（不存明文） */
    private String tokenHash;

    /** 1 active / 2 used / 3 revoked（见 AuthConstants） */
    private Integer status;

    private OffsetDateTime expiredAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
