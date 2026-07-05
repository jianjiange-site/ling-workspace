package com.dating.mobilegateway.client;

import com.dating.ling.proto.user.BaseResponse;
import com.dating.mobilegateway.exception.BizException;
import com.dating.mobilegateway.exception.ErrorCodes;
import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;

import java.util.function.Supplier;

/**
 * 下游 gRPC 调用统一收口（design §5.6）。
 *   - 传输层错误（StatusRuntimeException）→ UPSTREAM_UNAVAILABLE，业务层不接触 gRPC 类型；
 *   - 业务层错误（BaseResponse.code≠0）→ 透传下游 code/message（保留来源服务段位）。
 */
@Slf4j
public final class UpstreamGrpc {

    private UpstreamGrpc() {}

    /** 包裹一次 stub 调用，转换传输层异常 */
    public static <T> T call(String rpc, Supplier<T> stubCall) {
        try {
            return stubCall.get();
        } catch (StatusRuntimeException e) {
            log.error("upstream gRPC failed: {} status={}", rpc, e.getStatus(), e);
            throw BizException.of(ErrorCodes.UPSTREAM_UNAVAILABLE);
        }
    }

    /** 校验下游 BaseResponse；非 0 抛透传异常 */
    public static void ensureOk(BaseResponse base) {
        if (base.getCode() != ErrorCodes.OK.getCode()) {
            throw BizException.upstream(base.getCode(), base.getMessage());
        }
    }
}
