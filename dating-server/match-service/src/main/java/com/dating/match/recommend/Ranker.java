package com.dating.match.recommend;

import com.dating.match.config.MatchProperties;
import com.dating.match.constant.UserType;
import com.dating.match.dto.RecoUser;
import com.dating.match.dto.UserPreference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/**
 * D1 池内打分（PRD §4.2.3）。仅用于 D1；D0 走 ColdStartService 的字典序硬排序。
 *
 * S(c) = base_score(c) + mutual_like_bonus(c) + new_bh_bonus(c)
 * base = w0*preference_similarity + w1*normalize(beauty) + w2*distance_decay + w3*activity
 * 两个 bonus 仅作用于 BH，可同时触发（+0.40），权重 / bonus 全走 Nacos。
 */
@Component
@RequiredArgsConstructor
public class Ranker {

    private final MatchProperties props;

    /**
     * @param rightSwipedMe 曾对当前用户 RIGHT/SUPER_HI 过的 user_id 集合（mutual_like_bonus 判定）
     */
    public double score(RecoUser c, UserPreference pref, Set<Long> rightSwipedMe) {
        boolean isBh = c.getUserType() == UserType.BH.getCode();
        List<Double> w = isBh ? props.getScore().getBhWeights() : props.getScore().getDhWeights();

        double base = w.get(0) * preferenceSimilarity(c, pref)
                + w.get(1) * (c.getBeautyScore() / 100.0)
                + w.get(2) * distanceDecay(c)
                + w.get(3) * activityScore(c);

        double bonus = 0;
        if (isBh) {
            if (rightSwipedMe.contains(c.getUserId())) {
                bonus += props.getScore().getMutualLikeBonus();
            }
            if (isNewBh(c)) {
                bonus += props.getScore().getNewBhBonus();
            }
        }
        return base + bonus;
    }

    /** 新 BH 判定（D0 第 1 排序键 / D1 new_bh_bonus 共用窗口） */
    public boolean isNewBh(RecoUser c) {
        return c.getUserType() == UserType.BH.getCode()
                && c.getCreatedAt() != null
                && ChronoUnit.DAYS.between(c.getCreatedAt(), OffsetDateTime.now(ZoneOffset.UTC))
                   <= props.getScore().getNewBhWindowDays();
    }

    /** age / beauty 高斯 PDF × race 占比，三项乘积 */
    private double preferenceSimilarity(RecoUser c, UserPreference pref) {
        double ageSim    = gaussian(c.getAge(), pref.getAgeMean(), pref.getAgeStd());
        double beautySim = gaussian(c.getBeautyScore(), pref.getBeautyMean(), pref.getBeautyStd());
        // 人种缺失 / 分布外给 0.1 底值，避免乘积整体归零
        double raceSim   = pref.getRaceDist().getOrDefault(c.getRace(), 0.1);
        return ageSim * beautySim * raceSim;
    }

    /** exp(-d/50km)；DH 无距离，固定 0.5（中性） */
    private double distanceDecay(RecoUser c) {
        if (c.getUserType() == UserType.DH.getCode() || c.getDistanceKm() < 0) {
            return 0.5;
        }
        return Math.exp(-c.getDistanceKm() / 50.0);
    }

    /** BH: exp(-离线天数/7)；DH 固定 0.5（中性），不参与活跃度比较 */
    private double activityScore(RecoUser c) {
        if (c.getUserType() == UserType.DH.getCode() || c.getLastActiveAt() == null) {
            return 0.5;
        }
        double days = ChronoUnit.HOURS.between(c.getLastActiveAt(),
                OffsetDateTime.now(ZoneOffset.UTC)) / 24.0;
        return Math.exp(-Math.max(0, days) / 7.0);
    }

    /** 无归一化系数的高斯：均值处 = 1，随偏离衰减 */
    private static double gaussian(double x, double mean, double std) {
        double z = (x - mean) / Math.max(1e-6, std);
        return Math.exp(-0.5 * z * z);
    }
}
