package com.dating.user.service.impl;

import com.dating.user.constant.UserCacheKey;
import com.dating.user.dto.ResolveResult;
import com.dating.user.entity.UserDeviceRegistration;
import com.dating.user.entity.UserInfo;
import com.dating.user.entity.UserLoginPhone;
import com.dating.user.entity.UserThirdPartyRegistration;
import com.dating.user.exception.BizException;
import com.dating.user.exception.ErrorCodes;
import com.dating.user.manager.*;
import com.dating.user.service.UserIdentityService;
import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;

/**
 * 身份解析主算法（design §5.3）：Redisson 注册锁 + 单表 find / placeholder 创建。
 * 命中更新 last_open_at；未命中创建 placeholder 并落绑定。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserIdentityServiceImpl implements UserIdentityService {

    private final RedissonClient            redisson;
    private final UserCacheKey              cacheKey;
    private final UserInfoManager           userInfoManager;
    private final UserLoginPhoneManager     loginPhoneManager;
    private final UserThirdPartyManager     thirdPartyManager;
    private final UserDeviceManager         deviceManager;

    private static final PhoneNumberUtil PHONE_UTIL = PhoneNumberUtil.getInstance();

    @Value("${app.lock.register-ttl-seconds:30}")
    private long lockTtlSeconds;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResolveResult resolveOrCreateByPhone(String phoneE164, String appName) {
        requireAppName(appName);
        String normalized = normalizePhone(phoneE164);

        return withLock(cacheKey.registerPhoneLock(normalized, appName), () -> {
            UserLoginPhone bind = loginPhoneManager.findByPhoneAndApp(normalized, appName);
            if (bind != null) {
                return touchAndReturn(bind.getUserId());
            }
            UserInfo placeholder = userInfoManager.insertPlaceholder(appName);
            loginPhoneManager.insert(placeholder.getId(), normalized, appName, nowUtc());
            log.info("ResolveByPhone created placeholder userId={} app={}", placeholder.getId(), appName);
            return new ResolveResult(placeholder.getId(), true);
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResolveResult resolveOrCreateByThirdParty(int platform, String thirdPartyUserId, String appName, String googleEmail) {
        requireAppName(appName);
        if (thirdPartyUserId == null || thirdPartyUserId.isBlank()) throw BizException.of(ErrorCodes.THIRD_PARTY_ID_EMPTY);
        if (platform <= 0) throw BizException.of(ErrorCodes.PLATFORM_INVALID);

        return withLock(cacheKey.registerThirdPartyLock(platform, thirdPartyUserId), () -> {
            UserThirdPartyRegistration bind = thirdPartyManager.findActive(platform, thirdPartyUserId);
            if (bind != null) {
                return touchAndReturn(bind.getUserId());
            }
            UserInfo placeholder = userInfoManager.insertPlaceholder(appName);
            thirdPartyManager.insert(placeholder.getId(), platform, thirdPartyUserId, appName, googleEmail);
            log.info("ResolveByThirdParty created placeholder userId={} platform={} app={}", placeholder.getId(), platform, appName);
            return new ResolveResult(placeholder.getId(), true);
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ResolveResult resolveOrCreateByDevice(String deviceId, int platform, String appName) {
        requireAppName(appName);
        if (deviceId == null || deviceId.isBlank()) throw BizException.of(ErrorCodes.DEVICE_ID_EMPTY);
        if (platform <= 0) throw BizException.of(ErrorCodes.PLATFORM_INVALID);

        return withLock(cacheKey.registerDeviceLock(platform, deviceId, appName), () -> {
            UserDeviceRegistration bind = deviceManager.findActive(deviceId, platform, appName);
            if (bind != null) {
                return touchAndReturn(bind.getUserId());
            }
            UserInfo placeholder = userInfoManager.insertPlaceholder(appName);
            deviceManager.insert(placeholder.getId(), deviceId, platform, appName);
            log.info("ResolveByDevice created placeholder userId={} platform={} app={}", placeholder.getId(), platform, appName);
            return new ResolveResult(placeholder.getId(), true);
        });
    }

    // ── 内部工具 ──

    /** 命中已有绑定：更新 last_open_at，pending 由 user_info.pending 决定（design §5.3） */
    private ResolveResult touchAndReturn(long userId) {
        userInfoManager.touchLastOpenAt(userId);
        UserInfo info = userInfoManager.getById(userId);
        boolean pending = info != null && Boolean.TRUE.equals(info.getPending());
        return new ResolveResult(userId, pending);
    }

    private void requireAppName(String appName) {
        if (appName == null || appName.isBlank()) throw BizException.of(ErrorCodes.APP_NAME_EMPTY);
    }

    private String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) throw BizException.of(ErrorCodes.PHONE_INVALID);
        try {
            // 入参约定为 E.164（带 +），region 传 null 即按号码自身解析
            Phonenumber.PhoneNumber parsed = PHONE_UTIL.parse(raw.trim(), null);
            if (!PHONE_UTIL.isValidNumber(parsed)) throw BizException.of(ErrorCodes.PHONE_INVALID);
            return PHONE_UTIL.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException e) {
            throw BizException.of(ErrorCodes.PHONE_INVALID);
        }
    }

    /**
     * Redisson 注册锁包裹解析+创建。等待 5s 抢锁，租约 lockTtlSeconds（design §5.3，TTL 30s）。
     * 运行在调用方法的事务内（三个 resolve 入口均 @Transactional）；
     * 锁释放虽早于事务 commit，但 (phone,app)/(platform,tpid)/(device,platform,app) 唯一索引兜底防重。
     */
    private ResolveResult withLock(String lockKey, java.util.function.Supplier<ResolveResult> action) {
        RLock lock = redisson.getLock(lockKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(5, lockTtlSeconds, TimeUnit.SECONDS);
            if (!locked) throw BizException.of(ErrorCodes.TOO_MANY_REQUESTS);
            return action.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw BizException.of(ErrorCodes.INTERNAL_ERROR);
        } finally {
            if (locked && lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private static OffsetDateTime nowUtc() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }
}
