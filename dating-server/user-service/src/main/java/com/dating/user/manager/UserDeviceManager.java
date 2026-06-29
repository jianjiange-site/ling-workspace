package com.dating.user.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.user.entity.UserDeviceRegistration;
import com.dating.user.mapper.UserDeviceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserDeviceManager {

    private final UserDeviceMapper mapper;

    /** 唯一 (device_id, platform, app_name)，只取有效绑定 */
    public UserDeviceRegistration findActive(String deviceId, int platform, String appName) {
        return mapper.selectOne(
                new LambdaQueryWrapper<UserDeviceRegistration>()
                        .eq(UserDeviceRegistration::getDeviceId, deviceId)
                        .eq(UserDeviceRegistration::getPlatform, platform)
                        .eq(UserDeviceRegistration::getAppName, appName)
                        .eq(UserDeviceRegistration::getStatus, 1));
    }

    public void insert(long userId, String deviceId, int platform, String appName) {
        UserDeviceRegistration e = new UserDeviceRegistration();
        e.setUserId(userId);
        e.setDeviceId(deviceId);
        e.setPlatform(platform);
        e.setAppName(appName);
        e.setStatus(1);
        mapper.insert(e);
    }
}
