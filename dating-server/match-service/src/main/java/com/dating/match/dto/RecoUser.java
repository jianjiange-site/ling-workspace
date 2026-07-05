package com.dating.match.dto;

import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;

/**
 * 召回候选 / 用户自身画像（user-service listDhCandidates / nearbyUsers 返回字段，PRD §7.7）。
 */
@Data
@Builder
public class RecoUser {

    private long userId;

    /** 1=BH 2=DH */
    private int userType;

    /** 1=MALE 2=FEMALE */
    private int gender;

    private int age;

    /** 颜值分 0-100 */
    private int beautyScore;

    private String race;

    /** 注册时间（is_new_bh 排序键 / new_bh_bonus 用） */
    private OffsetDateTime createdAt;

    /** BH 才有 */
    private OffsetDateTime lastActiveAt;

    /** BH 才有；DH = -1 */
    private double distanceKm;
}
