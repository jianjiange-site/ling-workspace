package com.dating.match.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * match.* 运营可调参数（Nacos 热刷新，@RefreshScope）。
 * 默认值与 docs/match-service-prd-tech.md §3.1 / §4 / §6.4 一致。
 */
@Data
@Component
@RefreshScope
@ConfigurationProperties(prefix = "match")
public class MatchProperties {

    private Quota quota = new Quota();
    private ColdStart coldStart = new ColdStart();
    private D1 d1 = new D1();
    private Score score = new Score();
    private DhPlan dhPlan = new DhPlan();

    @Data
    public static class Quota {
        /** Super Hi 金币价格 */
        private int superHiCoinPrice = 100;
    }

    @Data
    public static class ColdStart {
        /** D0 merge BH 比例（与 D1 完全独立） */
        private double bhRatio = 0.20;
        private Bh bh = new Bh();

        @Data
        public static class Bh {
            /** BH 池严格条件（单层，不放宽）：距离 / 年龄窗 / 颜值窗 / 活跃天数 */
            private int radiusKm = 100;
            private int ageWindow = 5;
            private int beautyWindow = 15;
            private int activeDays = 7;
        }
    }

    @Data
    public static class D1 {
        /** D1 merge BH 基础比例（L1 运营开关） */
        private double bhRatio = 0.40;
        /** L2 个性化偏移开关 */
        private boolean preferenceEnabled = true;
        /** L2 偏移上限 ± */
        private double preferenceOffset = 0.20;
        /** 队列容量（固定 240，与订阅档位无关） */
        private int queueSize = 240;
        /** BH 召回半径 */
        private int radiusKm = 200;
        /** BH 只召回 N 天内活跃 */
        private int activeDays = 7;
    }

    @Data
    public static class Score {
        /** 对方右划过我 加性 bonus（仅 BH） */
        private double mutualLikeBonus = 0.20;
        /** 新注册 BH 加性 bonus（仅 BH） */
        private double newBhBonus = 0.20;
        /** 新 BH 窗口天数 */
        private int newBhWindowDays = 3;
        /** base 权重：偏好相似度 / 颜值 / 距离衰减 / 活跃度 */
        private List<Double> bhWeights = List.of(0.45, 0.30, 0.15, 0.10);
        private List<Double> dhWeights = List.of(0.45, 0.30, 0.15, 0.10);
    }

    @Data
    public static class DhPlan {
        /** 单次 ONLINE 计划生成 DH 数范围 */
        private int onlineCountMin = 5;
        private int onlineCountMax = 10;
        /** 单次 OFFLINE 计划生成 DH 数范围 */
        private int offlineCountMin = 3;
        private int offlineCountMax = 6;
        /** ONLINE cooldown 秒数 */
        private long onlineCooldownSeconds = 7200;
        /** 离线满 N 秒才进 OFFLINE 池 */
        private long offlineThresholdSeconds = 1200;
        /** OFFLINE 最大回看秒数 */
        private long offlineLookbackSeconds = 10800;
        /** execute_time 均匀随机分布窗口（分钟） */
        private int onlineExecuteWindowMin = 30;
        private int offlineExecuteWindowMin = 30;
        /** VISIT 占比（其余为 LIKE） */
        private double visitRatio = 0.6;
        /** 单 BH 24h 内 DH like / visit 上限 */
        private int dailyDhLikeCap = 15;
        private int dailyDhVisitCap = 25;
        /** like 文案模板池 JSON：[{"content":"...","genderPref":1}]，genderPref 0=不限 */
        private String likeContentTemplates = "[]";
    }
}
