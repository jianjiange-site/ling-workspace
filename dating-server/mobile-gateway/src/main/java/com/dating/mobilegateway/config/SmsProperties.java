package com.dating.mobilegateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 短信验证码配置（design §5.1）。验证码存 Redis，TTL / 节流可被 Nacos Config 覆盖。
 */
@Data
@Component
@ConfigurationProperties(prefix = "gateway.sms")
public class SmsProperties {

    /**
     * 是否走真实短信通道。
     * true：生成随机验证码并调用真实短信 SDK（当前未接入，保留 TODO）；
     * false（默认）：不外呼，固定下发 {@link #mockCode}，方便 dev / 联调。
     */
    private boolean enabled = false;

    /** 关闭真实通道时下发的固定验证码 */
    private String mockCode = "123456";

    /** 验证码有效期（分钟） */
    private int codeTtlMinutes = 5;

    /** 验证码位数 */
    private int codeLength = 6;

    /** 同号下发节流（秒） */
    private int sendIntervalSeconds = 60;
}
