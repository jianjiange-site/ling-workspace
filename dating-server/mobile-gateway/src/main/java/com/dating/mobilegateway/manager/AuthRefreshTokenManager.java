package com.dating.mobilegateway.manager;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dating.mobilegateway.constant.AuthConstants;
import com.dating.mobilegateway.entity.AuthRefreshToken;
import com.dating.mobilegateway.mapper.AuthRefreshTokenMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * refresh token 数据访问编排（design §5.1：opaque token hash 存储 + 轮换 + 撤销）。
 */
@Component
@RequiredArgsConstructor
public class AuthRefreshTokenManager {

    private final AuthRefreshTokenMapper mapper;

    public void insert(long userId, String deviceId, String tokenHash, OffsetDateTime expiredAt) {
        AuthRefreshToken e = new AuthRefreshToken();
        e.setUserId(userId);
        e.setDeviceId(deviceId);
        e.setTokenHash(tokenHash);
        e.setStatus(AuthConstants.REFRESH_ACTIVE);
        e.setExpiredAt(expiredAt);
        mapper.insert(e);
    }

    public AuthRefreshToken findByHash(String tokenHash) {
        return mapper.selectOne(new LambdaQueryWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getTokenHash, tokenHash));
    }

    /** 轮换：把旧 token 标记为 used（仅当当前 active，CAS 防并发重复轮换） */
    public boolean markUsed(long id) {
        return mapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getId, id)
                .eq(AuthRefreshToken::getStatus, AuthConstants.REFRESH_ACTIVE)
                .set(AuthRefreshToken::getStatus, AuthConstants.REFRESH_USED)) > 0;
    }

    /** 强制登出：撤销该用户全部仍 active 的 refresh token（design §5.1） */
    public int revokeAllActive(long userId) {
        return mapper.update(null, new LambdaUpdateWrapper<AuthRefreshToken>()
                .eq(AuthRefreshToken::getUserId, userId)
                .eq(AuthRefreshToken::getStatus, AuthConstants.REFRESH_ACTIVE)
                .set(AuthRefreshToken::getStatus, AuthConstants.REFRESH_REVOKED));
    }
}
