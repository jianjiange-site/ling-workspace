package com.dating.user.service.impl;

import com.dating.user.constant.Gender;
import com.dating.user.constant.UserCacheKey;
import com.dating.user.converter.UserInfoConverter;
import com.dating.user.dto.OnboardingCmd;
import com.dating.user.dto.UpdateProfileCmd;
import com.dating.user.entity.UserInfo;
import com.dating.user.entity.UserInterest;
import com.dating.user.exception.BizException;
import com.dating.user.exception.ErrorCodes;
import com.dating.user.manager.UserInfoManager;
import com.dating.user.manager.UserInterestManager;
import com.dating.user.service.UserProfileService;
import com.dating.user.vo.InterestVO;
import com.dating.user.vo.ProfileVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 资料读写 + 缓存（design §5.5）。
 * 缓存策略：cache-aside「先写库，再删缓存」。
 * MVP 简化：整份 ProfileVO 以 JSON 存单 key user:profile:{id}（24h），
 * 设计中 profile/big/interest 三键分拆留待热点压测后再做（见 design §5.5）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {

    private static final int MAX_BATCH = 200;
    private static final int MAX_NICKNAME = 64;
    private static final int MAX_BIO = 500;
    private static final int MAX_LOCATION = 128;
    private static final int MAX_EDUCATION = 128;

    private final UserInfoManager     userInfoManager;
    private final UserInterestManager userInterestManager;
    private final UserInfoConverter   converter;
    private final StringRedisTemplate redis;
    private final UserCacheKey        cacheKey;
    private final ObjectMapper        objectMapper;

    @Value("${app.cache.profile-ttl-hours:24}")
    private long profileTtlHours;

    @Override
    public ProfileVO getProfile(long userId) {
        ProfileVO cached = readCache(userId);
        if (cached != null) return cached;

        UserInfo info = userInfoManager.getById(userId);
        if (info == null) throw BizException.of(ErrorCodes.USER_NOT_FOUND);

        ProfileVO vo = assemble(info, userInterestManager.listByUserId(userId));
        writeCache(vo);
        return vo;
    }

    @Override
    public List<ProfileVO> batchGetProfile(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return List.of();
        if (userIds.size() > MAX_BATCH) throw BizException.of(ErrorCodes.BATCH_SIZE_EXCEEDED);

        // 去重保序
        List<Long> distinct = userIds.stream().distinct().collect(Collectors.toList());

        Map<Long, ProfileVO> resolved = new HashMap<>();
        List<Long> misses = new ArrayList<>();
        for (Long id : distinct) {
            ProfileVO c = readCache(id);
            if (c != null) resolved.put(id, c);
            else misses.add(id);
        }

        if (!misses.isEmpty()) {
            // 单次 IN 批量回填，禁 N+1（红线 1）
            List<UserInfo> infos = userInfoManager.listByIds(misses);
            Map<Long, List<UserInterest>> interestsByUser = userInterestManager.listByUserIds(misses)
                    .stream().collect(Collectors.groupingBy(UserInterest::getUserId));
            for (UserInfo info : infos) {
                ProfileVO vo = assemble(info, interestsByUser.getOrDefault(info.getId(), List.of()));
                writeCache(vo);
                resolved.put(info.getId(), vo);
            }
        }

        // 按入参顺序输出已找到的
        List<ProfileVO> out = new ArrayList<>(resolved.size());
        for (Long id : distinct) {
            ProfileVO vo = resolved.get(id);
            if (vo != null) out.add(vo);
        }
        return out;
    }

    @Override
    public void updateProfile(long userId, UpdateProfileCmd cmd) {
        validateUpdate(cmd);
        UserInfo patch = converter.toUpdateEntity(cmd);
        patch.setId(userId);
        userInfoManager.updateDynamic(patch);
        evictProfileCache(userId);
    }

    @Override
    public void upsertOnboarding(long userId, OnboardingCmd cmd) {
        UserInfo entity = converter.toOnboardingEntity(cmd);
        entity.setId(userId);
        entity.setPending(false);
        if (cmd.getGender() != null) {
            if (!Gender.isValid(cmd.getGender())) throw BizException.of(ErrorCodes.INVALID_ARGUMENT);
            entity.setGender(cmd.getGender());
        }
        if (cmd.getBirthday() != null && !cmd.getBirthday().isBlank()) {
            entity.setBirthday(parseBirthday(cmd.getBirthday()));
        }
        if (cmd.getAvatar() != null) {
            entity.setCustomAvatar(cmd.getAvatar());
        }
        validateOnboarding(entity);
        userInfoManager.updateDynamic(entity);
        evictProfileCache(userId);
    }

    @Override
    public void evictProfileCache(long userId) {
        try {
            redis.delete(cacheKey.profile(userId));
        } catch (Exception e) {
            log.warn("evict profile cache failed userId={}", userId, e);
        }
    }

    // ── 内部 ──

    private ProfileVO assemble(UserInfo info, List<UserInterest> interests) {
        ProfileVO vo = converter.toVo(info);
        vo.setInterests(interests == null ? List.of() : interests.stream()
                .map(it -> new InterestVO(
                        it.getType() == null ? 0 : it.getType(),
                        it.getPicKey(),
                        it.getText(),
                        it.getSortOrder() == null ? 0 : it.getSortOrder()))
                .collect(Collectors.toList()));
        return vo;
    }

    private ProfileVO readCache(long userId) {
        try {
            String json = redis.opsForValue().get(cacheKey.profile(userId));
            return json == null ? null : objectMapper.readValue(json, ProfileVO.class);
        } catch (Exception e) {
            log.warn("read profile cache failed userId={}", userId, e);
            return null;
        }
    }

    private void writeCache(ProfileVO vo) {
        try {
            redis.opsForValue().set(cacheKey.profile(vo.getUserId()),
                    objectMapper.writeValueAsString(vo), Duration.ofHours(profileTtlHours));
        } catch (Exception e) {
            log.warn("write profile cache failed userId={}", vo.getUserId(), e);
        }
    }

    private void validateUpdate(UpdateProfileCmd cmd) {
        if (cmd.getNickname() != null && cmd.getNickname().trim().length() > MAX_NICKNAME)
            throw BizException.of(ErrorCodes.NICKNAME_TOO_LONG);
        if (cmd.getBio() != null && cmd.getBio().length() > MAX_BIO)
            throw BizException.of(ErrorCodes.BIO_TOO_LONG);
        if (cmd.getLocation() != null && cmd.getLocation().length() > MAX_LOCATION)
            throw BizException.of(ErrorCodes.LOCATION_TOO_LONG);
        if (cmd.getEducation() != null && cmd.getEducation().length() > MAX_EDUCATION)
            throw BizException.of(ErrorCodes.EDUCATION_TOO_LONG);
        if (cmd.getNickname() != null) cmd.setNickname(cmd.getNickname().trim());
    }

    private void validateOnboarding(UserInfo e) {
        if (e.getNickname() != null && e.getNickname().trim().length() > MAX_NICKNAME)
            throw BizException.of(ErrorCodes.NICKNAME_TOO_LONG);
        if (e.getBio() != null && e.getBio().length() > MAX_BIO)
            throw BizException.of(ErrorCodes.BIO_TOO_LONG);
        if (e.getPreferredLocation() != null && e.getPreferredLocation().length() > MAX_LOCATION)
            throw BizException.of(ErrorCodes.LOCATION_TOO_LONG);
        if (e.getEducation() != null && e.getEducation().length() > MAX_EDUCATION)
            throw BizException.of(ErrorCodes.EDUCATION_TOO_LONG);
        if (e.getNickname() != null) e.setNickname(e.getNickname().trim());
    }

    private LocalDate parseBirthday(String raw) {
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw BizException.of(ErrorCodes.INVALID_ARGUMENT);
        }
    }
}
