package com.dating.match.service;

import com.dating.match.client.ImServiceClient;
import com.dating.match.config.SnowflakeIdGenerator;
import com.dating.match.entity.MatchOutbox;
import com.dating.match.entity.MatchRecord;
import com.dating.match.manager.LikeRecordManager;
import com.dating.match.manager.MatchManager;
import com.dating.match.manager.MatchOutboxManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * match 创建 + 副作用（PRD §5.3）。
 *
 * 本地 PG 事务（原子）：INSERT match（ON CONFLICT 幂等）+ DELETE 双向 like_record。
 * 远程副作用（不入事务）：im-service 建会话 / 系统消息 / DH 开场白；
 * 失败写 match_outbox，MatchOutboxRetry 兜底，不让用户 UX 看到失败。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchService {

    public static final String ACTION_ENSURE_CONVERSATION = "ENSURE_CONVERSATION";
    public static final String ACTION_SYSTEM_MSG          = "SYSTEM_MSG";
    public static final String ACTION_DH_OPENING          = "DH_OPENING";

    private final MatchManager         matchManager;
    private final LikeRecordManager    likeRecordManager;
    private final MatchOutboxManager   outboxManager;
    private final ImServiceClient      imClient;
    private final SnowflakeIdGenerator idGen;
    private final TransactionTemplate  txTemplate;

    /**
     * 创建 match。幂等：该对已存在时打 ERROR（上游召回过滤失效信号）并返回 existing，
     * 不抛给调用方（PRD §5.3）。
     *
     * @param dhUserId 对端为 DH 时传 DH 的 user_id（触发 ai-chat 开场白）；否则 0
     */
    public MatchRecord createMatch(long userId, long partnerUserId, String source, long dhUserId) {
        long low  = Math.min(userId, partnerUserId);
        long high = Math.max(userId, partnerUserId);

        boolean[] inserted = {false};
        MatchRecord match = txTemplate.execute(status -> {
            inserted[0] = matchManager.insertIgnoreConflict(idGen.nextId(), low, high, source);
            if (!inserted[0]) {
                MatchRecord existing = matchManager.selectByPair(low, high);
                log.error("Duplicate match attempt: pair=({}, {}) existing_id={} existing_source={} new_source={} ──"
                                + " 上游召回过滤可能存在 bug，排查 user_swipe_history 与召回 exclude_user_ids 链路",
                        low, high, existing == null ? null : existing.getId(),
                        existing == null ? null : existing.getSource(), source);
                return existing;
            }
            // 双方关系升级为 match，原有"暗恋"like_record 失去意义（同事务，失败回滚 match）
            likeRecordManager.deleteBidirectional(low, high);
            return matchManager.selectByPair(low, high);
        });

        if (match != null && inserted[0]) {
            runSideEffects(match, dhUserId);
        }
        return match;
    }

    /** 远程副作用：单项失败落 outbox 异步重试，不影响其他项、不抛给调用方 */
    private void runSideEffects(MatchRecord match, long dhUserId) {
        long low = match.getUserIdLow(), high = match.getUserIdHigh();

        try {
            imClient.ensureConversation(low, high);
        } catch (Exception e) {
            log.warn("ensureConversation failed, matchId={}, fallback to outbox", match.getId(), e);
            saveOutbox(match.getId(), ACTION_ENSURE_CONVERSATION,
                    "{\"userIdLow\":" + low + ",\"userIdHigh\":" + high + "}");
        }

        for (long uid : new long[]{low, high}) {
            try {
                imClient.sendSystemMessage(uid, "MATCH_CREATED:" + match.getId());
            } catch (Exception e) {
                log.warn("sendSystemMessage failed, matchId={} toUserId={}, fallback to outbox",
                        match.getId(), uid, e);
                saveOutbox(match.getId(), ACTION_SYSTEM_MSG, "{\"toUserId\":" + uid + "}");
            }
        }

        if (dhUserId > 0) {
            long bhUserId = dhUserId == low ? high : low;
            try {
                imClient.triggerDhOpening(dhUserId, bhUserId);
            } catch (Exception e) {
                log.warn("triggerDhOpening failed, matchId={} dh={}, fallback to outbox",
                        match.getId(), dhUserId, e);
                saveOutbox(match.getId(), ACTION_DH_OPENING,
                        "{\"dhUserId\":" + dhUserId + ",\"toUserId\":" + bhUserId + "}");
            }
        }
    }

    private void saveOutbox(long matchId, String action, String payloadJson) {
        try {
            MatchOutbox outbox = new MatchOutbox();
            outbox.setId(idGen.nextId());
            outbox.setMatchId(matchId);
            outbox.setAction(action);
            outbox.setPayloadJson(payloadJson);
            outbox.setAttempts(0);
            outbox.setNextRetryAt(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(30));
            outbox.setStatus("PENDING");
            outboxManager.insert(outbox);
        } catch (Exception e) {
            // outbox 都写不进去只能靠日志兜底
            log.error("saveOutbox failed: matchId={} action={} payload={}", matchId, action, payloadJson, e);
        }
    }
}
