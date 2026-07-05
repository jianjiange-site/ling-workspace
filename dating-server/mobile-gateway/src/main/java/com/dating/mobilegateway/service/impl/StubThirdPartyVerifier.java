package com.dating.mobilegateway.service.impl;

import com.dating.ling.proto.user.ThirdPartyPlatform;
import com.dating.mobilegateway.exception.BizException;
import com.dating.mobilegateway.exception.ErrorCodes;
import com.dating.mobilegateway.service.ThirdPartyVerifier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 三方校验占位实现（design §5.1）。
 *
 * ⚠️ 占位：dev 阶段不真实校验，直接把 token 当作已验证的三方 id 透传，方便联调。
 * TODO 生产前替换为真实校验：
 *   - Google：校验 id_token 签名 + aud + exp（tokeninfo / JWKS）
 *   - Apple ：校验 identity_token（Apple 公钥 JWKS）
 *   - Facebook：debug_token 接口
 * 各平台凭据走 Nacos / 环境变量，不入仓（红线 5）。
 */
@Slf4j
@Service
public class StubThirdPartyVerifier implements ThirdPartyVerifier {

    @Override
    public ThirdPartyIdentity verify(ThirdPartyPlatform platform, String thirdPartyToken) {
        if (platform == null || platform == ThirdPartyPlatform.PLATFORM_UNSPECIFIED
                || thirdPartyToken == null || thirdPartyToken.isBlank()) {
            throw BizException.of(ErrorCodes.THIRD_PARTY_TOKEN_INVALID);
        }
        log.warn("[stub] third-party verify bypassed platform={} —— 生产前必须替换为真实校验", platform);
        return new ThirdPartyIdentity(thirdPartyToken, null);
    }
}
