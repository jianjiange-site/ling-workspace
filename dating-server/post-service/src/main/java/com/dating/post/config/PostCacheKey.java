package com.dating.post.config;

import lombok.RequiredArgsConstructor;

/**
 * 统一 Redis key 生成器，所有 key 以 {prefix}: 开头。
 * prefix 由 application-dev.yml app.cache.key-prefix 注入，不硬编码。
 */
@RequiredArgsConstructor
public class PostCacheKey {

    private final String prefix;

    public String postDetail(long postId) {
        return prefix + ":post:detail:" + postId;
    }

    public String likeIncr(long postId) {
        return prefix + ":post:stat:incr:" + postId + ":likes";
    }

    public String commentIncr(long postId) {
        return prefix + ":post:stat:incr:" + postId + ":comments";
    }

    public String commentZset(long postId) {
        return prefix + ":post:comments:" + postId;
    }

    public String updatedSet() {
        return prefix + ":post:updated_set";
    }

    public String userTimeline(long userId) {
        return prefix + ":user:timeline:" + userId;
    }

    public String feedPoolRecommend(String gender) {
        return prefix + ":feed:pool:recommend:" + gender;
    }

    public String feedPoolRecommendTmp(String gender) {
        return prefix + ":feed:pool:recommend:" + gender + ":tmp";
    }

    public String feedColdStart(String gender) {
        return prefix + ":feed:cold_start:pool:" + gender;
    }

    public String readBloom(long userId) {
        return prefix + ":user:read:bloom:" + userId;
    }
}
