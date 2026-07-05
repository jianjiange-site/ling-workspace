package com.dating.mobilegateway.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 短信验证码下发入参（design §5.1）。 */
@Data
public class SendSmsReq {

    /** 手机号；服务端 / user-service 会再 normalize 到 E.164 */
    @NotBlank(message = "手机号不能为空")
    private String phone;
}
