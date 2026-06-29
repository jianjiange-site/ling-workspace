package com.dating.user.service.impl;

import com.dating.user.constant.InterestType;
import com.dating.user.entity.UserInterest;
import com.dating.user.exception.BizException;
import com.dating.user.exception.ErrorCodes;
import com.dating.user.manager.UserInterestManager;
import com.dating.user.service.UserInterestService;
import com.dating.user.service.UserProfileService;
import com.dating.user.vo.InterestVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 兴趣标签全量替换（design §5.6）：service 层校验数量 → 事务内 DELETE+INSERT → 删缓存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserInterestServiceImpl implements UserInterestService {

    private final UserInterestManager interestManager;
    private final UserProfileService  profileService;

    @Value("${app.interest.max-image:9}")
    private int maxImage;

    @Value("${app.interest.max-text:50}")
    private int maxText;

    @Override
    public void replaceInterests(long userId, List<InterestVO> interests) {
        List<InterestVO> list = interests == null ? List.of() : interests;

        int imageCount = 0, textCount = 0;
        for (InterestVO vo : list) {
            if (!InterestType.isValid(vo.getType())) throw BizException.of(ErrorCodes.INTEREST_TYPE_INVALID);
            if (vo.getType() == InterestType.IMAGE) imageCount++;
            else textCount++;
        }
        if (imageCount > maxImage) throw BizException.of(ErrorCodes.INTEREST_IMAGE_EXCEEDED);
        if (textCount > maxText)   throw BizException.of(ErrorCodes.INTEREST_TEXT_EXCEEDED);

        List<UserInterest> entities = new ArrayList<>(list.size());
        for (InterestVO vo : list) {
            UserInterest e = new UserInterest();
            e.setUserId(userId);
            e.setType(vo.getType());
            e.setPicKey(vo.getType() == InterestType.IMAGE ? vo.getPicKey() : null);
            e.setText(vo.getType() == InterestType.TEXT ? vo.getText() : null);
            e.setSortOrder(vo.getSortOrder());
            entities.add(e);
        }

        interestManager.replaceAll(userId, entities);
        profileService.evictProfileCache(userId);
        log.info("Interests replaced userId={} count={}", userId, entities.size());
    }
}
