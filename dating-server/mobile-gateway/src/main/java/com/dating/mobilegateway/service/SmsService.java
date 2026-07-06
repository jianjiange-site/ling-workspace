package com.dating.mobilegateway.service;

import com.dating.mobilegateway.config.SmsProperties;
import com.dating.mobilegateway.constant.GatewayCacheKey;
import com.dating.mobilegateway.exception.BizException;
import com.dating.mobilegateway.exception.ErrorCodes;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;

/**
 * 短信验证码下发 / 校验（design §5.1）。验证码存 Redis（前缀 gateway:，带 TTL）。
 * 真实短信通道是外部 SDK（红线外部能力），此处 TODO 接入；dev 下仅记日志。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsService {

    private final StringRedisTemplate redis;
    private final SmsProperties props;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** 下发验证码：节流 + 生成 + 存 Redis + 投递（dev 仅日志） */
    public void sendCode(String phoneE164) {
        String throttleKey = GatewayCacheKey.smsThrottle(phoneE164);
        Boolean first = redis.opsForValue().setIfAbsent(
                throttleKey, "1", Duration.ofSeconds(props.getSendIntervalSeconds()));
        if (!Boolean.TRUE.equals(first)) {
            throw BizException.of(ErrorCodes.SMS_SEND_TOO_FREQUENT);
        }

        // enabled：随机验证码 + 真实短信通道；关闭：固定 mockCode（dev / 联调）
        String code = props.isEnabled() ? randomCode(props.getCodeLength()) : props.getMockCode();
        redis.opsForValue().set(
                GatewayCacheKey.smsCode(phoneE164), code, Duration.ofMinutes(props.getCodeTtlMinutes()));

        if (props.isEnabled()) {
            // TODO 接入真实短信通道（外部 SDK，凭据走 Nacos / 环境变量，红线 5）
            log.info("sms code sent via real channel, phone={}", phoneE164);
        } else {
            log.info("[dev] sms mock code for {} = {}", phoneE164, code);
        }
    }

    /** 校验验证码：不存在/过期 → SMS_CODE_EXPIRED；不匹配 → SMS_CODE_INVALID；通过即删（一次性） */
    public void verifyCode(String phoneE164, String inputCode) {
        String key = GatewayCacheKey.smsCode(phoneE164);
        String saved = redis.opsForValue().get(key);
        if (saved == null) {
            throw BizException.of(ErrorCodes.SMS_CODE_EXPIRED);
        }
        if (!saved.equals(inputCode)) {
            throw BizException.of(ErrorCodes.SMS_CODE_INVALID);
        }
        redis.delete(key);
    }

    private static String randomCode(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            sb.append(RANDOM.nextInt(10));
        }
        return sb.toString();
    }
}
