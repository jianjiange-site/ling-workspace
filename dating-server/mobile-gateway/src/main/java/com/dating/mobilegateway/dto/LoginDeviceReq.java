package com.dating.mobilegateway.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 快速登录（设备 id）入参（design §5.1）。 */
@Data
public class LoginDeviceReq {

    @NotBlank(message = "设备 id 不能为空")
    private String deviceId;

    /** 设备平台：IOS / ANDROID */
    private String platform;
}
