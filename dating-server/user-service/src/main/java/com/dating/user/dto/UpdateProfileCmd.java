package com.dating.user.dto;

import lombok.Data;

/**
 * UpdateProfile 动态编辑入参（design §5.2，仅 7 个标量字段）。
 * 字段为 null 表示「未传，不修改」（proto wrapper 未 set），grpc 层翻译时只填已传字段。
 */
@Data
public class UpdateProfileCmd {
    private String  nickname;
    private Integer age;
    private String  location;
    private String  bio;
    private String  occupation;
    private String  education;
    private Integer height;
}
