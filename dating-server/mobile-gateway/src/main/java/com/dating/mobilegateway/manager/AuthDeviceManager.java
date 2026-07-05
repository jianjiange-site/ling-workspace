package com.dating.mobilegateway.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dating.mobilegateway.entity.AuthDevice;
import com.dating.mobilegateway.mapper.AuthDeviceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 设备指纹数据访问编排（design §4：manager 只做单表/单聚合，禁 controller/service 直调 mapper）。
 */
@Component
@RequiredArgsConstructor
public class AuthDeviceManager {

    private final AuthDeviceMapper mapper;

    /** 登录时 upsert：存在则更新 last_login_at，否则插入（唯一 user_id + device_id） */
    public void upsert(long userId, String deviceId, int platform, String appName) {
        AuthDevice exist = mapper.selectOne(new LambdaQueryWrapper<AuthDevice>()
                .eq(AuthDevice::getUserId, userId)
                .eq(AuthDevice::getDeviceId, deviceId));
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (exist == null) {
            AuthDevice e = new AuthDevice();
            e.setUserId(userId);
            e.setDeviceId(deviceId);
            e.setPlatform(platform);
            e.setAppName(appName);
            e.setLastLoginAt(now);
            mapper.insert(e);
        } else {
            mapper.update(null, new LambdaUpdateWrapper<AuthDevice>()
                    .eq(AuthDevice::getId, exist.getId())
                    .set(AuthDevice::getLastLoginAt, now)
                    .set(AuthDevice::getPlatform, platform)
                    .set(AuthDevice::getAppName, appName));
        }
    }
}
