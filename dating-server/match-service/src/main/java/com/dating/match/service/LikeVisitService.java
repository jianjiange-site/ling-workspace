package com.dating.match.service;

import com.dating.ling.proto.match.LikeVO;
import com.dating.ling.proto.match.VisitVO;
import com.dating.ling.proto.user.Profile;
import com.dating.match.client.UserServiceClient;
import com.dating.match.config.SnowflakeIdGenerator;
import com.dating.match.constant.ErrorCode;
import com.dating.match.constant.InteractionSource;
import com.dating.match.constant.UserType;
import com.dating.match.entity.LikeRecord;
import com.dating.match.entity.VisitRecord;
import com.dating.match.exception.BizException;
import com.dating.match.manager.LikeRecordManager;
import com.dating.match.manager.VisitRecordManager;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Likes of me / Visits of me / RecordVisit（PRD §6.5）。
 * 对外屏蔽 BH/DH：VO 不下发 from_user_type / source。
 */
@Slf4j
@Service
public class LikeVisitService {

    private static final int MAX_PAGE_SIZE     = 50;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final LikeRecordManager      likeRecordManager;
    private final VisitRecordManager     visitRecordManager;
    private final UserServiceClient      userClient;
    private final SnowflakeIdGenerator   idGen;
    private final ThreadPoolTaskExecutor visitExecutor;

    public LikeVisitService(LikeRecordManager likeRecordManager,
                            VisitRecordManager visitRecordManager,
                            UserServiceClient userClient,
                            SnowflakeIdGenerator idGen,
                            @Qualifier("visitExecutor") ThreadPoolTaskExecutor visitExecutor) {
        this.likeRecordManager = likeRecordManager;
        this.visitRecordManager = visitRecordManager;
        this.userClient = userClient;
        this.idGen = idGen;
        this.visitExecutor = visitExecutor;
    }

    public Page<LikeVO> listLikesOfMe(long userId, int pageSize, String pageToken) {
        int size = normalizeSize(pageSize);
        int offset = parseToken(pageToken);
        List<LikeRecord> records = likeRecordManager.pageByToUser(userId, offset, size);

        Map<Long, Profile> profiles = userClient.batchGetProfile(
                records.stream().map(LikeRecord::getFromUserId).toList());
        List<LikeVO> vos = new ArrayList<>(records.size());
        for (LikeRecord r : records) {
            Profile p = profiles.get(r.getFromUserId());
            if (p == null) continue;
            LikeVO.Builder vo = LikeVO.newBuilder()
                    .setFromUserId(r.getFromUserId())
                    .setNickname(p.getNickname())
                    .setAge(p.getAge())
                    .setLikedAtUnixMs(r.getLikedAt().toInstant().toEpochMilli())
                    .setLikeContent(r.getLikeContent() == null ? "" : r.getLikeContent());
            if (!p.getAvatar().getOriginalKey().isEmpty()) {
                vo.addPhotoKeys(p.getAvatar().getOriginalKey());
            }
            vos.add(vo.build());
        }
        return new Page<>(vos, nextToken(offset, records.size(), size));
    }

    public Page<VisitVO> listVisitsOfMe(long userId, int pageSize, String pageToken) {
        int size = normalizeSize(pageSize);
        int offset = parseToken(pageToken);
        List<VisitRecord> records = visitRecordManager.pageByToUser(userId, offset, size);

        Map<Long, Profile> profiles = userClient.batchGetProfile(
                records.stream().map(VisitRecord::getFromUserId).toList());
        List<VisitVO> vos = new ArrayList<>(records.size());
        for (VisitRecord r : records) {
            Profile p = profiles.get(r.getFromUserId());
            if (p == null) continue;
            VisitVO.Builder vo = VisitVO.newBuilder()
                    .setFromUserId(r.getFromUserId())
                    .setNickname(p.getNickname())
                    .setAge(p.getAge())
                    .setVisitedAtUnixMs(r.getVisitedAt().toInstant().toEpochMilli())
                    .setVisitCount(r.getVisitCount());
            if (!p.getAvatar().getOriginalKey().isEmpty()) {
                vo.addPhotoKeys(p.getAvatar().getOriginalKey());
            }
            vos.add(vo.build());
        }
        return new Page<>(vos, nextToken(offset, records.size(), size));
    }

    /**
     * 上报主页访问：自访问短路；异步 UPSERT，失败仅 WARN 不阻塞调用方（PRD §6.5）。
     * DH 不主动调（mobile-gateway 按 user_type 拦截），此处按 BH 落库。
     */
    public void recordVisit(long viewerUserId, long targetUserId) {
        if (viewerUserId == targetUserId || viewerUserId <= 0 || targetUserId <= 0) {
            return;
        }
        visitExecutor.execute(() -> {
            try {
                visitRecordManager.upsert(idGen.nextId(), viewerUserId, targetUserId,
                        UserType.BH.getCode(), InteractionSource.PROFILE_VIEW);
            } catch (Exception e) {
                log.warn("recordVisit failed: viewer={} target={}", viewerUserId, targetUserId, e);
            }
        });
    }

    private static int normalizeSize(int pageSize) {
        if (pageSize > MAX_PAGE_SIZE) {
            throw BizException.of(ErrorCode.PAGE_SIZE_EXCEEDED);
        }
        return pageSize <= 0 ? DEFAULT_PAGE_SIZE : pageSize;
    }

    private static int parseToken(String pageToken) {
        if (pageToken == null || pageToken.isBlank()) return 0;
        try {
            return Math.max(0, Integer.parseInt(pageToken));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String nextToken(int offset, int fetched, int pageSize) {
        return fetched < pageSize ? "" : String.valueOf(offset + fetched);
    }

    @Value
    public static class Page<T> {
        List<T> items;
        String nextPageToken;
    }
}
