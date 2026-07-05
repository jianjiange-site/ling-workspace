package com.dating.mobilegateway.vo;

import lombok.Builder;
import lombok.Data;

/** 登录出参（design §5.1 登录流返回体）。 */
@Data
@Builder
public class LoginVO {

    private String accessToken;
    private String refreshToken;
    /** IM 票据（im-service 未接入时为空，App 端可降级，design §5.3） */
    private String userSig;
    /** access token 有效期（秒） */
    private long expiresIn;
    private long userId;
    /** true=placeholder 新建，需走 onboarding（design §5.1） */
    private boolean pending;
}
