package com.dating.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dating.payment.constant.ErrorCode;
import com.dating.payment.entity.PaymentOrder;
import com.dating.payment.exception.BizException;
import com.dating.payment.mapper.PaymentOrderMapper;
import com.dating.payment.paypal.PaypalExecutor;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 支付编排（设计文档 §4）：下单 → 拉起第三方 → 校验/capture 确认 → 发奖。
 * 当前仅 PAYPAL 通道打通；其它通道 CHANNEL_NOT_SUPPORTED。
 * 幂等核心：订单状态机 + status==GRANTED 锚点，保证奖励只发一次。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    static final String CHANNEL_PAYPAL = "PAYPAL";

    static final String STATUS_INIT    = "INIT";
    static final String STATUS_PAID    = "PAID";
    static final String STATUS_GRANTED = "GRANTED";
    static final String STATUS_FAILED  = "FAILED";

    private final PaymentOrderMapper    orderMapper;
    private final PaypalExecutor        paypal;
    private final InfoService           infoService;
    private final CoinService           coinService;
    private final SubscriptionService   subscriptionService;

    // ── 下单 ──────────────────────────────────────────────────

    public CreateResult createOrder(long userId, String productId, String channel) {
        InfoService.ProductDef def = infoService.find(productId);
        if (def == null) throw BizException.of(ErrorCode.PRODUCT_NOT_FOUND);
        if (!CHANNEL_PAYPAL.equals(channel)) throw BizException.of(ErrorCode.CHANNEL_NOT_SUPPORTED);

        String orderId  = genOrderId();
        BigDecimal amount = BigDecimal.valueOf(def.priceCents()).movePointLeft(2); // 分 → 元
        String currency = "USD";

        PaypalExecutor.CreateResult pp = paypal.createOrder(orderId, amount.toPlainString(), currency);

        if (userId > 0) {
            PaymentOrder order = new PaymentOrder();
            order.setUserId(userId);
            order.setOrderId(orderId);
            order.setProductId(productId);
            order.setAmount(amount);
            order.setCurrency(currency);
            order.setPaymentChannel(CHANNEL_PAYPAL);
            order.setStatus(STATUS_INIT);
            order.setRefundStatus("NONE");
            order.setRefundedAmount(BigDecimal.ZERO);
            order.setExtTransactionId(pp.getExtOrderId());
            order.setNotifyStatus("NONE");
            order.setNotifyCount(0);
            orderMapper.insert(order);
        }
        return new CreateResult(orderId, pp.getExtOrderId(), pp.getCheckoutUrl());
    }

    // ── 主动校验 / capture ─────────────────────────────────────

    public String verifyPayment(long userId, String orderId) {
        PaymentOrder order = findByOrderId(orderId);
        if (order == null) throw BizException.of(ErrorCode.ORDER_NOT_FOUND);
        if (STATUS_GRANTED.equals(order.getStatus())) return STATUS_GRANTED;

        if (CHANNEL_PAYPAL.equals(order.getPaymentChannel())
                && order.getExtTransactionId() != null && !order.getExtTransactionId().isBlank()) {
            boolean ok = paypal.captureOrder(order.getExtTransactionId());
            if (ok) {
                advanceStatusToPaid(order);
                grantReward(order.getOrderId(), "PayPal");
                return STATUS_GRANTED;
            }
            markFailed(order);
            return STATUS_FAILED;
        }
        throw BizException.of(ErrorCode.CHANNEL_NOT_SUPPORTED);
    }

    // ── 发奖（幂等核心，设计文档 §4.3）────────────────────────

    /** INIT → PAID → GRANTED；status==GRANTED 直接跳过（幂等闸）。 */
    public void grantReward(String orderId, String channelLabel) {
        PaymentOrder order = findByOrderId(orderId);
        if (order == null || STATUS_GRANTED.equals(order.getStatus())) return;

        InfoService.ProductDef def = infoService.find(order.getProductId());
        if (def == null) {
            log.error("grantReward missing product def orderId={} productId={}", orderId, order.getProductId());
            return;
        }
        if (def.subscription()) {
            subscriptionService.activateSubscription(
                    order.getUserId(), def.tier(), def.durationDays(), order.getPaymentChannel());
        }
        coinService.addPaidCoins(order.getUserId(), def.coins(),
                "pay:" + channelLabel + ":" + orderId);

        order.setStatus(STATUS_GRANTED);
        orderMapper.updateById(order);
        log.info("grantReward done orderId={} coins={} sub={}", orderId, def.coins(), def.subscription());
    }

    // ── helpers ───────────────────────────────────────────────

    private void advanceStatusToPaid(PaymentOrder order) {
        if (STATUS_INIT.equals(order.getStatus())) {
            order.setStatus(STATUS_PAID);
            orderMapper.updateById(order);
        }
    }

    private void markFailed(PaymentOrder order) {
        order.setStatus(STATUS_FAILED);
        orderMapper.updateById(order);
    }

    private PaymentOrder findByOrderId(String orderId) {
        return orderMapper.selectOne(new LambdaQueryWrapper<PaymentOrder>()
                .eq(PaymentOrder::getOrderId, orderId)
                .last("LIMIT 1"));
    }

    /** 内部订单号 = "P" + 毫秒时间戳 + 6 位随机。 */
    private static String genOrderId() {
        return "P" + System.currentTimeMillis() + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    @Value
    public static class CreateResult {
        String orderId;
        String extOrderId;
        String checkoutUrl;
    }
}
