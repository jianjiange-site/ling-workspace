package com.dating.user.service;

import com.dating.user.dto.ResolveResult;

/** 身份解析（design §5.3）。三套显式入口，不混合多键优先级。 */
public interface UserIdentityService {

    ResolveResult resolveOrCreateByPhone(String phoneE164, String appName);

    ResolveResult resolveOrCreateByThirdParty(int platform, String thirdPartyUserId, String appName, String googleEmail);

    ResolveResult resolveOrCreateByDevice(String deviceId, int platform, String appName);
}
