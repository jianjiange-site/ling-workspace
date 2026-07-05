package com.dating.match.recommend;

import com.dating.match.client.UserServiceClient;
import com.dating.match.constant.UserType;
import com.dating.match.dto.RecoUser;
import com.dating.match.dto.UserPreference;
import com.dating.match.entity.UserSwipeHistory;
import com.dating.match.manager.SwipeHistoryManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 偏好建模（PRD §4.2.1）：最近 30 天右划画像分布。
 * 样本数 < 10 回退 D0 prior（用户自身画像），避免噪声主导。
 */
@Component
@RequiredArgsConstructor
public class PreferenceBuilder {

    private static final int WINDOW_DAYS = 30;
    private static final int MIN_SAMPLES = 10;

    private final SwipeHistoryManager swipeHistoryManager;
    private final UserServiceClient   userClient;

    /**
     * @param self 用户自身画像（prior 回退用）
     */
    public UserPreference build(long userId, RecoUser self) {
        List<UserSwipeHistory> rights = swipeHistoryManager.recentRightSwipes(userId, WINDOW_DAYS);
        if (rights.size() < MIN_SAMPLES) {
            return prior(self);
        }

        // dh_bh_ratio 直接从 swipe 历史的 target_user_type 得到（无需 RPC）
        long dhCount = rights.stream()
                .filter(h -> h.getTargetUserType() == UserType.DH.getCode()).count();
        double dhBhRatio = (double) dhCount / rights.size();

        Map<Long, RecoUser> targets = userClient.batchGetRecoProfiles(
                rights.stream().map(UserSwipeHistory::getTargetUserId).collect(Collectors.toSet()));
        if (targets.size() < MIN_SAMPLES) {
            UserPreference p = prior(self);
            p.setDhBhRatio(dhBhRatio);
            p.setSampleCount(rights.size());
            return p;
        }

        List<Integer> ages = targets.values().stream().map(RecoUser::getAge).toList();
        List<Integer> beauties = targets.values().stream().map(RecoUser::getBeautyScore).toList();
        Map<String, Double> raceDist = targets.values().stream()
                .collect(Collectors.groupingBy(RecoUser::getRace,
                        Collectors.collectingAndThen(Collectors.counting(),
                                c -> (double) c / targets.size())));

        return UserPreference.builder()
                .ageMean(mean(ages))
                .ageStd(Math.max(1.0, std(ages)))
                .beautyMean(mean(beauties))
                .beautyStd(Math.max(1.0, std(beauties)))
                .raceDist(raceDist)
                .dhBhRatio(dhBhRatio)
                .sampleCount(rights.size())
                .fromPrior(false)
                .build();
    }

    /** D0 prior：用户自身画像（年龄 ±5 / 颜值 ±15 / 同人种，PRD §4.1） */
    public UserPreference prior(RecoUser self) {
        return UserPreference.builder()
                .ageMean(self.getAge())
                .ageStd(5.0)
                .beautyMean(self.getBeautyScore())
                .beautyStd(15.0)
                .raceDist(Map.of(self.getRace(), 1.0))
                .dhBhRatio(0.5)
                .sampleCount(0)
                .fromPrior(true)
                .build();
    }

    private static double mean(List<Integer> vals) {
        return vals.stream().mapToInt(Integer::intValue).average().orElse(0);
    }

    private static double std(List<Integer> vals) {
        double m = mean(vals);
        double var = vals.stream().mapToDouble(v -> (v - m) * (v - m)).average().orElse(0);
        return Math.sqrt(var);
    }
}
