package com.dating.payment.paypal;

import com.dating.payment.config.PaypalProperties;
import com.dating.payment.constant.ErrorCode;
import com.dating.payment.exception.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * PayPal REST 执行器（设计文档 §5），封装所有 PayPal 交互，与编排/持久化解耦。
 *
 * - 可降级：凭据为空时 configured()=false，不阻塞启动；真正调用才抛 IllegalStateException。
 * - 鉴权：每次调用前用 client_credentials 换 access token。
 * - 只用 JDK HttpClient + Jackson，不新增中间件（红线 8）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaypalExecutor {

    private final PaypalProperties props;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /** createOrder 返回：第三方 order id + approval 跳转链接。 */
    @Value
    public static class CreateResult {
        String extOrderId;
        String checkoutUrl;
    }

    /** 下单：调 /v2/checkout/orders（intent=CAPTURE），custom_id 带内部 orderId。 */
    public CreateResult createOrder(String orderId, String amountValue, String currency) {
        requireConfigured();
        String body = """
                {
                  "intent": "CAPTURE",
                  "purchase_units": [{
                    "custom_id": "%s",
                    "amount": { "currency_code": "%s", "value": "%s" }
                  }],
                  "application_context": {
                    "return_url": "%s",
                    "cancel_url": "%s"
                  }
                }""".formatted(orderId, currency, amountValue, props.getReturnUrl(), props.getCancelUrl());
        try {
            JsonNode json = post("/v2/checkout/orders", body, accessToken(), ErrorCode.PAYPAL_CREATE_FAILED);
            String extOrderId = json.path("id").asText();
            String approve = "";
            for (JsonNode link : json.path("links")) {
                if ("approve".equals(link.path("rel").asText())) {
                    approve = link.path("href").asText();
                    break;
                }
            }
            if (extOrderId.isEmpty()) throw BizException.of(ErrorCode.PAYPAL_CREATE_FAILED);
            return new CreateResult(extOrderId, approve);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("paypal createOrder error orderId={}", orderId, e);
            throw BizException.of(ErrorCode.PAYPAL_CREATE_FAILED);
        }
    }

    /**
     * 主动 capture 收款。
     * @return true 收款成功（含 ORDER_ALREADY_CAPTURED 幂等成功）
     */
    public boolean captureOrder(String extOrderId) {
        requireConfigured();
        try {
            JsonNode json = post("/v2/checkout/orders/" + extOrderId + "/capture", "{}",
                    accessToken(), ErrorCode.PAYPAL_CAPTURE_FAILED);
            String status = json.path("status").asText();
            if ("COMPLETED".equals(status)) return true;
            // webhook 已先 capture 的幂等场景
            String issue = json.path("details").path(0).path("issue").asText();
            if ("ORDER_ALREADY_CAPTURED".equals(issue)) return true;
            log.warn("paypal capture not completed extOrderId={} status={} issue={}", extOrderId, status, issue);
            return false;
        } catch (Exception e) {
            log.error("paypal captureOrder error extOrderId={}", extOrderId, e);
            throw BizException.of(ErrorCode.PAYPAL_CAPTURE_FAILED);
        }
    }

    // ── 内部 ──────────────────────────────────────────────────

    private String accessToken() throws Exception {
        String basic = Base64.getEncoder().encodeToString(
                (props.getClientId() + ":" + props.getClientSecret()).getBytes(StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create(props.baseUrl() + "/v1/oauth2/token"))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials"))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() / 100 != 2) {
            log.error("paypal token failed status={} body={}", resp.statusCode(), resp.body());
            throw BizException.of(ErrorCode.PAYPAL_CREATE_FAILED);
        }
        return mapper.readTree(resp.body()).path("access_token").asText();
    }

    private JsonNode post(String path, String body, String token, ErrorCode onFail) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(props.baseUrl() + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .timeout(Duration.ofSeconds(10))
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonNode json = mapper.readTree(resp.body().isBlank() ? "{}" : resp.body());
        // 2xx 正常返回；capture 的 422 ORDER_ALREADY_CAPTURED 也回 body 交上层判定
        if (resp.statusCode() / 100 != 2 && resp.statusCode() != 422) {
            log.error("paypal {} failed status={} body={}", path, resp.statusCode(), resp.body());
            throw BizException.of(onFail);
        }
        return json;
    }

    private void requireConfigured() {
        if (!props.configured()) {
            throw new IllegalStateException("PayPal 未配置凭据（PAYPAL_CLIENT_ID/SECRET 为空）");
        }
    }
}
