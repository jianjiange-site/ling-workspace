package com.dating.user.grpc;

import com.dating.ling.proto.user.*;
import com.dating.user.dto.ResolveResult;
import com.dating.user.exception.BizException;
import com.dating.user.exception.ErrorCodes;
import com.dating.user.service.UserBanService;
import com.dating.user.service.UserIdentityService;
import com.dating.user.vo.BanResultVO;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

/**
 * 身份解析 + 封禁 gRPC 服务端（design §4 grpc 层：只编排 service）。
 * 业务错误经 BaseResponse.code 返回，gRPC status 保持 OK（对齐 post-service）。
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class UserIdentityGrpcImpl extends UserIdentityServiceGrpc.UserIdentityServiceImplBase {

    private final UserIdentityService identityService;
    private final UserBanService      banService;

    @Override
    public void resolveOrCreateByPhone(ResolveByPhoneRequest req, StreamObserver<ResolveResponse> resp) {
        try {
            ResolveResult r = identityService.resolveOrCreateByPhone(req.getPhoneE164(), req.getAppName());
            reply(resp, resolveOk(r));
        } catch (BizException e) {
            reply(resp, ResolveResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("resolveOrCreateByPhone error", e);
            reply(resp, ResolveResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void resolveOrCreateByThirdParty(ResolveByThirdPartyRequest req, StreamObserver<ResolveResponse> resp) {
        try {
            ResolveResult r = identityService.resolveOrCreateByThirdParty(
                    req.getPlatformValue(), req.getThirdPartyUserId(), req.getAppName(), req.getGoogleEmail());
            reply(resp, resolveOk(r));
        } catch (BizException e) {
            reply(resp, ResolveResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("resolveOrCreateByThirdParty error", e);
            reply(resp, ResolveResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void resolveOrCreateByDevice(ResolveByDeviceRequest req, StreamObserver<ResolveResponse> resp) {
        try {
            ResolveResult r = identityService.resolveOrCreateByDevice(
                    req.getDeviceId(), req.getPlatformValue(), req.getAppName());
            reply(resp, resolveOk(r));
        } catch (BizException e) {
            reply(resp, ResolveResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("resolveOrCreateByDevice error", e);
            reply(resp, ResolveResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void checkBan(CheckBanRequest req, StreamObserver<CheckBanResponse> resp) {
        try {
            BanResultVO vo = banService.checkBan(req.getUserId());
            BanResult result = BanResult.newBuilder()
                    .setBanned(vo.isBanned())
                    .setReason(nz(vo.getReason()))
                    .setBannedAtMs(vo.getBannedAtMs())
                    .setMessage(nz(vo.getMessage()))
                    .build();
            reply(resp, CheckBanResponse.newBuilder().setBase(ok()).setResult(result).build());
        } catch (BizException e) {
            reply(resp, CheckBanResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("checkBan error", e);
            reply(resp, CheckBanResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    // ── helpers ──

    private static ResolveResponse resolveOk(ResolveResult r) {
        return ResolveResponse.newBuilder()
                .setBase(ok()).setUserId(r.getUserId()).setPending(r.isPending()).build();
    }

    private static <T> void reply(StreamObserver<T> obs, T value) {
        obs.onNext(value);
        obs.onCompleted();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static BaseResponse ok() {
        return BaseResponse.newBuilder()
                .setCode(ErrorCodes.OK.getCode()).setMessage(ErrorCodes.OK.getMessage()).build();
    }

    private static BaseResponse err(BizException e) {
        return BaseResponse.newBuilder().setCode(e.getCode()).setMessage(e.getMessage()).build();
    }

    private static BaseResponse internalErr() {
        return BaseResponse.newBuilder()
                .setCode(ErrorCodes.INTERNAL_ERROR.getCode()).setMessage(ErrorCodes.INTERNAL_ERROR.getMessage()).build();
    }
}
