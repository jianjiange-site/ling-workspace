package com.dating.user.constant;

import lombok.RequiredArgsConstructor;

/**
 * 统一 Redis key 生成器（design §5.5）。所有 key 以 {prefix}: 开头，
 * prefix 由 application-dev.yml app.cache.key-prefix 注入（学员前缀 ling），不硬编码。
 * 命名遵循 CLAUDE.md：{service}:{domain}:{id}。
 */
@RequiredArgsConstructor
public class UserCacheKey {

    private final String prefix;

    // ── 资料 / 兴趣 / 封禁 ──
    public String profile(long userId) {
        return prefix + ":user:profile:" + userId;
    }

    /** custom_avatar 等大字段独立 key，避免热 key（design §5.5） */
    public String profileBig(long userId) {
        return prefix + ":user:profile:big:" + userId;
    }

    public String interest(long userId) {
        return prefix + ":user:interest:" + userId;
    }

    public String banStatus(long userId) {
        return prefix + ":user:ban:status:" + userId;
    }

    /** 运营级封禁 Set（CheckBan 读取，写入方见 design §9） */
    public String banThirdPartySet() {
        return prefix + ":user:ban:thirdparty-set";
    }

    // ── 注册解析锁（design §5.3） ──
    public String registerPhoneLock(String phoneE164, String appName) {
        return prefix + ":lock:user:register:phone:" + phoneE164 + ":" + appName;
    }

    public String registerThirdPartyLock(int platform, String thirdPartyId) {
        return prefix + ":lock:user:register:tp:" + platform + ":" + thirdPartyId;
    }

    public String registerDeviceLock(int platform, String deviceId, String appName) {
        return prefix + ":lock:user:register:dev:" + platform + ":" + deviceId + ":" + appName;
    }
}
