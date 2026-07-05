package com.dating.mobilegateway.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 刷新 token 入参（design §5.1 刷新流）。 */
@Data
public class RefreshReq {

    @NotBlank(message = "refresh_token 不能为空")
    private String refreshToken;
}
