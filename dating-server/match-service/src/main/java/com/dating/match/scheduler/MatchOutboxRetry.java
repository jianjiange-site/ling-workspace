package com.dating.match.scheduler;

import com.dating.match.client.ImServiceClient;
import com.dating.match.entity.MatchOutbox;
import com.dating.match.manager.MatchOutboxManager;
import com.dating.match.service.MatchService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * match 远程副作用失败重试（PRD §5.3 / §7.5）。
 * 指数退避由 MatchOutboxManager.markFailed 维护，超过 10 次标记 DEAD。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MatchOutboxRetry {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int BATCH = 100;

    private final MatchOutboxManager outboxManager;
    private final ImServiceClient    imClient;

    @Scheduled(fixedDelay = 30_000)
    public void run() {
        List<MatchOutbox> pending = outboxManager.duePending(BATCH);
        for (MatchOutbox outbox : pending) {
            try {
                execute(outbox);
                outboxManager.markDone(outbox);
            } catch (Exception e) {
                log.warn("outbox retry failed: id={} action={} attempts={}",
                        outbox.getId(), outbox.getAction(), outbox.getAttempts(), e);
                outboxManager.markFailed(outbox);
            }
        }
    }

    private void execute(MatchOutbox outbox) throws Exception {
        JsonNode payload = MAPPER.readTree(outbox.getPayloadJson());
        switch (outbox.getAction()) {
            case MatchService.ACTION_ENSURE_CONVERSATION -> imClient.ensureConversation(
                    payload.get("userIdLow").asLong(), payload.get("userIdHigh").asLong());
            case MatchService.ACTION_SYSTEM_MSG -> imClient.sendSystemMessage(
                    payload.get("toUserId").asLong(), "MATCH_CREATED:" + outbox.getMatchId());
            case MatchService.ACTION_DH_OPENING -> imClient.triggerDhOpening(
                    payload.get("dhUserId").asLong(), payload.get("toUserId").asLong());
            default -> throw new IllegalStateException("unknown outbox action: " + outbox.getAction());
        }
    }
}
