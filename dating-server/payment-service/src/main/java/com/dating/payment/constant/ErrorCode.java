package com.dating.payment.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * payment-service 业务错误码（设计文档 §11）。
 * 沿用文档给定的码段：2001~2004 PayPal / 3001 金币 / 4001 参数 / 5xxx 系统。
 */
@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    OK(0, "success"),

    // 参数
    PARAM_MISSING(4001, "参数缺失"),
    SELF_ACTION_FORBIDDEN(4002, "非法操作"),

    // 金币
    INSUFFICIENT_COINS(3001, "金币不足"),

    // PayPal
    PAYPAL_CREATE_FAILED(2001, "PayPal 下单失败"),
    PAYPAL_CAPTURE_FAILED(2002, "PayPal 收款确认失败"),
    PAYPAL_VERIFY_FAILED(2003, "PayPal 验签失败"),
    PAYPAL_WEBHOOK_FAILED(2004, "PayPal 回调处理失败"),

    // 系统
    PRODUCT_NOT_FOUND(5001, "商品不存在"),
    ORDER_NOT_FOUND(5002, "订单不存在"),
    CHANNEL_NOT_SUPPORTED(5003, "该支付通道暂未实现"),
    CONCURRENT_UPDATE(5004, "操作太快，请稍后再试"),
    NOT_IMPLEMENTED(5005, "NOT_IMPLEMENTED"),

    INTERNAL_ERROR(5500, "内部错误");

    private final int    code;
    private final String message;
}
