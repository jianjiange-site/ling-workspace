package com.dating.match.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Map;

/**
 * 用户右划偏好画像（PRD §4.2.1）。
 * 样本数 < 10 时回退 D0 prior（用户自身画像），fromPrior = true。
 */
@Data
@Builder
public class UserPreference {

    private double ageMean;
    private double ageStd;
    private double beautyMean;
    private double beautyStd;

    /** 各人种占比，如 {Asian: 0.4, White: 0.5, Latino: 0.1} */
    private Map<String, Double> raceDist;

    /** right-swiped DH / right-swiped (DH + BH)；L2 个性化偏移用 */
    private double dhBhRatio;

    /** 右划样本数（< 10 时 L2 偏移退化为 0） */
    private int sampleCount;

    /** true = 由用户自身画像构造的 prior（D0 / 样本不足回退） */
    private boolean fromPrior;
}
