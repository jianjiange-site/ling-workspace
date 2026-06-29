package com.dating.user.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.user.entity.UserInterest;
import com.dating.user.mapper.UserInterestMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Component
@RequiredArgsConstructor
public class UserInterestManager {

    private final UserInterestMapper mapper;

    public List<UserInterest> listByUserId(long userId) {
        return mapper.selectList(
                new LambdaQueryWrapper<UserInterest>()
                        .eq(UserInterest::getUserId, userId)
                        .orderByAsc(UserInterest::getSortOrder));
    }

    /** 批量读，单次 WHERE user_id IN (...)（红线 1） */
    public List<UserInterest> listByUserIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return Collections.emptyList();
        return mapper.selectList(
                new LambdaQueryWrapper<UserInterest>()
                        .in(UserInterest::getUserId, userIds)
                        .orderByAsc(UserInterest::getSortOrder));
    }

    /** 全量替换：事务内 DELETE WHERE user_id + 批量 INSERT（design §5.6） */
    @Transactional(rollbackFor = Exception.class)
    public void replaceAll(long userId, List<UserInterest> interests) {
        mapper.delete(new LambdaQueryWrapper<UserInterest>().eq(UserInterest::getUserId, userId));
        if (interests != null) {
            for (UserInterest it : interests) {
                it.setId(null);
                it.setUserId(userId);
                mapper.insert(it);
            }
        }
    }
}
