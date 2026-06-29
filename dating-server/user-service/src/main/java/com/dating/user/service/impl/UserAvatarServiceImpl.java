package com.dating.user.service.impl;

import com.dating.common.storage.ObjectStorage;
import com.dating.user.entity.CustomAvatar;
import com.dating.user.exception.BizException;
import com.dating.user.exception.ErrorCodes;
import com.dating.user.manager.UserInfoManager;
import com.dating.user.service.UserAvatarService;
import com.dating.user.service.UserProfileService;
import com.dating.user.vo.PresignResultVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 头像直传（design §5.4）。对象存储经 dating-common 的 {@link ObjectStorage}（红线 6：不自建 SDK）。
 *
 * NOTE（接入 dating-common 时确认）：本类依赖以下 ObjectStorage 契约，
 * 以共享 Nexus 实际发布的接口为准（包名 / 方法签名若不同需同步调整）：
 *   - String  presignedPutUrl(String objectKey, Duration ttl)
 *   - boolean doesObjectExist(String objectKey)
 * 入库只存 object_key，不存 URL；下行由 App 自拼 CDN URL（design §5.4）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserAvatarServiceImpl implements UserAvatarService {

    private final ObjectStorage      objectStorage;
    private final UserInfoManager    userInfoManager;
    private final UserProfileService profileService;

    @Value("${app.avatar.allowed-ext:jpg,jpeg,png,webp}")
    private String allowedExtCsv;

    @Value("${app.avatar.presign-ttl-minutes:5}")
    private long presignTtlMinutes;

    @Override
    public PresignResultVO presign(long userId, String ext) {
        String normExt = normalizeExt(ext);
        if (!allowedExt().contains(normExt)) throw BizException.of(ErrorCodes.AVATAR_EXT_NOT_ALLOWED);

        String objectKey = "avatar/" + userId + "/" + UUID.randomUUID().toString().replace("-", "") + "." + normExt;
        String url = objectStorage.presignedPutUrl(objectKey, Duration.ofMinutes(presignTtlMinutes));
        log.info("Avatar presign userId={} key={}", userId, objectKey);
        return new PresignResultVO(url, objectKey);
    }

    @Override
    public void confirm(long userId, String objectKey) {
        if (objectKey == null || objectKey.isBlank()) throw BizException.of(ErrorCodes.AVATAR_KEY_INVALID);
        // 越权防护：只能确认自己目录下的 key
        if (!objectKey.startsWith("avatar/" + userId + "/")) throw BizException.of(ErrorCodes.AVATAR_KEY_INVALID);

        if (!objectStorage.doesObjectExist(objectKey)) throw BizException.of(ErrorCodes.AVATAR_OBJECT_NOT_FOUND);

        // MVP：min/mid/original 三档同一个 key，展示侧降级原图（design §5.4）
        CustomAvatar avatar = new CustomAvatar(objectKey, objectKey, objectKey);
        userInfoManager.updateCustomAvatar(userId, avatar);
        profileService.evictProfileCache(userId);
        log.info("Avatar confirmed userId={} key={}", userId, objectKey);
    }

    private Set<String> allowedExt() {
        return Arrays.stream(allowedExtCsv.split(","))
                .map(String::trim).map(String::toLowerCase)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    private String normalizeExt(String ext) {
        if (ext == null) return "";
        String e = ext.trim().toLowerCase();
        if (e.startsWith(".")) e = e.substring(1);
        return e;
    }
}
