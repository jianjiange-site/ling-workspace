package com.dating.mobilegateway.controller;

import com.dating.mobilegateway.common.Result;
import com.dating.mobilegateway.constant.AppName;
import com.dating.mobilegateway.constant.AuthConstants;
import com.dating.mobilegateway.dto.*;
import com.dating.mobilegateway.service.AuthService;
import com.dating.mobilegateway.vo.LoginVO;
import com.dating.mobilegateway.vo.TokenVO;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

/**
 * 鉴权 REST 接口（design §5.1）。全部在 /api/v1/auth/** 下，JwtAuthFilter 放行（自带鉴权语义）。
 * controller 只做参数校验 + 调 service（design §4 调用方向）。
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /** 下发短信验证码（接口级限流 auth-sms，design §5.4） */
    @PostMapping("/sms-code")
    @RateLimiter(name = "auth-sms")
    public Result<Void> sendSmsCode(@Valid @RequestBody SendSmsReq req) {
        authService.sendSmsCode(req.getPhone());
        return Result.ok();
    }

    @PostMapping("/login-phone")
    public Result<LoginVO> loginByPhone(
            @Valid @RequestBody LoginPhoneReq req,
            @RequestHeader(value = AppName.HEADER, required = false) String appName) {
        return Result.ok(authService.loginByPhone(req, AppName.resolve(appName)));
    }

    @PostMapping("/login-third-party")
    public Result<LoginVO> loginByThirdParty(
            @Valid @RequestBody LoginThirdPartyReq req,
            @RequestHeader(value = AppName.HEADER, required = false) String appName) {
        return Result.ok(authService.loginByThirdParty(req, AppName.resolve(appName)));
    }

    @PostMapping("/login-device")
    public Result<LoginVO> loginByDevice(
            @Valid @RequestBody LoginDeviceReq req,
            @RequestHeader(value = AppName.HEADER, required = false) String appName) {
        return Result.ok(authService.loginByDevice(req, AppName.resolve(appName)));
    }

    /** 刷新：可选 X-Device-Id 头，非空时校验与签发设备一致（design §5.1） */
    @PostMapping("/refresh")
    public Result<TokenVO> refresh(
            @Valid @RequestBody RefreshReq req,
            @RequestHeader(value = "X-Device-Id", required = false) String deviceId) {
        return Result.ok(authService.refresh(req.getRefreshToken(), deviceId));
    }

    /** 登出：拉黑当前 access + 撤销全部 refresh。token 从 Authorization 头取 */
    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        String token = authorization.startsWith(AuthConstants.BEARER_PREFIX)
                ? authorization.substring(AuthConstants.BEARER_PREFIX.length()).trim()
                : authorization.trim();
        authService.logout(token);
        return Result.ok();
    }
}
