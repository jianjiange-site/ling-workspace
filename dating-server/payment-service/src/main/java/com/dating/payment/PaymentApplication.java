package com.dating.payment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * payment-service：充值下单 / 金币账户 / 订阅档位 / 提现。
 * 纯 gRPC 服务，HTTP 端口仅承载 Actuator。
 */
@SpringBootApplication
public class PaymentApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentApplication.class, args);
    }
}
