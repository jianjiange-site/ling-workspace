package com.dating.match.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.match.entity.MatchRecord;
import com.dating.match.mapper.MatchMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class MatchManager {

    private final MatchMapper mapper;

    /** ON CONFLICT DO NOTHING；影响行数=0 表示该对已存在 */
    public boolean insertIgnoreConflict(long id, long low, long high, String source) {
        return mapper.insertIgnoreConflict(id, low, high, source) > 0;
    }

    public MatchRecord selectByPair(long low, long high) {
        return mapper.selectOne(new LambdaQueryWrapper<MatchRecord>()
                .eq(MatchRecord::getUserIdLow, low)
                .eq(MatchRecord::getUserIdHigh, high));
    }

    /** 我的 match 分页（matched_at DESC，offset 分页） */
    public List<MatchRecord> pageByUser(long userId, int offset, int limit) {
        return mapper.selectList(new LambdaQueryWrapper<MatchRecord>()
                .and(w -> w.eq(MatchRecord::getUserIdLow, userId)
                        .or().eq(MatchRecord::getUserIdHigh, userId))
                .orderByDesc(MatchRecord::getMatchedAt)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }

    /** 已与该用户配对的所有对端 user_id（DH 计划 exclude 用） */
    public List<Long> partnerIds(long userId) {
        return mapper.selectList(new LambdaQueryWrapper<MatchRecord>()
                        .and(w -> w.eq(MatchRecord::getUserIdLow, userId)
                                .or().eq(MatchRecord::getUserIdHigh, userId)))
                .stream()
                .map(m -> m.getUserIdLow() == userId ? m.getUserIdHigh() : m.getUserIdLow())
                .collect(Collectors.toList());
    }
}
