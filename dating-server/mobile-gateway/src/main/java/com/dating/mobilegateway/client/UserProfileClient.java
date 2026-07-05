package com.dating.mobilegateway.client;

import com.dating.ling.proto.user.*;
import com.dating.mobilegateway.config.BffProperties;
import com.dating.mobilegateway.converter.ProtoReqBuilder;
import com.dating.mobilegateway.dto.UpdateProfileReq;
import lombok.RequiredArgsConstructor;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * user-service 资料 gRPC 客户端封装（design §4 / §5.2）。
 * 返回 proto Profile，VO 转换交给 converter（UserProfileConverter，proto→VO 用 MapStruct）。
 */
@Component
@RequiredArgsConstructor
public class UserProfileClient {

    @GrpcClient("user-service")
    private UserProfileServiceGrpc.UserProfileServiceBlockingStub stub;

    private final BffProperties bffProps;

    /** 读单用户资料，返回 proto Profile */
    public Profile getProfile(long userId) {
        GetProfileResponse resp = UpstreamGrpc.call("user.getProfile",
                () -> deadline().getProfile(ProtoReqBuilder.getProfile(userId)));
        UpstreamGrpc.ensureOk(resp.getBase());
        return resp.getProfile();
    }

    /** 编辑资料（仅 7 个标量，wrapper 区分未传/传空，design §5.2） */
    public void updateProfile(UpdateProfileReq req) {
        BaseOnlyResponse resp = UpstreamGrpc.call("user.updateProfile",
                () -> deadline().updateProfile(ProtoReqBuilder.updateProfile(req)));
        UpstreamGrpc.ensureOk(resp.getBase());
    }

    private UserProfileServiceGrpc.UserProfileServiceBlockingStub deadline() {
        return stub.withDeadlineAfter(bffProps.getRpcTimeoutMs(), TimeUnit.MILLISECONDS);
    }
}
