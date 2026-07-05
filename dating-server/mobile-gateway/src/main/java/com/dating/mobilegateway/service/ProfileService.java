package com.dating.mobilegateway.service;

import com.dating.mobilegateway.dto.UpdateProfileReq;
import com.dating.mobilegateway.vo.ProfileVO;

/**
 * 资料读写编排（design §5.2 协议转换示例：controller → service → client）。
 */
public interface ProfileService {

    /** 读指定用户资料（proto Profile → VO） */
    ProfileVO getProfile(long userId);

    /** 编辑当前登录用户资料（目标 userId 经 gRPC Metadata x-user-id 透传，proto 无此字段） */
    void updateProfile(UpdateProfileReq req);
}
