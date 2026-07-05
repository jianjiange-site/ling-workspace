package com.dating.match.recommend;

import com.dating.match.client.UserServiceClient;
import com.dating.match.config.MatchCacheKey;
import com.dating.match.config.MatchProperties;
import com.dating.match.dto.RecoUser;
import com.dating.match.dto.UserPreference;
import com.dating.match.manager.SwipeHistoryManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * D1 日更队列生成（PRD §4.2）：偏好建模 → 双池召回 → 打分取 top 240 →
 * 按比例 merge（L1 运营比例 + L2 个性化偏移）→ DEL + RPUSH 覆盖。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class D1Generator {

    private static final long FEED_TTL_DAYS = 7;

    private final UserServiceClient   userClient;
    private final SwipeHistoryManager swipeHistoryManager;
    private final PreferenceBuilder   preferenceBuilder;
    private final CandidateRecaller   recaller;
    private final Ranker              ranker;
    private final FeedMerger          merger;
    private final MatchProperties     props;
    private final StringRedisTemplate redis;
    private final MatchCacheKey       cacheKey;

    /** D1QueueScheduler 调用：给昨天有划卡行为的所有用户重建队列 */
    public void runDaily() {
        OffsetDateTime yesterdayStart = LocalDate.now(ZoneOffset.UTC).minusDays(1)
                .atStartOfDay().atOffset(ZoneOffset.UTC);
        List<Long> userIds = swipeHistoryManager.distinctActiveUserIds(yesterdayStart);
        log.info("D1 generation start: {} active users", userIds.size());

        int ok = 0, skipped = 0;
        for (Long userId : userIds) {
            try {
                if (generateFor(userId) > 0) {
                    ok++;
                } else {
                    skipped++;   // 用户已注销 / 画像缺失 → 跳过，延用旧队列（PRD §8）
                }
            } catch (Exception e) {
                log.error("D1 generation failed for userId={}", userId, e);
            }
        }
        log.info("D1 generation done: ok={} skipped={}", ok, skipped);
    }

    /**
     * 单用户 D1 生成。
     * @return 入队张数；0 = 跳过（画像缺失 / 两池全空，Redis LIST 不被覆盖）
     */
    public int generateFor(long userId) {
        RecoUser self = userClient.getRecoProfile(userId);
        if (self == null) {
            return 0;
        }

        UserPreference pref = preferenceBuilder.build(userId, self);
        Set<Long> exclude = swipeHistoryManager.allTargetIds(userId);
        exclude.add(userId);
        Set<Long> rightSwipedMe = swipeHistoryManager.rightSwipedMe(userId);

        List<RecoUser> dhPool = recaller.recallDhPool(self, exclude);
        List<RecoUser> bhPool = recaller.recallBhPoolWide(self, exclude);

        // 池内按 4.2.3 score 降序取 top 240，不做 MMR / ε-greedy（PRD §4.2.4）
        Comparator<RecoUser> byScoreDesc = Comparator.comparingDouble(
                (RecoUser c) -> ranker.score(c, pref, rightSwipedMe)).reversed();
        dhPool.sort(byScoreDesc);
        bhPool.sort(byScoreDesc);
        int cap = props.getD1().getQueueSize();
        dhPool = dhPool.size() > cap ? dhPool.subList(0, cap) : dhPool;
        bhPool = bhPool.size() > cap ? bhPool.subList(0, cap) : bhPool;

        double bhRatio = finalBhRatio(pref);
        List<RecoUser> merged = merger.merge(bhPool, dhPool, bhRatio, cap);
        if (merged.isEmpty()) {
            return 0;
        }

        double shortRatio = merger.bhShortRatio(bhPool.size(), bhRatio, cap);
        if (shortRatio > 0.30) {
            // 监控口径 match.d1.bh_short_ratio：BH 池跟不上运营比例（PRD §4.2.5）
            log.warn("D1 bh_short_ratio high: userId={} shortRatio={} bhPool={}",
                    userId, String.format("%.2f", shortRatio), bhPool.size());
        }

        String key = cacheKey.feed(userId);
        // DEL + RPUSH 覆盖式重写（PRD §4.3 写入约定 1）
        redis.delete(key);
        redis.opsForList().rightPushAll(key, merged.stream()
                .map(c -> c.getUserId() + ":" + c.getUserType()).toList());
        redis.expire(key, FEED_TTL_DAYS, TimeUnit.DAYS);
        return merged.size();
    }

    /**
     * final_bh_ratio = clamp(L1 运营基础比例 + L2 个性化偏移, 0, 1)（PRD §4.2.5）。
     * 偏移量 = (0.5 - dh_bh_ratio) × offset × 2，clamp ±offset；样本 < 10 不偏移。
     */
    private double finalBhRatio(UserPreference pref) {
        double ratio = props.getD1().getBhRatio();
        if (props.getD1().isPreferenceEnabled() && pref.getSampleCount() >= 10) {
            double offset = props.getD1().getPreferenceOffset();
            double delta = (0.5 - pref.getDhBhRatio()) * offset * 2;
            ratio += Math.max(-offset, Math.min(offset, delta));
        }
        return Math.max(0, Math.min(1, ratio));
    }
}
