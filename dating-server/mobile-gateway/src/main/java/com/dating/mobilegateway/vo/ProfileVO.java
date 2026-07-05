package com.dating.mobilegateway.vo;

import lombok.Data;

import java.util.List;

/**
 * 用户资料出参（design §5.2：proto Profile → VO，禁止 proto 直返前端）。
 * 字段命名对前端友好；object_key 字段保持 *Key 语义，App 自拼 CDN URL。
 */
@Data
public class ProfileVO {

    private long userId;
    private boolean pending;
    private String nickname;
    /** 0 未知 / 1 男 / 2 女 */
    private int gender;
    private int age;
    private String birthday;
    private String location;
    private String bio;
    private String occupation;
    private String education;
    private int height;
    private String phoneNumber;
    private String email;
    /** RegulationStatus proto 取值 */
    private int regulationStatus;
    private AvatarVO avatar;
    private List<InterestVO> interests;
    /** 最近活跃时间，epoch seconds（UTC） */
    private long lastOpenAt;
}
