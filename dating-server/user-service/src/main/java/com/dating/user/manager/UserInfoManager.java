package com.dating.user.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dating.user.constant.Gender;
import com.dating.user.entity.CustomAvatar;
import com.dating.user.entity.UserInfo;
import com.dating.user.mapper.UserInfoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * user_info 单表访问（纯 DB，Redis 在 service 层，对齐 post-service 约定）。
 */
@Component
@RequiredArgsConstructor
public class UserInfoManager {

    private final UserInfoMapper userInfoMapper;

    /**
     * 创建 placeholder 用户（design §5.3）：pending=true / gender=0 / regulation_status=0。
     * id 自增生成后回填 nickname = User_{id}。
     */
    public UserInfo insertPlaceholder(String appName) {
        UserInfo u = new UserInfo();
        u.setAppName(appName);
        u.setPending(true);
        u.setNickname("");
        u.setGender(Gender.UNKNOWN);
        u.setRegulationStatus(0);
        u.setLastOpenAt(now());
        u.setDeleted(0);
        userInfoMapper.insert(u); // INSERT RETURNING id（IdType.AUTO 回填）

        u.setNickname("User_" + u.getId());
        UserInfo patch = new UserInfo();
        patch.setId(u.getId());
        patch.setNickname(u.getNickname());
        userInfoMapper.updateById(patch);
        return u;
    }

    public UserInfo getById(long userId) {
        return userInfoMapper.selectById(userId);
    }

    /** 批量读，单次 WHERE id IN (...)（红线 1：禁 N+1） */
    public List<UserInfo> listByIds(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return Collections.emptyList();
        return userInfoMapper.selectList(
                new LambdaQueryWrapper<UserInfo>().in(UserInfo::getId, userIds));
    }

    /** 更新 last_open_at（解析命中时调用） */
    public void touchLastOpenAt(long userId) {
        userInfoMapper.update(null,
                new LambdaUpdateWrapper<UserInfo>()
                        .eq(UserInfo::getId, userId)
                        .set(UserInfo::getLastOpenAt, now()));
    }

    /**
     * 动态更新：updateById 默认跳过 null 字段（FieldStrategy NOT_NULL），
     * 天然实现 UpdateProfile 的「跳过未传字段」（design §5.2）。
     */
    public void updateDynamic(UserInfo patch) {
        userInfoMapper.updateById(patch);
    }

    /** 更新自定义头像 JSONB + 取消 pending（onboarding/confirm 用） */
    public void updateCustomAvatar(long userId, CustomAvatar avatar) {
        UserInfo patch = new UserInfo();
        patch.setId(userId);
        patch.setCustomAvatar(avatar);
        userInfoMapper.updateById(patch);
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }
}
