package com.dating.user.service.impl;

import com.dating.user.constant.RegulationStatus;
import com.dating.user.constant.UserCacheKey;
import com.dating.user.entity.UserInfo;
import com.dating.user.manager.UserInfoManager;
import com.dating.user.service.UserBanService;
import com.dating.user.vo.BanResultVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 封禁判定（design §5.7）：
 *   1. 用户级 user_info.regulation_status IN (2,5)
 *   2. 运营级 Redis Set user:ban:thirdparty-set 成员
 * 结果短缓存 5m，避免登录高频回源。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserBanServiceImpl implements UserBanService {

    private final UserInfoManager     userInfoManager;
    private final StringRedisTemplate redis;
    private final UserCacheKey        cacheKey;
    private final ObjectMapper        objectMapper;

    @Value("${app.cache.ban-ttl-minutes:5}")
    private long banTtlMinutes;

    @Override
    public BanResultVO checkBan(long userId) {
        String key = cacheKey.banStatus(userId);

        // 1. 短缓存
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            try {
                return objectMapper.readValue(cached, BanResultVO.class);
            } catch (Exception e) {
                log.warn("ban cache parse failed userId={}", userId, e);
            }
        }

        BanResultVO result = compute(userId);

        try {
            redis.opsForValue().set(key, objectMapper.writeValueAsString(result), Duration.ofMinutes(banTtlMinutes));
        } catch (Exception e) {
            log.warn("ban cache write failed userId={}", userId, e);
        }
        return result;
    }

    private BanResultVO compute(long userId) {
        UserInfo info = userInfoManager.getById(userId);
        if (info != null) {
            Integer status = info.getRegulationStatus();
            if (status != null && status == RegulationStatus.BANNED) {
                return new BanResultVO(true, "USER_BANNED", 0L, "您的账号已被封禁");
            }
            if (status != null && status == RegulationStatus.SUSPENDED) {
                return new BanResultVO(true, "USER_SUSPENDED", 0L, "您的账号已被冻结");
            }
        }

        // 运营级封禁集合
        Boolean member = redis.opsForSet().isMember(cacheKey.banThirdPartySet(), String.valueOf(userId));
        if (Boolean.TRUE.equals(member)) {
            return new BanResultVO(true, "OPERATIONAL_BANNED", 0L, "您的账号已被限制");
        }

        return BanResultVO.notBanned();
    }
}
