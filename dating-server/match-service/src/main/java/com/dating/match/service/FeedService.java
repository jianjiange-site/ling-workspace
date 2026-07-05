package com.dating.match.service;

import com.dating.ling.proto.match.Card;
import com.dating.ling.proto.user.Profile;
import com.dating.match.client.UserServiceClient;
import com.dating.match.config.MatchCacheKey;
import com.dating.match.constant.SubscriptionTier;
import com.dating.match.constant.UserType;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * GetTodayFeed（PRD §4.3）：LPOP 弹出 + match:swiped SET 二次过滤 + 空了自动重建。
 * LPOP 只消耗 LIST 库存，不消耗 swipe 配额；配额由 SwipeCard / SuperHi 时扣减。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FeedService {

    private static final int DEFAULT_COUNT = 5;
    private static final int MAX_COUNT     = 20;

    private final QuotaService        quotaService;
    private final ColdStartService    coldStartService;
    private final UserServiceClient   userClient;
    private final StringRedisTemplate redis;
    private final MatchCacheKey       cacheKey;

    public FeedResult getTodayFeed(long userId, int count) {
        int want = count <= 0 ? DEFAULT_COUNT : Math.min(count, MAX_COUNT);

        SubscriptionTier tier = quotaService.tierOf(userId);
        if (quotaService.cardsExhausted(userId, tier)) {
            return new FeedResult(List.of(), true);
        }
        int need = Math.min(want, quotaService.remainingCards(userId, tier));

        List<String> raw = new ArrayList<>(need);
        boolean rebuilt = false;
        while (raw.size() < need) {
            List<String> batch = redis.opsForList().leftPop(cacheKey.feed(userId), need - raw.size());
            if (batch == null || batch.isEmpty()) {
                if (rebuilt) {
                    break;   // 重建后还是空，极端兜底
                }
                // 不区分 D1 cron 失败 / 消费完，统一实时重建，对 App 透明（常规路径，无降级日志）
                coldStartService.buildAndPush(userId);
                rebuilt = true;
                continue;
            }
            raw.addAll(filterSwiped(userId, batch));
        }

        return new FeedResult(assembleCards(raw), false);
    }

    /**
     * 二次过滤：LPOP 出的卡片再校验是否已 swipe（覆盖"召回快照过时"边界，PRD §4.3）。
     * 命中的直接丢弃不放回；SMISMEMBER 批量 O(1)。
     */
    private List<String> filterSwiped(long userId, List<String> batch) {
        Object[] targetIds = batch.stream().map(FeedService::extractId).toArray();
        Map<Object, Boolean> hits = redis.opsForSet().isMember(cacheKey.swiped(userId), targetIds);
        if (hits == null) {
            return batch;
        }
        List<String> passed = new ArrayList<>(batch.size());
        for (String element : batch) {
            if (!Boolean.TRUE.equals(hits.get(extractId(element)))) {
                passed.add(element);
            }
        }
        return passed;
    }

    /** batchGetProfile 拼装 Card VO；profile 缺失（已注销）的直接丢弃 */
    private List<Card> assembleCards(List<String> elements) {
        if (elements.isEmpty()) {
            return List.of();
        }
        List<Long> ids = elements.stream().map(e -> Long.parseLong(extractId(e))).toList();
        Map<Long, Profile> profiles = userClient.batchGetProfile(ids);

        List<Card> cards = new ArrayList<>(elements.size());
        for (String element : elements) {
            String[] parts = element.split(":");
            long targetId = Long.parseLong(parts[0]);
            int targetType = parts.length > 1 ? Integer.parseInt(parts[1]) : UserType.BH.getCode();
            Profile p = profiles.get(targetId);
            if (p == null) {
                continue;
            }
            Card.Builder card = Card.newBuilder()
                    .setTargetUserId(targetId)
                    .setTargetUserType(targetType)
                    .setNickname(p.getNickname())
                    .setAge(p.getAge())
                    .setBio(p.getBio())
                    // distance 需 user-service nearbyUsers 侧下发，Profile 无坐标；DH 恒 -1
                    .setDistanceKm(-1);
            if (!p.getAvatar().getOriginalKey().isEmpty()) {
                card.addPhotoKeys(p.getAvatar().getOriginalKey());
            }
            cards.add(card.build());
        }
        return cards;
    }

    private static String extractId(String element) {
        int idx = element.indexOf(':');
        return idx < 0 ? element : element.substring(0, idx);
    }

    @Value
    public static class FeedResult {
        List<Card> cards;
        boolean exhausted;
    }
}
