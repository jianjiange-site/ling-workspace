package com.dating.mobilegateway.service;

import com.dating.mobilegateway.dto.LoginDeviceReq;
import com.dating.mobilegateway.dto.LoginPhoneReq;
import com.dating.mobilegateway.dto.LoginThirdPartyReq;
import com.dating.mobilegateway.vo.LoginVO;
import com.dating.mobilegateway.vo.TokenVO;

/**
 * 鉴权编排（design §5.1）。三种登录方式 + 刷新 + 登出，全部内聚在网关，不出 RPC。
 */
public interface AuthService {

    /** 下发短信验证码 */
    void sendSmsCode(String phone);

    /** 手机验证码登录 */
    LoginVO loginByPhone(LoginPhoneReq req, String appName);

    /** 三方授权登录 */
    LoginVO loginByThirdParty(LoginThirdPartyReq req, String appName);

    /** 快速登录（设备 id） */
    LoginVO loginByDevice(LoginDeviceReq req, String appName);

    /**
     * 刷新：轮换 access+refresh（design §5.1）。
     * @param deviceId 当前设备（可空）；非空时校验与签发设备一致
     */
    TokenVO refresh(String refreshToken, String deviceId);

    /** 登出：拉黑当前 access(jti) + 撤销该用户全部 active refresh */
    void logout(String accessToken);
}
