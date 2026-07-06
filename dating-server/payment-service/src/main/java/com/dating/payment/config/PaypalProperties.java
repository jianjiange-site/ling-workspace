package com.dating.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * PayPal 接入配置（application-dev.yml paypal.*）。
 * client-id / client-secret 为空 → 通道禁用（configured()=false），不阻塞启动。
 */
@Data
@Component
@ConfigurationProperties(prefix = "paypal")
public class PaypalProperties {

    /** sandbox / live */
    private String environment = "sandbox";
    private String clientId    = "";
    private String clientSecret = "";
    private String returnUrl   = "";
    private String cancelUrl   = "";

    /** 凭据齐备才算已配置；否则调用时抛 IllegalStateException（其它通道/启动不受影响）。 */
    public boolean configured() {
        return clientId != null && !clientId.isBlank()
                && clientSecret != null && !clientSecret.isBlank();
    }

    /** REST base url，按环境切换。 */
    public String baseUrl() {
        return "live".equalsIgnoreCase(environment)
                ? "https://api-m.paypal.com"
                : "https://api-m.sandbox.paypal.com";
    }
}
