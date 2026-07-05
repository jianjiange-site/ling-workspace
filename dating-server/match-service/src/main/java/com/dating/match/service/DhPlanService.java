package com.dating.match.service;

import com.dating.match.client.UserServiceClient;
import com.dating.match.config.MatchProperties;
import com.dating.match.config.SnowflakeIdGenerator;
import com.dating.match.constant.DhTaskConst;
import com.dating.match.dto.RecoUser;
import com.dating.match.entity.DhInteractionTask;
import com.dating.match.manager.DhInteractionTaskManager;
import com.dating.match.manager.LikeRecordManager;
import com.dating.match.manager.MatchManager;
import com.dating.match.manager.VisitRecordManager;
import com.dating.match.recommend.CandidateRecaller;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * DH 模拟互动计划生成（Online / Offline generator 共用，PRD §6.3.1-d / §6.3.2-d / §6.4）。
 * 为单个 BH 用户生成 rand(min,max) 条 dh_interaction_task：
 * 60%/40% VISIT/LIKE，execute_time 在窗口内均匀随机分布（防密集穿帮）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DhPlanService {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final UserServiceClient        userClient;
    private final CandidateRecaller        recaller;
    private final LikeRecordManager        likeRecordManager;
    private final VisitRecordManager       visitRecordManager;
    private final MatchManager             matchManager;
    private final DhInteractionTaskManager taskManager;
    private final MatchProperties          props;
    private final SnowflakeIdGenerator     idGen;

    /**
     * @param scene DhTaskConst.SCENE_ONLINE / SCENE_OFFLINE
     * @return 生成任务数（0 = DH 池为空 / 24h 上限已满，跳过不报错）
     */
    public int generateFor(long userId, int scene) {
        MatchProperties.DhPlan plan = props.getDhPlan();
        boolean online = scene == DhTaskConst.SCENE_ONLINE;
        int count = ThreadLocalRandom.current().nextInt(
                online ? plan.getOnlineCountMin() : plan.getOfflineCountMin(),
                (online ? plan.getOnlineCountMax() : plan.getOfflineCountMax()) + 1);

        // 24h 真实感上限：达限减少本轮生成数 / 跳过（PRD §6.4）
        long likeRemain  = plan.getDailyDhLikeCap()  - likeRecordManager.countDhLikesIn24h(userId);
        long visitRemain = plan.getDailyDhVisitCap() - visitRecordManager.countDhVisitsIn24h(userId);
        if (likeRemain <= 0 && visitRemain <= 0) {
            return 0;
        }

        RecoUser self = userClient.getRecoProfile(userId);
        if (self == null) {
            return 0;
        }

        // exclude = 已 like / 已 visit / 已 match 的所有对端（PRD §6.4 三路 UNION）
        Set<Long> exclude = new HashSet<>();
        exclude.addAll(likeRecordManager.fromUserIds(userId));
        exclude.addAll(visitRecordManager.fromUserIds(userId));
        exclude.addAll(matchManager.partnerIds(userId));
        exclude.add(userId);

        // D0 渐进扩范围 L0~L2 任一层即可（复用 DH 池召回，绝不一次塞 30 个）
        List<RecoUser> dhs = recaller.recallDhPool(self, exclude);
        if (dhs.isEmpty()) {
            log.info("DH plan skipped, dh pool empty: userId={}", userId);
            return 0;
        }
        count = Math.min(count, dhs.size());

        int windowMin = online ? plan.getOnlineExecuteWindowMin() : plan.getOfflineExecuteWindowMin();
        int source = online ? 2 : 3;   // InteractionSource.DH_PLAN_ONLINE / DH_PLAN_OFFLINE
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        List<DhInteractionTask> tasks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            boolean visit = ThreadLocalRandom.current().nextDouble() < plan.getVisitRatio();
            if (visit && visitRemain <= 0) visit = false;
            if (!visit && likeRemain <= 0) visit = true;
            if (visit) visitRemain--; else likeRemain--;
            if (visitRemain < 0 || likeRemain < 0) break;

            DhInteractionTask task = new DhInteractionTask();
            task.setId(idGen.nextId());
            task.setFromUserId(dhs.get(i).getUserId());
            task.setToUserId(userId);
            task.setAction(visit ? DhTaskConst.ACTION_VISIT : DhTaskConst.ACTION_LIKE);
            task.setScene(scene);
            // execute_time 均匀随机分布在 [now, now + window]，模拟真人节奏
            task.setExecuteTime(now.plusSeconds(
                    ThreadLocalRandom.current().nextLong(windowMin * 60L + 1)));
            if (!visit) {
                task.setLikeContent(pickLikeContent(self.getGender()));
            }
            tasks.add(task);
        }
        if (!tasks.isEmpty()) {
            taskManager.insertBatch(tasks);
        }
        return tasks.size();
    }

    /** 从 Nacos 文案模板池按目标性别筛后随机抽（PRD §6.3.1-d） */
    private String pickLikeContent(int targetGender) {
        try {
            List<LikeTemplate> templates = MAPPER.readValue(
                    props.getDhPlan().getLikeContentTemplates(), new TypeReference<>() {});
            List<LikeTemplate> fit = templates.stream()
                    .filter(t -> t.getGenderPref() == 0 || t.getGenderPref() == targetGender)
                    .toList();
            if (fit.isEmpty()) {
                return null;
            }
            return fit.get(ThreadLocalRandom.current().nextInt(fit.size())).getContent();
        } catch (Exception e) {
            log.warn("like_content_templates parse failed, fallback null", e);
            return null;
        }
    }

    @Data
    public static class LikeTemplate {
        private String content;
        /** 0=不限 1=男 2=女（接收方性别） */
        private int genderPref;
    }
}
