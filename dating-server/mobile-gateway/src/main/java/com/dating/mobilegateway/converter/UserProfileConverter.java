package com.dating.mobilegateway.converter;

import com.dating.ling.proto.user.Avatar;
import com.dating.ling.proto.user.Profile;
import com.dating.ling.proto.user.UserInterest;
import com.dating.mobilegateway.vo.AvatarVO;
import com.dating.mobilegateway.vo.InterestVO;
import com.dating.mobilegateway.vo.ProfileVO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 响应侧协议转换：proto Profile → VO（design §5.2）。
 * 只读 proto getter，MapStruct 自动生成；请求侧 proto builder 一律手写（ProtoReqBuilder）。
 *
 * 命名收口：proto repeated interests → getInterestsList()，显式映射到 VO.interests；
 * InterestType 枚举取 typeValue（int）落 VO.type。
 */
@Mapper(componentModel = "spring")
public interface UserProfileConverter {

    @Mapping(source = "interestsList", target = "interests")
    ProfileVO toVo(Profile profile);

    AvatarVO toAvatarVo(Avatar avatar);

    @Mapping(source = "typeValue", target = "type")
    InterestVO toInterestVo(UserInterest interest);
}
