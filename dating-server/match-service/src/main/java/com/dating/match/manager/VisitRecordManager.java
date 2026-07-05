package com.dating.match.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.match.constant.UserType;
import com.dating.match.entity.VisitRecord;
import com.dating.match.mapper.VisitRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class VisitRecordManager {

    private final VisitRecordMapper mapper;

    public void upsert(long id, long fromUserId, long toUserId, int fromUserType, int source) {
        mapper.upsert(id, fromUserId, toUserId, fromUserType, source);
    }

    /** Visits of me 分页（visited_at DESC） */
    public List<VisitRecord> pageByToUser(long toUserId, int offset, int limit) {
        return mapper.selectList(new LambdaQueryWrapper<VisitRecord>()
                .eq(VisitRecord::getToUserId, toUserId)
                .orderByDesc(VisitRecord::getVisitedAt)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }

    /** 24h 内 DH visit 计数（真实感上限，PRD §6.4） */
    public long countDhVisitsIn24h(long toUserId) {
        return mapper.selectCount(new LambdaQueryWrapper<VisitRecord>()
                .eq(VisitRecord::getToUserId, toUserId)
                .eq(VisitRecord::getFromUserType, UserType.DH.getCode())
                .ge(VisitRecord::getVisitedAt, OffsetDateTime.now(ZoneOffset.UTC).minusHours(24)));
    }

    /** 已 visit 过该用户的所有 from_user_id（DH 计划 exclude 用） */
    public List<Long> fromUserIds(long toUserId) {
        return mapper.selectList(new LambdaQueryWrapper<VisitRecord>()
                        .select(VisitRecord::getFromUserId)
                        .eq(VisitRecord::getToUserId, toUserId))
                .stream().map(VisitRecord::getFromUserId).collect(Collectors.toList());
    }
}
