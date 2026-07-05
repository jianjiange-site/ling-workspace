package com.dating.match.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.match.entity.DhInteractionTask;
import com.dating.match.mapper.DhInteractionTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Component
@RequiredArgsConstructor
public class DhInteractionTaskManager {

    private final DhInteractionTaskMapper mapper;

    public void insertBatch(List<DhInteractionTask> tasks) {
        tasks.forEach(mapper::insert);
    }

    /** generator 去重：该用户是否已有指定 scene 的未执行任务 */
    public boolean existsPending(long toUserId, int scene) {
        return mapper.selectCount(new LambdaQueryWrapper<DhInteractionTask>()
                .eq(DhInteractionTask::getToUserId, toUserId)
                .eq(DhInteractionTask::getScene, scene)
                .last("LIMIT 1")) > 0;
    }

    /** executor 扫描：到期任务，execute_time ASC */
    public List<DhInteractionTask> dueTasks(int limit) {
        return mapper.selectList(new LambdaQueryWrapper<DhInteractionTask>()
                .le(DhInteractionTask::getExecuteTime, OffsetDateTime.now(ZoneOffset.UTC))
                .orderByAsc(DhInteractionTask::getExecuteTime)
                .last("LIMIT " + limit));
    }

    /** 执行成功后硬删（短生命周期数据，无审计价值，PRD §6.3.3） */
    public void deleteById(long id) {
        mapper.deleteById(id);
    }

    /** 积压监控：到期超过 lagMinutes 分钟仍未执行的任务数 */
    public long countOverdue(int lagMinutes) {
        return mapper.selectCount(new LambdaQueryWrapper<DhInteractionTask>()
                .le(DhInteractionTask::getExecuteTime,
                        OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(lagMinutes)));
    }
}
