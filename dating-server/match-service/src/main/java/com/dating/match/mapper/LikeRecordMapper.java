package com.dating.match.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.match.entity.LikeRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface LikeRecordMapper extends BaseMapper<LikeRecord> {

    /** UPSERT：ON CONFLICT (from, to) 更新 liked_at / source / like_content（PRD §6.3.3） */
    int upsert(@Param("id") Long id,
               @Param("fromUserId") Long fromUserId,
               @Param("toUserId") Long toUserId,
               @Param("fromUserType") Integer fromUserType,
               @Param("source") Integer source,
               @Param("likeContent") String likeContent);

    /** match 成立时同事务清理双向 like_record（物理删除，关系已升级为 match） */
    int deleteBidirectional(@Param("low") Long low, @Param("high") Long high);
}
