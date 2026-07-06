package com.dating.payment.grpc;

import com.dating.ling.proto.payment.*;
import com.dating.payment.constant.ErrorCode;
import com.dating.payment.entity.CoinLedger;
import com.dating.payment.exception.BizException;
import com.dating.payment.service.CoinService;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.List;

/**
 * CoinService gRPC 服务端（金币四件套 + 扣币）。
 * 只做参数组装 + 调 service；业务异常统一 gRPC 状态 OK + BaseResponse.code 非零返回。
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class CoinGrpcService extends CoinServiceGrpc.CoinServiceImplBase {

    private static final int DEFAULT_PAGE = 20;
    private static final int MAX_PAGE     = 50;

    private final CoinService coinService;

    @Override
    public void getCoins(GetCoinsReq req, StreamObserver<GetCoinsResp> resp) {
        try {
            CoinService.Balance b = coinService.getCoins(req.getUserId());
            reply(resp, GetCoinsResp.newBuilder()
                    .setBase(ok())
                    .setBalance(b.total())
                    .setFreeBalance(b.getFree())
                    .setPaidBalance(b.getPaid())
                    .build());
        } catch (BizException e) {
            reply(resp, GetCoinsResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getCoins error", e);
            reply(resp, GetCoinsResp.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void getCoinLedger(GetCoinLedgerReq req, StreamObserver<GetCoinLedgerResp> resp) {
        try {
            int pageSize = req.getPageSize() <= 0 ? DEFAULT_PAGE : Math.min(req.getPageSize(), MAX_PAGE);
            int offset   = parseOffset(req.getPageToken());
            List<CoinLedger> rows = coinService.getLedger(req.getUserId(), pageSize, offset);

            GetCoinLedgerResp.Builder b = GetCoinLedgerResp.newBuilder().setBase(ok());
            for (CoinLedger l : rows) {
                b.addEntries(CoinEntry.newBuilder()
                        .setId(l.getId())
                        .setType(l.getType())
                        .setAmount(l.getAmount())
                        .setBalanceAfter(l.getBalanceAfter())
                        .setPaidAmount(l.getPaidAmount())
                        .setPaidBalanceAfter(l.getPaidBalanceAfter())
                        .setReason(l.getReason() == null ? "" : l.getReason())
                        .setCreatedAtUnixMs(l.getCreatedAt().toInstant().toEpochMilli())
                        .build());
            }
            b.setNextPageToken(rows.size() < pageSize ? "" : String.valueOf(offset + rows.size()));
            reply(resp, b.build());
        } catch (BizException e) {
            reply(resp, GetCoinLedgerResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getCoinLedger error", e);
            reply(resp, GetCoinLedgerResp.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void addCoins(AddCoinsReq req, StreamObserver<AddCoinsResp> resp) {
        addInternal(req, resp, false);
    }

    @Override
    public void addPaidCoins(AddCoinsReq req, StreamObserver<AddCoinsResp> resp) {
        addInternal(req, resp, true);
    }

    private void addInternal(AddCoinsReq req, StreamObserver<AddCoinsResp> resp, boolean paid) {
        try {
            long after = paid
                    ? coinService.addPaidCoins(req.getUserId(), req.getAmount(), req.getReason())
                    : coinService.addCoins(req.getUserId(), req.getAmount(), req.getReason());
            reply(resp, AddCoinsResp.newBuilder().setBase(ok()).setBalanceAfter(after).build());
        } catch (BizException e) {
            reply(resp, AddCoinsResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("addCoins error paid={}", paid, e);
            reply(resp, AddCoinsResp.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void consumeCoins(ConsumeCoinsReq req, StreamObserver<ConsumeCoinsResp> resp) {
        try {
            CoinService.ConsumeResult r = coinService.consumeCoins(
                    req.getUserId(), req.getAmount(), req.getReason(), req.getIdempotencyKey());
            reply(resp, ConsumeCoinsResp.newBuilder()
                    .setBase(ok())
                    .setBalanceAfter(r.getBalanceAfter())
                    .setFreeTaken(r.getFreeTaken())
                    .setPaidTaken(r.getPaidTaken())
                    .build());
        } catch (BizException e) {
            reply(resp, ConsumeCoinsResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("consumeCoins error", e);
            reply(resp, ConsumeCoinsResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── helpers ───────────────────────────────────────────────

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
