package com.dating.user.service;

import com.dating.user.vo.PresignResultVO;

/** 头像直传 presign / confirm（design §5.4）。 */
public interface UserAvatarService {

    PresignResultVO presign(long userId, String ext);

    void confirm(long userId, String objectKey);
}
