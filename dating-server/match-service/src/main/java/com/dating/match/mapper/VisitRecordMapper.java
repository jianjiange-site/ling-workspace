package com.dating.match.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.match.entity.VisitRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface VisitRecordMapper extends BaseMapper<VisitRecord> {

    /** UPSERT：ON CONFLICT (from, to) 累加 visit_count + 更新 visited_at / source */
    int upsert(@Param("id") Long id,
               @Param("fromUserId") Long fromUserId,
               @Param("toUserId") Long toUserId,
               @Param("fromUserType") Integer fromUserType,
               @Param("source") Integer source);
}
