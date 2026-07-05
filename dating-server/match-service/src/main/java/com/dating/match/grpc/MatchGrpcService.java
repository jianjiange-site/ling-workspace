package com.dating.match.grpc;

import com.dating.ling.proto.match.*;
import com.dating.ling.proto.user.Profile;
import com.dating.match.client.UserServiceClient;
import com.dating.match.constant.ErrorCode;
import com.dating.match.entity.MatchRecord;
import com.dating.match.exception.BizException;
import com.dating.match.manager.MatchManager;
import com.dating.match.service.*;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.List;
import java.util.Map;

/**
 * match-service gRPC 服务端实现，8 个 RPC（PRD §7.4）。
 * 只做参数组装 + 调 service 层，不含业务逻辑。
 * 业务异常统一 gRPC 状态 OK + BaseResponse.code 非零返回，不对 App 抛 gRPC error status。
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class MatchGrpcService extends MatchServiceGrpc.MatchServiceImplBase {

    private static final int MATCH_DEFAULT_PAGE = 20;
    private static final int MATCH_MAX_PAGE     = 50;

    private final FeedService       feedService;
    private final SwipeService      swipeService;
    private final QuotaService      quotaService;
    private final LikeVisitService  likeVisitService;
    private final MatchManager      matchManager;
    private final UserServiceClient userClient;

    // ── GetTodayFeed ──────────────────────────────────────────
    @Override
    public void getTodayFeed(GetTodayFeedReq req, StreamObserver<GetTodayFeedResp> resp) {
        try {
            FeedService.FeedResult result = feedService.getTodayFeed(req.getUserId(), req.getCount());
            reply(resp, GetTodayFeedResp.newBuilder()
                    .setBase(ok())
                    .addAllCards(result.getCards())
                    .setExhausted(result.isExhausted())
                    .build());
        } catch (BizException e) {
            reply(resp, GetTodayFeedResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getTodayFeed error", e);
            reply(resp, GetTodayFeedResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── Swipe ─────────────────────────────────────────────────
    @Override
    public void swipe(SwipeReq req, StreamObserver<SwipeResp> resp) {
        try {
            com.dating.match.constant.SwipeDirection direction = switch (req.getDirection()) {
                case LEFT -> com.dating.match.constant.SwipeDirection.LEFT;
                case RIGHT -> com.dating.match.constant.SwipeDirection.RIGHT;
                default -> throw BizException.of(ErrorCode.INVALID_DIRECTION);
            };
            SwipeService.SwipeResult result =
                    swipeService.swipe(req.getUserId(), req.getTargetUserId(), direction);
            reply(resp, SwipeResp.newBuilder().setBase(ok()).setMatchId(result.getMatchId()).build());
        } catch (BizException e) {
            reply(resp, SwipeResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("swipe error", e);
            reply(resp, SwipeResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── SuperHi ───────────────────────────────────────────────
    @Override
    public void superHi(SuperHiReq req, StreamObserver<SuperHiResp> resp) {
        try {
            SwipeService.SwipeResult result =
                    swipeService.superHi(req.getUserId(), req.getTargetUserId());
            reply(resp, SuperHiResp.newBuilder()
                    .setBase(ok())
                    .setMatchId(result.getMatchId())
                    .setCoinsUsed(result.getCoinsUsed())
                    .build());
        } catch (BizException e) {
            reply(resp, SuperHiResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("superHi error", e);
            reply(resp, SuperHiResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── ListMatches ───────────────────────────────────────────
    @Override
    public void listMatches(ListMatchesReq req, StreamObserver<ListMatchesResp> resp) {
        try {
            int pageSize = req.getPageSize() <= 0 ? MATCH_DEFAULT_PAGE
                    : Math.min(req.getPageSize(), MATCH_MAX_PAGE);
            int offset = parseOffset(req.getPageToken());

            List<MatchRecord> records = matchManager.pageByUser(req.getUserId(), offset, pageSize);
            List<Long> partnerIds = records.stream()
                    .map(m -> partnerOf(m, req.getUserId())).toList();
            Map<Long, Profile> profiles = userClient.batchGetProfile(partnerIds);

            ListMatchesResp.Builder b = ListMatchesResp.newBuilder().setBase(ok());
            for (MatchRecord m : records) {
                long partnerId = partnerOf(m, req.getUserId());
                Profile p = profiles.get(partnerId);
                MatchVO.Builder vo = MatchVO.newBuilder()
                        .setMatchId(m.getId())
                        .setPartnerUserId(partnerId)
                        .setMatchedAtUnixMs(m.getMatchedAt().toInstant().toEpochMilli())
                        .setSource(m.getSource());
                if (p != null) {
                    vo.setPartnerNickname(p.getNickname());
                    if (!p.getAvatar().getOriginalKey().isEmpty()) {
                        vo.addPartnerPhotoKeys(p.getAvatar().getOriginalKey());
                    }
                }
                b.addMatches(vo.build());
            }
            b.setNextPageToken(records.size() < pageSize ? "" : String.valueOf(offset + records.size()));
            reply(resp, b.build());
        } catch (BizException e) {
            reply(resp, ListMatchesResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("listMatches error", e);
            reply(resp, ListMatchesResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── GetQuota ──────────────────────────────────────────────
    @Override
    public void getQuota(GetQuotaReq req, StreamObserver<GetQuotaResp> resp) {
        try {
            QuotaService.QuotaSnapshot s = quotaService.snapshot(req.getUserId());
            reply(resp, GetQuotaResp.newBuilder()
                    .setBase(ok())
                    .setDailyRightSwipeLimit(s.getTier().getRightSwipeLimit())
                    .setDailyRightSwipeUsed(s.getRightSwipeUsed())
                    .setDailyCardLimit(s.getTier().getCardLimit())
                    .setDailyCardUsed(s.getCardsUsed())
                    .setDailySuperHiLimit(s.getTier().getSuperHiLimit())
                    .setDailySuperHiUsed(s.getSuperHiUsed())
                    .setSuperHiCoinPrice(s.getSuperHiCoinPrice())
                    .setSubscriptionTier(s.getTier().name())
                    .build());
        } catch (BizException e) {
            reply(resp, GetQuotaResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getQuota error", e);
            reply(resp, GetQuotaResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── ListLikesOfMe ─────────────────────────────────────────
    @Override
    public void listLikesOfMe(ListLikesOfMeReq req, StreamObserver<ListLikesOfMeResp> resp) {
        try {
            LikeVisitService.Page<LikeVO> page =
                    likeVisitService.listLikesOfMe(req.getUserId(), req.getPageSize(), req.getPageToken());
            reply(resp, ListLikesOfMeResp.newBuilder()
                    .setBase(ok())
                    .addAllLikes(page.getItems())
                    .setNextPageToken(page.getNextPageToken())
                    .build());
        } catch (BizException e) {
            reply(resp, ListLikesOfMeResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("listLikesOfMe error", e);
            reply(resp, ListLikesOfMeResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── ListVisitsOfMe ────────────────────────────────────────
    @Override
    public void listVisitsOfMe(ListVisitsOfMeReq req, StreamObserver<ListVisitsOfMeResp> resp) {
        try {
            LikeVisitService.Page<VisitVO> page =
                    likeVisitService.listVisitsOfMe(req.getUserId(), req.getPageSize(), req.getPageToken());
            reply(resp, ListVisitsOfMeResp.newBuilder()
                    .setBase(ok())
                    .addAllVisits(page.getItems())
                    .setNextPageToken(page.getNextPageToken())
                    .build());
        } catch (BizException e) {
            reply(resp, ListVisitsOfMeResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("listVisitsOfMe error", e);
            reply(resp, ListVisitsOfMeResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── RecordVisit ───────────────────────────────────────────
    @Override
    public void recordVisit(RecordVisitReq req, StreamObserver<RecordVisitResp> resp) {
        try {
            likeVisitService.recordVisit(req.getViewerUserId(), req.getTargetUserId());
        } catch (Exception e) {
            // 异步落库失败不阻塞：ok 仅表示已收（PRD §6.5）
            log.warn("recordVisit error", e);
        }
        reply(resp, RecordVisitResp.newBuilder().setOk(true).build());
    }

    // ── helpers ───────────────────────────────────────────────

    private static long partnerOf(MatchRecord m, long userId) {
        return m.getUserIdLow() == userId ? m.getUserIdHigh() : m.getUserIdLow();
    }

    private static int parseOffset(String token) {
        if (token == null || token.isBlank()) return 0;
        try {
            return Math.max(0, Integer.parseInt(token));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static <T> void reply(StreamObserver<T> observer, T message) {
        observer.onNext(message);
        observer.onCompleted();
    }

    private static BaseResponse ok() {
        return BaseResponse.newBuilder().setCode(0).setMessage("success").build();
    }

    private static BaseResponse err(BizException e) {
        return BaseResponse.newBuilder().setCode(e.getCode()).setMessage(e.getMessage()).build();
    }

    private static BaseResponse internalErr() {
        return BaseResponse.newBuilder()
                .setCode(ErrorCode.INTERNAL_ERROR.getCode())
                .setMessage(ErrorCode.INTERNAL_ERROR.getMessage())
                .build();
    }
}
