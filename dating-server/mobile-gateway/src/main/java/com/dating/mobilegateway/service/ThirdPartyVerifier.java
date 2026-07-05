package com.dating.mobilegateway.service;

import com.dating.ling.proto.user.ThirdPartyPlatform;

/**
 * 三方登录凭证校验（design §5.1）。
 * 网关向对应平台（Google / Apple / Facebook）校验 token，提取已验证的三方用户 id，
 * 再交给 user-service.ResolveOrCreateByThirdParty（proto 注释：third_party_user_id「已由网关校验」）。
 *
 * 调用第三方校验端点是「对外 HTTP」，不属于服务间互调（红线 3 仅禁内部 HTTP）。
 */
public interface ThirdPartyVerifier {

    /** 校验通过返回三方身份；失败抛 BizException(THIRD_PARTY_TOKEN_INVALID) */
    ThirdPartyIdentity verify(ThirdPartyPlatform platform, String thirdPartyToken);

    /** 校验后的三方身份 */
    record ThirdPartyIdentity(String thirdPartyUserId, String email) {}
}
