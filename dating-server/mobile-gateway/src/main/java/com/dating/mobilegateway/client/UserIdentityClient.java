package com.dating.mobilegateway.client;

import com.dating.ling.proto.user.*;
import com.dating.mobilegateway.config.BffProperties;
import com.dating.mobilegateway.converter.ProtoReqBuilder;
import lombok.RequiredArgsConstructor;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * user-service 身份解析 / 封禁 gRPC 客户端封装（design §4：一个下游一个 client）。
 * stub 经 Nacos NameResolver 寻址（discovery:///user-service），metadata 由全局拦截器透传。
 * controller/service 不直接碰 stub（design §4 调用方向）。
 */
@Component
@RequiredArgsConstructor
public class UserIdentityClient {

    @GrpcClient("user-service")
    private UserIdentityServiceGrpc.UserIdentityServiceBlockingStub stub;

    private final BffProperties bffProps;

    /** 解析结果：userId + 是否 placeholder（需走 onboarding） */
    public record ResolveResult(long userId, boolean pending) {}

    public ResolveResult resolveByPhone(String phoneE164, String appName) {
        ResolveByPhoneRequest req = ProtoReqBuilder.resolveByPhone(phoneE164, appName);
        ResolveResponse resp = UpstreamGrpc.call("user.resolveByPhone",
                () -> deadline().resolveOrCreateByPhone(req));
        UpstreamGrpc.ensureOk(resp.getBase());
        return new ResolveResult(resp.getUserId(), resp.getPending());
    }

    public ResolveResult resolveByThirdParty(
            ThirdPartyPlatform platform, String thirdPartyUserId, String appName, String googleEmail) {
        ResolveByThirdPartyRequest req =
                ProtoReqBuilder.resolveByThirdParty(platform, thirdPartyUserId, appName, googleEmail);
        ResolveResponse resp = UpstreamGrpc.call("user.resolveByThirdParty",
                () -> deadline().resolveOrCreateByThirdParty(req));
        UpstreamGrpc.ensureOk(resp.getBase());
        return new ResolveResult(resp.getUserId(), resp.getPending());
    }

    public ResolveResult resolveByDevice(String deviceId, DevicePlatform platform, String appName) {
        ResolveByDeviceRequest req = ProtoReqBuilder.resolveByDevice(deviceId, platform, appName);
        ResolveResponse resp = UpstreamGrpc.call("user.resolveByDevice",
                () -> deadline().resolveOrCreateByDevice(req));
        UpstreamGrpc.ensureOk(resp.getBase());
        return new ResolveResult(resp.getUserId(), resp.getPending());
    }

    /** 查封禁；返回 proto BanResult，由 AuthService 决定是否拒登（design §5.1） */
    public BanResult checkBan(long userId) {
        CheckBanResponse resp = UpstreamGrpc.call("user.checkBan",
                () -> deadline().checkBan(ProtoReqBuilder.checkBan(userId)));
        UpstreamGrpc.ensureOk(resp.getBase());
        return resp.getResult();
    }

    private UserIdentityServiceGrpc.UserIdentityServiceBlockingStub deadline() {
        return stub.withDeadlineAfter(bffProps.getRpcTimeoutMs(), TimeUnit.MILLISECONDS);
    }
}
