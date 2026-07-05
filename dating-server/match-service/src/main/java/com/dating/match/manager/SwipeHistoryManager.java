package com.dating.match.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.match.constant.SwipeDirection;
import com.dating.match.entity.UserSwipeHistory;
import com.dating.match.mapper.UserSwipeHistoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class SwipeHistoryManager {

    private final UserSwipeHistoryMapper mapper;

    /** 幂等判断：同 (user, target) 是否已 swipe 过（任何方向） */
    public UserSwipeHistory find(long userId, long targetUserId) {
        return mapper.selectOne(new LambdaQueryWrapper<UserSwipeHistory>()
                .eq(UserSwipeHistory::getUserId, userId)
                .eq(UserSwipeHistory::getTargetUserId, targetUserId));
    }

    public void insert(UserSwipeHistory history) {
        mapper.insert(history);
    }

    /** 该用户所有已 swipe 的 target_user_id（召回排除用，任何方向） */
    public Set<Long> allTargetIds(long userId) {
        return mapper.selectList(new LambdaQueryWrapper<UserSwipeHistory>()
                        .select(UserSwipeHistory::getTargetUserId)
                        .eq(UserSwipeHistory::getUserId, userId))
                .stream().map(UserSwipeHistory::getTargetUserId).collect(Collectors.toSet());
    }

    /** 对方是否右划 / Super Hi 过我（互划判定 + mutual_like_bonus 反查） */
    public boolean hasRightSwiped(long fromUserId, long toUserId) {
        return mapper.selectCount(new LambdaQueryWrapper<UserSwipeHistory>()
                .eq(UserSwipeHistory::getUserId, fromUserId)
                .eq(UserSwipeHistory::getTargetUserId, toUserId)
                .in(UserSwipeHistory::getDirection,
                        SwipeDirection.RIGHT.getCode(), SwipeDirection.SUPER_HI.getCode())) > 0;
    }

    /** 昨天有过任何划卡行为（D1 前置条件） */
    public boolean hasSwipedSince(long userId, OffsetDateTime since) {
        return mapper.selectCount(new LambdaQueryWrapper<UserSwipeHistory>()
                .eq(UserSwipeHistory::getUserId, userId)
                .ge(UserSwipeHistory::getSwipedAt, since)) > 0;
    }

    /** since 之后有划卡行为的 user_id 去重列表（D1 全量扫描入口） */
    public List<Long> distinctActiveUserIds(OffsetDateTime since) {
        return mapper.selectList(new LambdaQueryWrapper<UserSwipeHistory>()
                        .select(UserSwipeHistory::getUserId)
                        .ge(UserSwipeHistory::getSwipedAt, since))
                .stream().map(UserSwipeHistory::getUserId).distinct().collect(Collectors.toList());
    }

    /** 右划 / Super Hi 过我的所有 user_id（D1 mutual_like_bonus 批量反查，禁 N+1） */
    public Set<Long> rightSwipedMe(long userId) {
        return mapper.selectList(new LambdaQueryWrapper<UserSwipeHistory>()
                        .select(UserSwipeHistory::getUserId)
                        .eq(UserSwipeHistory::getTargetUserId, userId)
                        .in(UserSwipeHistory::getDirection,
                                SwipeDirection.RIGHT.getCode(), SwipeDirection.SUPER_HI.getCode()))
                .stream().map(UserSwipeHistory::getUserId).collect(Collectors.toSet());
    }

    /** 最近 windowDays 天右划记录（偏好建模用，只取 RIGHT / SUPER_HI） */
    public List<UserSwipeHistory> recentRightSwipes(long userId, int windowDays) {
        return mapper.selectList(new LambdaQueryWrapper<UserSwipeHistory>()
                .eq(UserSwipeHistory::getUserId, userId)
                .in(UserSwipeHistory::getDirection,
                        SwipeDirection.RIGHT.getCode(), SwipeDirection.SUPER_HI.getCode())
                .ge(UserSwipeHistory::getSwipedAt, OffsetDateTime.now().minusDays(windowDays)));
    }
}
