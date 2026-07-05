package com.dating.mobilegateway.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 三方授权登录入参（design §5.1）。 */
@Data
public class LoginThirdPartyReq {

    /** 三方平台：GOOGLE / APPLE / FACEBOOK */
    @NotBlank(message = "三方平台不能为空")
    private String platform;

    /** 三方颁发的凭证（id_token / identity_token 等），网关校验后取三方 userId */
    @NotBlank(message = "三方登录凭证不能为空")
    private String thirdPartyToken;

    @NotBlank(message = "设备 id 不能为空")
    private String deviceId;

    /** 设备平台：IOS / ANDROID */
    private String devicePlatform;
}
