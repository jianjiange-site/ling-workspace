package com.dating.match.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * im-service gRPC 客户端封装。
 *
 * 当前为桩实现（im-service proto 尚未提供）：
 *   - ensureConversation / sendSystemMessage / triggerDhOpening → no-op 成功
 *   - listOnlineUserIds / listRecentOfflineUsers → 空列表（DH 计划 generator no-op）
 * TODO: im-proto 发布后注入 @GrpcClient("im-service") stub 替换桩方法体。
 *
 * 红线 6：IM / 在线状态能力统一经 im-service gRPC，禁止直读其 Redis / PG。
 */
@Slf4j
@Component
public class ImServiceClient {

    /** 幂等建会话（match 副作用 1） */
    public void ensureConversation(long userIdA, long userIdB) {
        // TODO: im.EnsureConversation(user_id_a, user_id_b)
        log.debug("ImServiceClient.ensureConversation stub: {} <-> {}", userIdA, userIdB);
    }

    /** 配对成功系统消息（match 副作用 2，双方各一条） */
    public void sendSystemMessage(long toUserId, String payload) {
        // TODO: im.SendSystemMessage(to_user_id, payload)
        log.debug("ImServiceClient.sendSystemMessage stub: to={} payload={}", toUserId, payload);
    }

    /** DH 端开场白（match 副作用 3，im-service 内部调 ai-chat） */
    public void triggerDhOpening(long dhUserId, long targetUserId) {
        // TODO: im.TriggerDhOpening(dh_user_id, target_user_id)
        log.debug("ImServiceClient.triggerDhOpening stub: dh={} target={}", dhUserId, targetUserId);
    }

    /**
     * 窗口内新上线的真人 userIds（im-service 读 im:presence:online ZSet；天然不含 DH）。
     * @param sinceMs 闭区间下界 epoch ms
     * @param untilMs 开区间上界 epoch ms
     */
    public List<Long> listOnlineUserIds(long sinceMs, long untilMs, int limit) {
        // TODO: im.ListOnlineUserIds(since_ms, until_ms, limit)
        log.debug("ImServiceClient.listOnlineUserIds stub: [{}, {}) limit={}", sinceMs, untilMs, limit);
        return Collections.emptyList();
    }

    /**
     * 窗口内已收口下线会话的真人 userIds（im-service 读 PG user_online_session）。
     */
    public List<Long> listRecentOfflineUsers(long sinceMs, long untilMs, int limit) {
        // TODO: im.ListRecentOfflineUsers(since_ms, until_ms, limit)
        log.debug("ImServiceClient.listRecentOfflineUsers stub: [{}, {}) limit={}", sinceMs, untilMs, limit);
        return Collections.emptyList();
    }
}
