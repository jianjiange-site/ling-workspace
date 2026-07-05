package com.dating.match.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.match.constant.UserType;
import com.dating.match.entity.LikeRecord;
import com.dating.match.mapper.LikeRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class LikeRecordManager {

    private final LikeRecordMapper mapper;

    public void upsert(long id, long fromUserId, long toUserId, int fromUserType, int source, String likeContent) {
        mapper.upsert(id, fromUserId, toUserId, fromUserType, source, likeContent);
    }

    public void deleteBidirectional(long low, long high) {
        mapper.deleteBidirectional(low, high);
    }

    /** Likes of me 分页（liked_at DESC） */
    public List<LikeRecord> pageByToUser(long toUserId, int offset, int limit) {
        return mapper.selectList(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getToUserId, toUserId)
                .orderByDesc(LikeRecord::getLikedAt)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }

    /** 24h 内 DH like 计数（真实感上限，PRD §6.4） */
    public long countDhLikesIn24h(long toUserId) {
        return mapper.selectCount(new LambdaQueryWrapper<LikeRecord>()
                .eq(LikeRecord::getToUserId, toUserId)
                .eq(LikeRecord::getFromUserType, UserType.DH.getCode())
                .ge(LikeRecord::getLikedAt, OffsetDateTime.now(ZoneOffset.UTC).minusHours(24)));
    }

    /** 已 like 过该用户的所有 from_user_id（DH 计划 exclude 用） */
    public List<Long> fromUserIds(long toUserId) {
        return mapper.selectList(new LambdaQueryWrapper<LikeRecord>()
                        .select(LikeRecord::getFromUserId)
                        .eq(LikeRecord::getToUserId, toUserId))
                .stream().map(LikeRecord::getFromUserId).collect(Collectors.toList());
    }
}
