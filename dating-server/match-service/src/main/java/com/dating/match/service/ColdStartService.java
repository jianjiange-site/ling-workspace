package com.dating.match.service;

import com.dating.match.client.UserServiceClient;
import com.dating.match.config.MatchCacheKey;
import com.dating.match.config.MatchProperties;
import com.dating.match.dto.RecoUser;
import com.dating.match.manager.SwipeHistoryManager;
import com.dating.match.recommend.CandidateRecaller;
import com.dating.match.recommend.FeedMerger;
import com.dating.match.recommend.Ranker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * D0 冷启动 / 队列空实时重建（PRD §4.1 / §4.3）。
 * 每次触发实时双池召回 + 字典序硬排序 + 按比例 merge，RPUSH 追加（不 DEL）。
 * 不预分桶、不持久化，Redis LIST 是唯一存储。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ColdStartService {

    private static final long FEED_TTL_DAYS = 7;

    private final UserServiceClient   userClient;
    private final SwipeHistoryManager swipeHistoryManager;
    private final CandidateRecaller   recaller;
    private final FeedMerger          merger;
    private final Ranker              ranker;
    private final MatchProperties     props;
    private final StringRedisTemplate redis;
    private final MatchCacheKey       cacheKey;

    /**
     * 实时双池召回 → merge → RPUSH。
     * @return 实际入队张数（0 = 用户画像取不到 / 两池全空）
     */
    public int buildAndPush(long userId) {
        RecoUser self = userClient.getRecoProfile(userId);
        if (self == null) {
            log.warn("buildAndPush skipped, no profile: userId={}", userId);
            return 0;
        }

        Set<Long> exclude = swipeHistoryManager.allTargetIds(userId);
        exclude.add(userId);

        List<RecoUser> dhPool = recaller.recallDhPool(self, exclude);
        List<RecoUser> bhPool = recaller.recallBhPoolStrict(self, exclude);

        // D0 字典序硬排序（PRD §4.1 末尾）—— 不走 D1 打分公式
        // BH 池 4 级：新 BH → 同人种 → 年龄差 → 颜值
        bhPool.sort(Comparator
                .comparing((RecoUser c) -> ranker.isNewBh(c), Comparator.reverseOrder())
                .thenComparing(c -> c.getRace().equals(self.getRace()), Comparator.reverseOrder())
                .thenComparingInt(c -> Math.abs(c.getAge() - self.getAge()))
                .thenComparing(RecoUser::getBeautyScore, Comparator.reverseOrder()));
        // DH 池 3 级：同人种 → 年龄差 → 颜值（DH 没有"新人"概念）
        dhPool.sort(Comparator
                .comparing((RecoUser c) -> c.getRace().equals(self.getRace()), Comparator.reverseOrder())
                .thenComparingInt(c -> Math.abs(c.getAge() - self.getAge()))
                .thenComparing(RecoUser::getBeautyScore, Comparator.reverseOrder()));

        List<RecoUser> merged = merger.merge(bhPool, dhPool,
                props.getColdStart().getBhRatio(), props.getD1().getQueueSize());
        if (merged.isEmpty()) {
            log.warn("buildAndPush produced empty feed: userId={} (DH pool empty?)", userId);
            return 0;
        }

        String key = cacheKey.feed(userId);
        // RPUSH 追加不 DEL（允许多次累积，PRD §4.3 写入约定 2）
        redis.opsForList().rightPushAll(key, merged.stream()
                .map(c -> c.getUserId() + ":" + c.getUserType()).toList());
        redis.expire(key, FEED_TTL_DAYS, TimeUnit.DAYS);

        log.info("buildAndPush done: userId={} pushed={} bh={} dh={}",
                userId, merged.size(), bhPool.size(), dhPool.size());
        return merged.size();
    }
}
