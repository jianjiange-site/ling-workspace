package com.dating.user.dto;

import com.dating.user.entity.CustomAvatar;
import lombok.Data;

/**
 * UpsertOnboarding 一次性全量写入入参（design §5.2）。
 * gender / birthday 等定后不可改字段的唯一写入入口。
 */
@Data
public class OnboardingCmd {
    private String  nickname;
    private Integer gender;
    private String  birthday;   // yyyy-MM-dd
    private Integer age;
    private String  location;
    private String  bio;
    private String  occupation;
    private String  education;
    private Integer height;
    private CustomAvatar avatar; // 默认头像，可空
}
