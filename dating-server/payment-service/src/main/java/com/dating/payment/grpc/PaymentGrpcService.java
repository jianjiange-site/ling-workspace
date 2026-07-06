package com.dating.payment.grpc;

import com.dating.ling.proto.payment.*;
import com.dating.payment.constant.ErrorCode;
import com.dating.payment.exception.BizException;
import com.dating.payment.service.PaymentService;
import com.dating.payment.service.SubscriptionService;
import com.dating.payment.service.WithdrawService;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

/**
 * PaymentService gRPC 服务端（下单 / 校验 / 订阅 / 提现）。
 * 业务异常统一 gRPC 状态 OK + BaseResponse.code 非零返回。
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class PaymentGrpcService extends PaymentServiceGrpc.PaymentServiceImplBase {

    private final PaymentService      paymentService;
    private final SubscriptionService subscriptionService;
    private final WithdrawService     withdrawService;

    @Override
    public void createOrder(CreateOrderReq req, StreamObserver<CreateOrderResp> resp) {
        try {
            if (req.getChannel() == PaymentChannel.CHANNEL_UNSPECIFIED) {
                throw BizException.of(ErrorCode.PARAM_MISSING);
            }
            PaymentService.CreateResult r = paymentService.createOrder(
                    req.getUserId(), req.getProductId(), req.getChannel().name());
            reply(resp, CreateOrderResp.newBuilder()
                    .setBase(ok())
                    .setOrderId(r.getOrderId())
                    .setStatus(OrderStatus.PENDING)
                    .setExtOrderId(r.getExtOrderId())
                    .setCheckoutUrl(r.getCheckoutUrl())
                    .build());
        } catch (BizException e) {
            reply(resp, CreateOrderResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("createOrder error", e);
            reply(resp, CreateOrderResp.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void verifyPayment(VerifyPaymentReq req, StreamObserver<VerifyPaymentResp> resp) {
        try {
            String status = paymentService.verifyPayment(req.getUserId(), req.getOrderId());
            reply(resp, VerifyPaymentResp.newBuilder()
                    .setBase(ok())
                    .setStatus(toOrderStatus(status))
                    .build());
        } catch (BizException e) {
            reply(resp, VerifyPaymentResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("verifyPayment error", e);
            reply(resp, VerifyPaymentResp.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void getSubscription(GetSubscriptionReq req, StreamObserver<GetSubscriptionResp> resp) {
        try {
            SubscriptionService.SubscriptionView v = subscriptionService.getSubscription(req.getUserId());
            SubscriptionTier tier = SubscriptionTier.forNumber(v.getTier());
            reply(resp, GetSubscriptionResp.newBuilder()
                    .setBase(ok())
                    .setTier(tier == null ? SubscriptionTier.FREE : tier)
                    .setIsActive(v.isActive())
                    .setExpiresAtUnixMs(v.getExpiresAtMs())
                    .build());
        } catch (BizException e) {
            reply(resp, GetSubscriptionResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getSubscription error", e);
            reply(resp, GetSubscriptionResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── 提现（⏳ 待实现，返回 NOT_IMPLEMENTED）─────────────────

    @Override
    public void withdraw(WithdrawReq req, StreamObserver<WithdrawResp> resp) {
        try {
            String no = withdrawService.withdraw(
                    req.getUserId(), req.getAmount(), req.getChannel(), req.getChannelAccount());
            reply(resp, WithdrawResp.newBuilder().setBase(ok()).setWithdrawNo(no).build());
        } catch (BizException e) {
            reply(resp, WithdrawResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("withdraw error", e);
            reply(resp, WithdrawResp.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void getWithdrawHistory(GetWithdrawHistoryReq req, StreamObserver<GetWithdrawHistoryResp> resp) {
        try {
            withdrawService.getHistory(req.getUserId(), req.getPageSize(), req.getPageToken());
            reply(resp, GetWithdrawHistoryResp.newBuilder().setBase(ok()).build());
        } catch (BizException e) {
            reply(resp, GetWithdrawHistoryResp.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getWithdrawHistory error", e);
            reply(resp, GetWithdrawHistoryResp.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── helpers ───────────────────────────────────────────────

    private static OrderStatus toOrderStatus(String status) {
        return switch (status) {
            case "INIT"    -> OrderStatus.PENDING;
            case "PAID"    -> OrderStatus.PAID;
            case "GRANTED" -> OrderStatus.GRANTED;
            case "FAILED"  -> OrderStatus.FAILED;
            default        -> OrderStatus.ORDER_STATUS_UNSPECIFIED;
        };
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
