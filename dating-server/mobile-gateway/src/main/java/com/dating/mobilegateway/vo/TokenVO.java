package com.dating.mobilegateway.vo;

import lombok.Builder;
import lombok.Data;

/** 刷新出参（design §5.1 刷新流：轮换后返回新 access+refresh 对）。 */
@Data
@Builder
public class TokenVO {

    private String accessToken;
    private String refreshToken;
    private long   expiresIn;
}
