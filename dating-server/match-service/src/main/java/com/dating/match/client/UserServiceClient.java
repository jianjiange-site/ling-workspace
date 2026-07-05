package com.dating.match.client;

import com.dating.ling.proto.user.BatchGetProfileRequest;
import com.dating.ling.proto.user.BatchGetProfileResponse;
import com.dating.ling.proto.user.Profile;
import com.dating.match.constant.UserType;
import com.dating.match.dto.RecoUser;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.dating.ling.proto.user.UserProfileServiceGrpc;

/**
 * user-service gRPC 客户端封装。
 *
 * BatchGetProfile 为真实调用（user-proto 0.1.1 已有），**不缓存**（PRD §7.7）。
 *
 * 以下为桩实现（PRD §7.7 标注"待新增 RPC"，user-service 侧上线后替换）：
 *   - listDhCandidates → 返回空列表（DH 池召回 no-op）
 *   - nearbyUsers      → 返回空列表（BH 池召回 no-op）
 *   - getRecoProfile   → 复用 BatchGetProfile 拿 age/gender；beauty_score / race /
 *                        user_type 字段 user-proto 尚未下发，先取中性默认值
 *
 * 接入真实 RPC 后：删除桩方法体，替换为 stub 调用；方法签名与 PRD §7.7 proto 对齐，
 * 调用方（ColdStartService / CandidateRecaller / DH 计划 generator）无需改动。
 */
@Slf4j
@Component
public class UserServiceClient {

    @GrpcClient("user-service")
    private UserProfileServiceGrpc.UserProfileServiceBlockingStub profileStub;

    /** 批量拿 profile（≤200/次），拼装 Card / Like / Visit VO 用；不缓存 */
    public Map<Long, Profile> batchGetProfile(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            BatchGetProfileResponse resp = profileStub.batchGetProfile(
                    BatchGetProfileRequest.newBuilder().addAllUserIds(userIds).build());
            if (resp.getBase().getCode() != 0) {
                log.warn("batchGetProfile biz error: code={} msg={}",
                        resp.getBase().getCode(), resp.getBase().getMessage());
                return Collections.emptyMap();
            }
            return resp.getProfilesList().stream()
                    .collect(Collectors.toMap(Profile::getUserId, Function.identity(), (a, b) -> a));
        } catch (Exception e) {
            log.error("batchGetProfile rpc failed, userIds={}", userIds, e);
            return Collections.emptyMap();
        }
    }

    /**
     * DH 候选召回（PRD §7.7 ListDhCandidatesReq）。
     * TODO: user-service 新增 listDhCandidates RPC 后替换为真实调用。
     */
    public List<RecoUser> listDhCandidates(int targetGender, int ageMin, int ageMax,
                                           int beautyMin, int beautyMax, List<String> races,
                                           Collection<Long> excludeUserIds, int limit) {
        log.debug("UserServiceClient.listDhCandidates stub: gender={} age=[{},{}] beauty=[{},{}] races={} limit={}",
                targetGender, ageMin, ageMax, beautyMin, beautyMax, races, limit);
        return Collections.emptyList();
    }

    /**
     * BH 地理候选召回（PRD §7.7 nearbyUsers，基于 Redis GEO）。
     * TODO: user-service 新增 nearbyUsers RPC 后替换为真实调用。
     */
    public List<RecoUser> nearbyUsers(long userId, int radiusKm, int ageMin, int ageMax,
                                      int beautyMin, int beautyMax, List<String> races,
                                      int lastActiveWithinDays, int limit,
                                      Collection<Long> excludeUserIds) {
        log.debug("UserServiceClient.nearbyUsers stub: userId={} radius={}km limit={}", userId, radiusKm, limit);
        return Collections.emptyList();
    }

    /**
     * 单用户召回画像（D0 prior / 打分入参）。
     * age / gender 来自真实 BatchGetProfile；beauty_score / race / user_type
     * user-proto 尚未下发，先取中性默认值。
     * TODO: user-proto 补充 beauty_score / race / user_type 字段后完善。
     */
    public RecoUser getRecoProfile(long userId) {
        Profile p = batchGetProfile(List.of(userId)).get(userId);
        if (p == null) {
            return null;
        }
        return RecoUser.builder()
                .userId(userId)
                .userType(UserType.BH.getCode())
                .gender(p.getGender())
                .age(p.getAge())
                .beautyScore(50)
                .race("UNKNOWN")
                .build();
    }

    /**
     * 批量召回画像（偏好建模用）。同 getRecoProfile 的字段限制。
     * TODO: user-proto 补充 beauty_score / race / user_type 字段后完善。
     */
    public Map<Long, RecoUser> batchGetRecoProfiles(Collection<Long> userIds) {
        return batchGetProfile(userIds).values().stream()
                .map(p -> RecoUser.builder()
                        .userId(p.getUserId())
                        .userType(UserType.BH.getCode())
                        .gender(p.getGender())
                        .age(p.getAge())
                        .beautyScore(50)
                        .race("UNKNOWN")
                        .build())
                .collect(Collectors.toMap(RecoUser::getUserId, Function.identity()));
    }

    /**
     * 用户类型（BH/DH）。swipe 时判断 target 走互划还是延迟匹配用。
     * TODO: user-proto Profile 补充 user_type 后替换；当前一律按 BH 处理。
     */
    public UserType getUserType(long userId) {
        return UserType.BH;
    }

    /** target 是否存在且未注销（swipe 前置校验） */
    public boolean exists(long userId) {
        return batchGetProfile(List.of(userId)).containsKey(userId);
    }
}
