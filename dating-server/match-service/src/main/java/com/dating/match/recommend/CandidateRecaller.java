package com.dating.match.recommend;

import com.dating.match.client.UserServiceClient;
import com.dating.match.config.MatchProperties;
import com.dating.match.dto.RecoUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 双池召回（D0/D1 共用一套流程，只在偏好来源与过滤强度上不同，PRD §4.1 / §4.2.2）。
 * DH 池渐进扩范围凑满目标；BH 池单次调用，不放宽，不够就不够（merge 阶段 DH 补齐）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CandidateRecaller {

    public static final int POOL_TARGET = 240;

    private final UserServiceClient userClient;
    private final MatchProperties   props;

    /**
     * DH 池：L0~L3 渐进扩范围，每层失败补足后停（PRD §4.1）。
     * 层级阈值运营可调（Nacos match.cold_start.levels.dh[]），此处取 PRD 默认值。
     * 永远固定排除：非异性 DH + user_swipe_history 全部 target。
     */
    public List<RecoUser> recallDhPool(RecoUser self, Collection<Long> excludeUserIds) {
        int oppositeGender = oppositeGender(self.getGender());
        List<Level> levels = List.of(
                new Level(self.getAge() - 5,  self.getAge() + 5,  self.getBeautyScore() - 15, self.getBeautyScore() + 15, List.of(self.getRace())),
                new Level(self.getAge() - 5,  self.getAge() + 5,  self.getBeautyScore() - 15, self.getBeautyScore() + 15, List.of()),
                new Level(self.getAge() - 10, self.getAge() + 10, self.getBeautyScore() - 25, self.getBeautyScore() + 25, List.of()),
                new Level(18, 120, 0, 100, List.of()));

        List<RecoUser> pool = new ArrayList<>(POOL_TARGET);
        Set<Long> seen = new HashSet<>(excludeUserIds);
        for (Level level : levels) {
            if (pool.size() >= POOL_TARGET) break;
            List<RecoUser> batch = userClient.listDhCandidates(
                    oppositeGender,
                    Math.max(18, level.ageMin), level.ageMax,
                    Math.max(0, level.beautyMin), Math.min(100, level.beautyMax),
                    level.races, seen, POOL_TARGET - pool.size());
            for (RecoUser c : batch) {
                if (seen.add(c.getUserId())) {
                    pool.add(c);
                }
            }
        }
        return pool;
    }

    /**
     * D0 BH 池：单次调用，严格条件（±5 / ±15 / 同人种 / ≤100km / 7 天活跃），不放宽。
     */
    public List<RecoUser> recallBhPoolStrict(RecoUser self, Collection<Long> excludeUserIds) {
        MatchProperties.ColdStart.Bh bh = props.getColdStart().getBh();
        return userClient.nearbyUsers(
                self.getUserId(), bh.getRadiusKm(),
                Math.max(18, self.getAge() - bh.getAgeWindow()), self.getAge() + bh.getAgeWindow(),
                Math.max(0, self.getBeautyScore() - bh.getBeautyWindow()),
                Math.min(100, self.getBeautyScore() + bh.getBeautyWindow()),
                List.of(self.getRace()), bh.getActiveDays(), POOL_TARGET, excludeUserIds);
    }

    /**
     * D1 BH 池：radius 200km + 7 天活跃硬过滤（user-service 端），宽 age/beauty/race。
     */
    public List<RecoUser> recallBhPoolWide(RecoUser self, Collection<Long> excludeUserIds) {
        return userClient.nearbyUsers(
                self.getUserId(), props.getD1().getRadiusKm(),
                18, 120, 0, 100, List.of(),
                props.getD1().getActiveDays(), POOL_TARGET, excludeUserIds);
    }

    public static int oppositeGender(int gender) {
        // 全平台异性恋假设（PRD §10 confirm），服务端反推目标性别
        return gender == 1 ? 2 : 1;
    }

    private record Level(int ageMin, int ageMax, int beautyMin, int beautyMax, List<String> races) {
    }
}
