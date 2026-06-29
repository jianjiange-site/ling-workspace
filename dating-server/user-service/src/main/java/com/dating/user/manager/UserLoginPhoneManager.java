package com.dating.user.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.user.entity.UserLoginPhone;
import com.dating.user.mapper.UserLoginPhoneMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class UserLoginPhoneManager {

    private final UserLoginPhoneMapper mapper;

    public UserLoginPhone findByPhoneAndApp(String phoneE164, String appName) {
        return mapper.selectOne(
                new LambdaQueryWrapper<UserLoginPhone>()
                        .eq(UserLoginPhone::getPhoneE164, phoneE164)
                        .eq(UserLoginPhone::getAppName, appName));
    }

    public void insert(long userId, String phoneE164, String appName, OffsetDateTime verifiedAt) {
        UserLoginPhone e = new UserLoginPhone();
        e.setUserId(userId);
        e.setPhoneE164(phoneE164);
        e.setAppName(appName);
        e.setVerifiedAt(verifiedAt);
        mapper.insert(e);
    }
}
