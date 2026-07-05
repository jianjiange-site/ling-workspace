package com.dating.mobilegateway.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 资料编辑入参（design §5.2）。仅 7 个标量；null=不改（patch 语义，下游按 wrapper 跳过）。
 * 长度上限与 user-service 一致，重校验在下游，这里做前置友好提示。
 */
@Data
public class UpdateProfileReq {

    @Size(max = 64, message = "昵称不能超过 64 字符")
    private String nickname;

    private Integer age;

    @Size(max = 128, message = "地区不能超过 128 字符")
    private String location;

    @Size(max = 500, message = "简介不能超过 500 字符")
    private String bio;

    private String occupation;

    @Size(max = 128, message = "学历不能超过 128 字符")
    private String education;

    /** 身高 cm */
    private Integer height;
}
