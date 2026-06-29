package com.dating.user.service;

import com.dating.user.dto.OnboardingCmd;
import com.dating.user.dto.UpdateProfileCmd;
import com.dating.user.vo.ProfileVO;

import java.util.List;

/** 资料读写（design §5.2 / §5.5）。 */
public interface UserProfileService {

    ProfileVO getProfile(long userId);

    List<ProfileVO> batchGetProfile(List<Long> userIds);

    void updateProfile(long userId, UpdateProfileCmd cmd);

    void upsertOnboarding(long userId, OnboardingCmd cmd);

    /** 写库后删缓存（cache-aside），供 Interest / Avatar 域调用 */
    void evictProfileCache(long userId);
}
