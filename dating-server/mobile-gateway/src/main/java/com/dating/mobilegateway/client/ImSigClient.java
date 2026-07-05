package com.dating.mobilegateway.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * IM 票据下发（design §5.1 登录流：登录时顺带向 im-service 取 UserSig 下发 App）。
 *
 * ⚠️ 占位：im-service 的 proto（im-proto）尚未在本仓库 / Nexus 落地，暂不接 gRPC stub。
 * 当前返回空票据——登录流将其作为「可降级 RPC」处理，失败/缺失不阻断登录（design §5.3）。
 * TODO im-proto 发布后：注入 @GrpcClient("im-service") stub，按 metadata 透传 userId 取 UserSig。
 * 红线 6：业务服务不直连腾讯云 IM，UserSig 统一经 im-service。
 */
@Slf4j
@Component
public class ImSigClient {

    public Optional<String> getUserSig(long userId) {
        // TODO 接 im-service gRPC：ImServiceGrpc...getUserSig(userId)
        log.debug("[stub] im UserSig not wired yet, userId={}", userId);
        return Optional.empty();
    }
}
