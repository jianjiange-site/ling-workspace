package com.dating.post.service;

import com.dating.post.client.UserClient;
import com.dating.post.config.PostCacheKey;
import com.dating.post.entity.Post;
import com.dating.post.entity.PostStat;
import com.dating.post.manager.PostManager;
import com.dating.post.manager.PostStatManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class FeedService {

    private final PostManager         postManager;
    private final PostStatManager     statManager;
    private final UserClient          userClient;
    private final StringRedisTemplate redis;
    private final PostCacheKey        cacheKey;
    private final RedissonClient      redisson;
    private final PostReadService     postReadService;

    private static final Duration TTL_7D = Duration.ofDays(7);

    // 10 条一页的位置规则（0-indexed）
    private static final Set<Integer> RECOMMEND_SLOTS   = Set.of(0, 1, 3, 4, 6, 7, 8, 9);
    private static final int          FRIEND_SLOT        = 2;
    private static final int          COLD_START_SLOT    = 5;
    private static final int          PAGE_SIZE_DEFAULT  = 10;

    public static class FeedResult {
        public List<PostReadService.PostDetail> items      = new ArrayList<>();
        public String                           nextCursor = "0:0";
        public boolean                          hasMore    = false;
    }

    public FeedResult getRecommendFeed(long userId, String cursor, int pageSize) {
        if (pageSize <= 0) pageSize = PAGE_SIZE_DEFAULT;

        int recOffset = 0, csOffset = 0;
        if (cursor != null && cursor.contains(":")) {
            String[] parts = cursor.split(":");
            recOffset = Integer.parseInt(parts[0]);
            csOffset  = Integer.parseInt(parts[1]);
        }

        boolean isMale   = userClient.isMale(userId);
        String oppSex    = isMale ? "female" : "male";

        // 三路拉取
        List<Long> recIds    = zrevrangeIds(cacheKey.feedPoolRecommend(oppSex), recOffset, recOffset + 30);
        List<Long> friendIds = zrevrangeByScoreIds(cacheKey.userTimeline(userId), 6);
        List<Long> csIds     = zrevrangeIds(cacheKey.feedColdStart(oppSex), csOffset, csOffset + 10);

        // 布隆过滤已读
        RBloomFilter<String> bloom = getOrCreateBloom(userId);
        recIds    = filterBloom(recIds,    bloom);
        friendIds = filterBloom(friendIds, bloom);
        csIds     = filterBloom(csIds,     bloom);

        // 三路混排
        List<Long> merged = mergeThreeWay(recIds, friendIds, csIds, pageSize, userId);

        FeedResult result = new FeedResult();
        for (Long postId : merged) {
            try {
                result.items.add(postReadService.getPostDetail(postId));
                bloom.add(String.valueOf(postId));
            } catch (Exception e) {
                log.warn("Feed skip deleted postId={}", postId);
            }
        }

        result.nextCursor = (recOffset + pageSize) + ":" + (csOffset + 1);
        result.hasMore    = !merged.isEmpty();
        log.info("Feed returned: userId={} size={} recommend={} friends={} coldStart={}",
                userId, result.items.size(), recIds.size(), friendIds.size(), csIds.size());
        return result;
    }

    /** Hacker News 变体重建全网热门池，由 FeedScoreJob 每 5 分钟调用 */
    public void rebuildRecommendPool() {
        List<Post> posts = postManager.listRecentPosts(3);
        if (posts.isEmpty()) return;

        List<Long> postIds = posts.stream().map(Post::getPostId).toList();
        Map<Long, PostStat> statMap = statManager.batchGetByPostIds(postIds)
                .stream().collect(Collectors.toMap(PostStat::getPostId, s -> s));

        // 批量查性别（Caffeine 30s 本地缓存在 UserClient 内部）
        List<Long> userIds = posts.stream().map(Post::getUserId).distinct().toList();
        Map<Long, Boolean> genderMap = userClient.getGenders(userIds);

        Map<String, List<Map.Entry<Long, Double>>> buckets = new HashMap<>();
        buckets.put("male",   new ArrayList<>());
        buckets.put("female", new ArrayList<>());

        long nowMs = System.currentTimeMillis();
        for (Post p : posts) {
            PostStat stat = statMap.get(p.getPostId());
            long likes    = getLikeRealtime(p.getPostId(), stat);
            long comments = getCommentRealtime(p.getPostId(), stat);

            double hoursDiff = (nowMs - (p.getCreatedAt() != null
                    ? p.getCreatedAt().toInstant().toEpochMilli() : nowMs)) / 3_600_000.0;
            double score = (10.0 + likes + 3.0 * comments) / Math.pow(hoursDiff + 2, 1.5);

            boolean isMale = Boolean.TRUE.equals(genderMap.get(p.getUserId()));
            String bucket  = isMale ? "male" : "female";
            buckets.get(bucket).add(Map.entry(p.getPostId(), score));
        }

        for (Map.Entry<String, List<Map.Entry<Long, Double>>> entry : buckets.entrySet()) {
            String gender  = entry.getKey();
            String tmpKey  = cacheKey.feedPoolRecommendTmp(gender);
            String finalKey = cacheKey.feedPoolRecommend(gender);

            redis.delete(tmpKey);
            for (Map.Entry<Long, Double> e : entry.getValue()) {
                redis.opsForZSet().add(tmpKey, String.valueOf(e.getKey()), e.getValue());
            }
            Long size = redis.opsForZSet().size(tmpKey);
            if (size != null && size > 3000) {
                redis.opsForZSet().removeRange(tmpKey, 0, size - 3001);
            }
            redis.expire(tmpKey, TTL_7D);
            redis.rename(tmpKey, finalKey);
            redis.expire(finalKey, TTL_7D);
        }

        log.info("Feed pool rebuilt, candidates={} male={} female={}",
                posts.size(), buckets.get("male").size(), buckets.get("female").size());
    }

    private List<Long> mergeThreeWay(List<Long> rec, List<Long> friend,
                                     List<Long> cs, int pageSize, long userId) {
        List<Long> result         = new ArrayList<>();
        Set<Long>  usedFriendPost = new HashSet<>();
        Iterator<Long> recIt     = rec.iterator();
        Iterator<Long> friendIt  = friend.iterator();
        Iterator<Long> csIt      = cs.iterator();

        for (int i = 0; i < pageSize; i++) {
            if (i == FRIEND_SLOT) {
                Long fId = nextUnique(friendIt, usedFriendPost);
                result.add(fId != null ? fId : nextOrNull(recIt));
            } else if (i == COLD_START_SLOT) {
                Long csId = nextOrNull(csIt);
                result.add(csId != null ? csId : nextOrNull(recIt));
            } else {
                Long rId = nextOrNull(recIt);
                if (rId == null) rId = nextOrNull(csIt);
                if (rId == null) rId = nextOrNull(friendIt);
                result.add(rId);
            }
        }
        result.removeIf(Objects::isNull);
        return result;
    }

    private Long nextUnique(Iterator<Long> it, Set<Long> used) {
        while (it.hasNext()) {
            Long id = it.next();
            if (used.add(id)) return id;
        }
        return null;
    }

    private Long nextOrNull(Iterator<Long> it) {
        return it.hasNext() ? it.next() : null;
    }

    private List<Long> zrevrangeIds(String key, int start, int end) {
        Set<String> raw = redis.opsForZSet().reverseRange(key, start, end);
        if (raw == null) return Collections.emptyList();
        return raw.stream().map(Long::parseLong).collect(Collectors.toList());
    }

    private List<Long> zrevrangeByScoreIds(String key, int count) {
        long now7d = System.currentTimeMillis() / 1000L - 7 * 86400;
        Set<String> raw = redis.opsForZSet()
                .reverseRangeByScore(key, now7d, Double.MAX_VALUE, 0, count);
        if (raw == null) return Collections.emptyList();
        return raw.stream().map(Long::parseLong).collect(Collectors.toList());
    }

    private List<Long> filterBloom(List<Long> ids, RBloomFilter<String> bloom) {
        return ids.stream().filter(id -> !bloom.contains(String.valueOf(id))).collect(Collectors.toList());
    }

    private RBloomFilter<String> getOrCreateBloom(long userId) {
        RBloomFilter<String> bf = redisson.getBloomFilter(cacheKey.readBloom(userId));
        if (!bf.isExists()) {
            bf.tryInit(5000, 0.01);
            bf.expire(Duration.ofDays(7));
        }
        return bf;
    }

    private long getLikeRealtime(long postId, PostStat stat) {
        long base  = stat == null ? 0L : stat.getLikeCount();
        String val = redis.opsForValue().get(cacheKey.likeIncr(postId));
        return base + (val == null ? 0L : Long.parseLong(val));
    }

    private long getCommentRealtime(long postId, PostStat stat) {
        long base  = stat == null ? 0L : stat.getCommentCount();
        String val = redis.opsForValue().get(cacheKey.commentIncr(postId));
        return base + (val == null ? 0L : Long.parseLong(val));
    }
}
