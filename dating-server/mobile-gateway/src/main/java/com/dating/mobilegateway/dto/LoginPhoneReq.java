package com.dating.mobilegateway.dto;

import com.dating.mobilegateway.constant.AuthConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/** 手机验证码登录入参（design §5.1）。 */
@Data
public class LoginPhoneReq {

    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = AuthConstants.PHONE_REGEX, message = "手机号格式不正确")
    private String phone;

    @NotBlank(message = "验证码不能为空")
    private String smsCode;

    @NotBlank(message = "设备 id 不能为空")
    private String deviceId;

    /** 设备平台：IOS / ANDROID（可空，非法回落 UNSPECIFIED） */
    private String platform;
}
