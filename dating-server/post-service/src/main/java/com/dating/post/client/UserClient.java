package com.dating.post.client;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * user-service gRPC 客户端封装。
 *
 * 当前为桩实现（stub）：
 *   - getFriendUserIds → 返回空列表（写扩散 no-op）
 *   - isMale          → userId % 2 == 0（测试用，奇数 userId 视为女性）
 *   - getGenders      → 同上批量版
 *
 * 接入真实 user-service 后：
 *   1. 注入 @GrpcClient("user-service") UserServiceGrpc.UserServiceBlockingStub stub
 *   2. 删除此文件中的桩方法，替换为真实 gRPC 调用
 *   3. Caffeine 30s 缓存保留，防 FeedScoreJob 重建池时 RPC 风暴
 */
@Slf4j
@Component
public class UserClient {

    // Caffeine 30s 本地缓存，削减 FeedScoreJob 重建池时的 gRPC 调用量
    private final Cache<Long, Boolean> genderCache = Caffeine.newBuilder()
            .expireAfterWrite(30, TimeUnit.SECONDS)
            .maximumSize(10_000)
            .build();

    /**
     * 获取关注 userId 的所有 follower user_id 列表（写扩散用）。
     * user-service down 时返回空列表，写扩散 no-op。
     */
    public List<Long> getFriendUserIds(Long userId) {
        // TODO: 替换为真实 gRPC 调用
        // GetFriendUserIdsRequest req = GetFriendUserIdsRequest.newBuilder().setUserId(userId).build();
        // return stub.getFriendUserIds(req).getUserIdsList();
        log.debug("UserClient.getFriendUserIds stub: userId={}", userId);
        return Collections.emptyList();
    }

    /**
     * 判断用户性别：true=男 false=女。
     * 命中 Caffeine 缓存约 ~微秒；user-service 不可用时 fallback false（归女性池）。
     */
    public boolean isMale(Long userId) {
        return genderCache.get(userId, this::fetchIsMale);
    }

    /**
     * 批量获取性别，供 FeedScoreJob 重建池使用（必须批量，禁 N+1）。
     */
    public Map<Long, Boolean> getGenders(List<Long> userIds) {
        return userIds.stream().collect(Collectors.toMap(id -> id, this::isMale));
    }

    private boolean fetchIsMale(Long userId) {
        // TODO: 替换为真实 gRPC 调用
        // GetGenderByUserIdRequest req = GetGenderByUserIdRequest.newBuilder().setUserId(userId).build();
        // return stub.getGenderByUserId(req).getIsMale();
        return userId % 2 == 0; // 桩：偶数 userId 视为男性
    }
}
