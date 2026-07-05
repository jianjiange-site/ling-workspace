package com.dating.match.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.match.entity.MatchRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MatchMapper extends BaseMapper<MatchRecord> {

    /**
     * INSERT ... ON CONFLICT (user_id_low, user_id_high) DO NOTHING。
     * 影响行数=0 表示该对已存在（上游召回过滤失效信号，调用方打 ERROR，见 PRD §5.3）。
     */
    int insertIgnoreConflict(@Param("id") Long id,
                             @Param("low") Long low,
                             @Param("high") Long high,
                             @Param("source") String source);
}
