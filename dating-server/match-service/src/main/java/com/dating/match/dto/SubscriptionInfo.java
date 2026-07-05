package com.dating.match.dto;

import com.dating.match.constant.SubscriptionTier;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SubscriptionInfo {

    private SubscriptionTier tier;

    /** 订阅到期时间 epoch ms；FREE 为 0 */
    private long expireAtMs;
}
