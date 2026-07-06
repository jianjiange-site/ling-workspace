package com.dating.payment.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 支付订单。order_id 业务订单号唯一（防重）。
 * 状态机 INIT → PAID → GRANTED（幂等锚点）/ FAILED。
 */
@Data
@TableName("payment_orders")
public class PaymentOrder {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    /** 业务订单号 P<ms><rand> */
    private String orderId;

    private String productId;

    /** 金额（元） */
    private BigDecimal amount;

    private String currency;

    /** APPLE_IAP / GOOGLE_BILLING / PAYPAL / STRIPE */
    private String paymentChannel;

    /** INIT / PAID / GRANTED / FAILED */
    private String status;

    private String refundStatus;

    private BigDecimal refundedAmount;

    /** 第三方交易号（PayPal order id） */
    private String extTransactionId;

    private String notifyStatus;

    private Integer notifyCount;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
