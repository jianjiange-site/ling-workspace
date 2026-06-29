package com.dating.user.service;

import com.dating.user.vo.BanResultVO;

/** 封禁查询（design §5.7）。 */
public interface UserBanService {
    BanResultVO checkBan(long userId);
}
