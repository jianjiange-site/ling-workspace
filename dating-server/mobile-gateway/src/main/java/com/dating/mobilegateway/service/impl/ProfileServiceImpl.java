package com.dating.mobilegateway.service.impl;

import com.dating.ling.proto.user.Profile;
import com.dating.mobilegateway.client.UserProfileClient;
import com.dating.mobilegateway.converter.UserProfileConverter;
import com.dating.mobilegateway.dto.UpdateProfileReq;
import com.dating.mobilegateway.service.ProfileService;
import com.dating.mobilegateway.vo.ProfileVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 资料读写编排实现（design §5.2）。
 * 三段式：DTO →(ProtoReqBuilder)→ gRPC →(UserProfileConverter)→ VO；
 * proto message 不直返前端。
 */
@Service
@RequiredArgsConstructor
public class ProfileServiceImpl implements ProfileService {

    private final UserProfileClient    profileClient;
    private final UserProfileConverter converter;

    @Override
    public ProfileVO getProfile(long userId) {
        Profile profile = profileClient.getProfile(userId);
        return converter.toVo(profile);
    }

    @Override
    public void updateProfile(UpdateProfileReq req) {
        profileClient.updateProfile(req);
    }
}
