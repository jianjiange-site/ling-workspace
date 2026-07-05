package com.dating.mobilegateway.service.impl;

import com.dating.ling.proto.user.BanResult;
import com.dating.ling.proto.user.DevicePlatform;
import com.dating.ling.proto.user.ThirdPartyPlatform;
import com.dating.mobilegateway.client.ImSigClient;
import com.dating.mobilegateway.client.UserIdentityClient;
import com.dating.mobilegateway.constant.AuthConstants;
import com.dating.mobilegateway.converter.ProtoReqBuilder;
import com.dating.mobilegateway.dto.LoginDeviceReq;
import com.dating.mobilegateway.dto.LoginPhoneReq;
import com.dating.mobilegateway.dto.LoginThirdPartyReq;
import com.dating.mobilegateway.entity.AuthRefreshToken;
import com.dating.mobilegateway.exception.BizException;
import com.dating.mobilegateway.exception.ErrorCodes;
import com.dating.mobilegateway.manager.AuthDeviceManager;
import com.dating.mobilegateway.manager.AuthRefreshTokenManager;
import com.dating.mobilegateway.security.AccessToken;
import com.dating.mobilegateway.security.JwtBlacklist;
import com.dating.mobilegateway.security.JwtIssuer;
import com.dating.mobilegateway.service.AuthService;
import com.dating.mobilegateway.service.SmsService;
import com.dating.mobilegateway.service.ThirdPartyVerifier;
import com.dating.mobilegateway.vo.LoginVO;
import com.dating.mobilegateway.vo.TokenVO;
import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 鉴权编排实现（design §5.1）。
 * 登录流：校验凭证 → user-service 解析 userId → 查封禁 → 落设备指纹 → 签发 access+refresh → 取 IM 票据。
 * 三种登录只在「凭证校验 + 解析 RPC」段不同，签发/落库段复用 {@link #issueLogin}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SmsService              smsService;
    private final ThirdPartyVerifier      thirdPartyVerifier;
    private final UserIdentityClient      identityClient;
    private final ImSigClient             imSigClient;
    private final AuthDeviceManager       deviceManager;
    private final AuthRefreshTokenManager refreshManager;
    private final JwtIssuer               jwtIssuer;
    private final JwtBlacklist            blacklist;

    @Override
    public void sendSmsCode(String phone) {
        smsService.sendCode(phone);
    }

    @Override
    @Transactional
    public LoginVO loginByPhone(LoginPhoneReq req, String appName) {
        smsService.verifyCode(req.getPhone(), req.getSmsCode());
        var resolved = identityClient.resolveByPhone(req.getPhone(), appName);
        DevicePlatform platform = ProtoReqBuilder.devicePlatform(req.getPlatform());
        return issueLogin(resolved.userId(), resolved.pending(), req.getDeviceId(), platform, appName);
    }

    @Override
    @Transactional
    public LoginVO loginByThirdParty(LoginThirdPartyReq req, String appName) {
        ThirdPartyPlatform platform = ProtoReqBuilder.thirdPartyPlatform(req.getPlatform());
        if (platform == ThirdPartyPlatform.PLATFORM_UNSPECIFIED) {
            throw BizException.of(ErrorCodes.THIRD_PARTY_TOKEN_INVALID);
        }
        var identity = thirdPartyVerifier.verify(platform, req.getThirdPartyToken());
        var resolved = identityClient.resolveByThirdParty(
                platform, identity.thirdPartyUserId(), appName, identity.email());
        DevicePlatform devicePlatform = ProtoReqBuilder.devicePlatform(req.getDevicePlatform());
        return issueLogin(resolved.userId(), resolved.pending(), req.getDeviceId(), devicePlatform, appName);
    }

    @Override
    @Transactional
    public LoginVO loginByDevice(LoginDeviceReq req, String appName) {
        DevicePlatform platform = ProtoReqBuilder.devicePlatform(req.getPlatform());
        var resolved = identityClient.resolveByDevice(req.getDeviceId(), platform, appName);
        return issueLogin(resolved.userId(), resolved.pending(), req.getDeviceId(), platform, appName);
    }

    /** 解析后共用：查封禁 → 落设备指纹 → 签发 token → 取 IM 票据（可降级） */
    private LoginVO issueLogin(long userId, boolean pending, String deviceId,
                              DevicePlatform platform, String appName) {
        ensureNotBanned(userId);
        deviceManager.upsert(userId, deviceId, platform.getNumber(), appName);

        AccessToken access = jwtIssuer.issueAccess(userId, deviceId);
        String refresh = newRefresh(userId, deviceId);

        return LoginVO.builder()
                .accessToken(access.token())
                .refreshToken(refresh)
                .userSig(fetchUserSig(userId))
                .expiresIn(access.expiresInSeconds())
                .userId(userId)
                .pending(pending)
                .build();
    }

    @Override
    @Transactional
    public TokenVO refresh(String refreshToken, String deviceId) {
        String hash = jwtIssuer.hashRefresh(refreshToken);
        AuthRefreshToken rec = refreshManager.findByHash(hash);
        if (rec == null) {
            throw BizException.of(ErrorCodes.TOKEN_INVALID);
        }
        switch (rec.getStatus()) {
            case AuthConstants.REFRESH_USED -> {
                // 已用过的 refresh 再次出现 = 疑似重放，吊销该用户全部 active 兜底
                refreshManager.revokeAllActive(rec.getUserId());
                throw BizException.of(ErrorCodes.REFRESH_TOKEN_REUSED);
            }
            case AuthConstants.REFRESH_REVOKED -> throw BizException.of(ErrorCodes.TOKEN_REVOKED);
            default -> { /* active，继续 */ }
        }
        if (rec.getExpiredAt().isBefore(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw BizException.of(ErrorCodes.TOKEN_EXPIRED);
        }
        if (deviceId != null && !deviceId.isBlank() && !deviceId.equals(rec.getDeviceId())) {
            throw BizException.of(ErrorCodes.REFRESH_TOKEN_DEVICE_MISMATCH);
        }
        // CAS 轮换：旧 token 置 used，失败说明被并发抢先，按重放处理
        if (!refreshManager.markUsed(rec.getId())) {
            throw BizException.of(ErrorCodes.REFRESH_TOKEN_REUSED);
        }

        AccessToken access = jwtIssuer.issueAccess(rec.getUserId(), rec.getDeviceId());
        String newRefresh = newRefresh(rec.getUserId(), rec.getDeviceId());
        return TokenVO.builder()
                .accessToken(access.token())
                .refreshToken(newRefresh)
                .expiresIn(access.expiresInSeconds())
                .build();
    }

    @Override
    public void logout(String accessToken) {
        Claims claims = jwtIssuer.peekClaims(accessToken);
        long userId = claims.get(AuthConstants.CLAIM_UID, Number.class).longValue();
        long remaining = (claims.getExpiration().getTime() - System.currentTimeMillis()) / 1000;
        blacklist.blacklist(claims.getId(), remaining);
        refreshManager.revokeAllActive(userId);
    }

    // ── helpers ──

    private void ensureNotBanned(long userId) {
        BanResult ban = identityClient.checkBan(userId);
        if (ban.getBanned()) {
            String msg = ban.getMessage().isBlank() ? "账号已被封禁" : ban.getMessage();
            throw new BizException(ErrorCodes.UNAUTHENTICATED, msg);
        }
    }

    /** 生成 opaque refresh 并落库（hash 存储），返回明文给客户端 */
    private String newRefresh(long userId, String deviceId) {
        String refresh = jwtIssuer.generateOpaqueRefresh();
        OffsetDateTime exp = OffsetDateTime.now(ZoneOffset.UTC).plusDays(jwtIssuer.refreshTtlDays());
        refreshManager.insert(userId, deviceId, jwtIssuer.hashRefresh(refresh), exp);
        return refresh;
    }

    /** IM 票据可降级：im-service 未接入 / 调用失败不阻断登录（design §5.3） */
    private String fetchUserSig(long userId) {
        try {
            return imSigClient.getUserSig(userId).orElse(null);
        } catch (Exception e) {
            log.warn("fetch IM userSig failed, degraded to null, userId={}", userId, e);
            return null;
        }
    }
}
