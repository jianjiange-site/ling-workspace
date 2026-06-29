package com.dating.user.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * user_info 主资料表，id 即对外 userId。
 * custom_avatar JSONB 用 JacksonTypeHandler 映射（需 autoResultMap=true）。
 */
@Data
@TableName(value = "user_info", autoResultMap = true)
public class UserInfo {

    /** 用户ID（对外业务主键） */
    @TableId(type = IdType.AUTO)
    private Long id;

    private String appName;

    /** placeholder 未补齐资料标志 */
    private Boolean pending;

    private String nickname;

    /** 0 未知 / 1 男 / 2 女 */
    private Integer gender;

    private LocalDate birthday;

    private Integer age;

    /** UI: Location */
    private String preferredLocation;

    private String bio;

    /** UI: Occupation；proto/VO 一律 occupation */
    private String profession;

    private String education;

    /** cm */
    private Integer height;

    /** 联系方式语义，非登录凭证 */
    private String phoneNumber;

    private String email;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private CustomAvatar customAvatar;

    /** DB 取值：0 正常 / 2 Banned / 5 Suspended（封禁判定 IN (2,5)） */
    private Integer regulationStatus;

    private OffsetDateTime lastOpenAt;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
