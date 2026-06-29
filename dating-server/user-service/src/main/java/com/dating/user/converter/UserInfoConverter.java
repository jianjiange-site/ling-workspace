package com.dating.user.converter;

import com.dating.user.dto.OnboardingCmd;
import com.dating.user.dto.UpdateProfileCmd;
import com.dating.user.entity.UserInfo;
import com.dating.user.vo.ProfileVO;
import org.mapstruct.Mapping;
import org.mapstruct.Mapper;

/**
 * entity ↔ VO / DTO（MapStruct，仅 POJO 侧；出参 proto 一律手写 builder，design §3）。
 * 命名差异收口：DB profession ↔ VO/proto occupation；DB preferred_location ↔ location。
 * birthday 字符串解析放 service（避免给 MapStruct 加 String↔LocalDate 隐式转换）。
 */
@Mapper(componentModel = "spring")
public interface UserInfoConverter {

    @Mapping(source = "id", target = "userId")
    @Mapping(source = "preferredLocation", target = "location")
    @Mapping(source = "profession", target = "occupation")
    @Mapping(source = "customAvatar", target = "avatar")
    @Mapping(target = "interests", ignore = true)
    ProfileVO toVo(UserInfo entity);

    /** UpdateProfile 动态 patch：仅映射 7 个标量；null 字段由 updateById 跳过 */
    @Mapping(source = "occupation", target = "profession")
    @Mapping(source = "location", target = "preferredLocation")
    UserInfo toUpdateEntity(UpdateProfileCmd cmd);

    /** Onboarding 全量：birthday / avatar / pending / id 在 service 层补 */
    @Mapping(source = "occupation", target = "profession")
    @Mapping(source = "location", target = "preferredLocation")
    @Mapping(target = "birthday", ignore = true)
    @Mapping(target = "customAvatar", ignore = true)
    UserInfo toOnboardingEntity(OnboardingCmd cmd);
}
