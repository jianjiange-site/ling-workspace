package com.dating.user.service;

import com.dating.user.vo.InterestVO;

import java.util.List;

/** 兴趣标签全量替换（design §5.6）。 */
public interface UserInterestService {
    void replaceInterests(long userId, List<InterestVO> interests);
}
