package com.dating.match.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.match.entity.MatchOutbox;
import com.dating.match.mapper.MatchOutboxMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Component
@RequiredArgsConstructor
public class MatchOutboxManager {

    /** 超过该次数标记 DEAD，不再重试 */
    public static final int MAX_ATTEMPTS = 10;

    private final MatchOutboxMapper mapper;

    public void insert(MatchOutbox outbox) {
        mapper.insert(outbox);
    }

    /** 到期待重试的 PENDING 行 */
    public List<MatchOutbox> duePending(int limit) {
        return mapper.selectList(new LambdaQueryWrapper<MatchOutbox>()
                .eq(MatchOutbox::getStatus, "PENDING")
                .le(MatchOutbox::getNextRetryAt, OffsetDateTime.now(ZoneOffset.UTC))
                .orderByAsc(MatchOutbox::getNextRetryAt)
                .last("LIMIT " + limit));
    }

    public void markDone(MatchOutbox outbox) {
        outbox.setStatus("DONE");
        mapper.updateById(outbox);
    }

    /** 失败：attempts+1，指数退避（30s * 2^attempts，上限 1h）；超限 DEAD */
    public void markFailed(MatchOutbox outbox) {
        int attempts = outbox.getAttempts() + 1;
        outbox.setAttempts(attempts);
        if (attempts >= MAX_ATTEMPTS) {
            outbox.setStatus("DEAD");
        } else {
            long backoffSeconds = Math.min(30L << attempts, 3600L);
            outbox.setNextRetryAt(OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(backoffSeconds));
        }
        mapper.updateById(outbox);
    }
}
