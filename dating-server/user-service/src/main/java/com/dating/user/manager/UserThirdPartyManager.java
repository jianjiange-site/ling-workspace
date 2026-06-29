package com.dating.user.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.user.entity.UserThirdPartyRegistration;
import com.dating.user.mapper.UserThirdPartyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserThirdPartyManager {

    private final UserThirdPartyMapper mapper;

    /** 唯一 (platform, third_party_user_id)，只取有效绑定 */
    public UserThirdPartyRegistration findActive(int platform, String thirdPartyUserId) {
        return mapper.selectOne(
                new LambdaQueryWrapper<UserThirdPartyRegistration>()
                        .eq(UserThirdPartyRegistration::getPlatform, platform)
                        .eq(UserThirdPartyRegistration::getThirdPartyUserId, thirdPartyUserId)
                        .eq(UserThirdPartyRegistration::getStatus, 1));
    }

    public void insert(long userId, int platform, String thirdPartyUserId, String appName, String googleEmail) {
        UserThirdPartyRegistration e = new UserThirdPartyRegistration();
        e.setUserId(userId);
        e.setPlatform(platform);
        e.setThirdPartyUserId(thirdPartyUserId);
        e.setAppName(appName);
        e.setGoogleEmail(googleEmail);
        e.setStatus(1);
        mapper.insert(e);
    }
}
