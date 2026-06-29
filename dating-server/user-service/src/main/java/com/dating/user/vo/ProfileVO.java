package com.dating.user.vo;

import com.dating.user.entity.CustomAvatar;
import lombok.Data;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 用户资料出参（GetProfile / BatchGetProfile）。
 * occupation 对齐前端（DB 列 profession，映射在 UserInfoConverter）。
 * regulationStatus 保留 DB 取值，grpc 层经 RegulationStatusMapping 转 proto。
 */
@Data
public class ProfileVO {
    private Long userId;
    private Boolean pending;
    private String nickname;
    private Integer gender;
    private Integer age;
    private LocalDate birthday;
    private String location;
    private String bio;
    private String occupation;
    private String education;
    private Integer height;
    private String phoneNumber;
    private String email;
    private Integer regulationStatus;
    private CustomAvatar avatar;
    private List<InterestVO> interests;
    private OffsetDateTime lastOpenAt;
}
