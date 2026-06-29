package com.dating.user.grpc;

import com.dating.ling.proto.user.*;
import com.dating.user.converter.GenderMapping;
import com.dating.user.converter.RegulationStatusMapping;
import com.dating.user.dto.OnboardingCmd;
import com.dating.user.dto.UpdateProfileCmd;
import com.dating.user.entity.CustomAvatar;
import com.dating.user.exception.BizException;
import com.dating.user.exception.ErrorCodes;
import com.dating.user.interceptor.UserContext;
import com.dating.user.service.UserAvatarService;
import com.dating.user.service.UserInterestService;
import com.dating.user.service.UserProfileService;
import com.dating.user.vo.InterestVO;
import com.dating.user.vo.PresignResultVO;
import com.dating.user.vo.ProfileVO;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.devh.boot.grpc.server.service.GrpcService;

import java.util.ArrayList;
import java.util.List;

/**
 * 资料 + 兴趣 + 头像 gRPC 服务端（design §4）。
 * 读类（GetProfile/BatchGetProfile）目标 userId 走请求体；
 * 写类（Update/Onboarding/ReplaceInterests/Avatar）操作对象 = 调用方 x-user-id（UserContext.callerUserId）。
 * 出参 proto 一律手写 builder（design §3）。
 */
@Slf4j
@GrpcService
@RequiredArgsConstructor
public class UserProfileGrpcImpl extends UserProfileServiceGrpc.UserProfileServiceImplBase {

    private final UserProfileService  profileService;
    private final UserInterestService interestService;
    private final UserAvatarService   avatarService;

    @Override
    public void getProfile(GetProfileRequest req, StreamObserver<GetProfileResponse> resp) {
        try {
            ProfileVO vo = profileService.getProfile(req.getUserId());
            reply(resp, GetProfileResponse.newBuilder().setBase(ok()).setProfile(toProto(vo)).build());
        } catch (BizException e) {
            reply(resp, GetProfileResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("getProfile error", e);
            reply(resp, GetProfileResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void batchGetProfile(BatchGetProfileRequest req, StreamObserver<BatchGetProfileResponse> resp) {
        try {
            List<ProfileVO> list = profileService.batchGetProfile(req.getUserIdsList());
            BatchGetProfileResponse.Builder b = BatchGetProfileResponse.newBuilder().setBase(ok());
            list.forEach(vo -> b.addProfiles(toProto(vo)));
            reply(resp, b.build());
        } catch (BizException e) {
            reply(resp, BatchGetProfileResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("batchGetProfile error", e);
            reply(resp, BatchGetProfileResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void updateProfile(UpdateProfileRequest req, StreamObserver<BaseOnlyResponse> resp) {
        try {
            long userId = requireCaller();
            UpdateProfileCmd cmd = new UpdateProfileCmd();
            if (req.hasNickname())   cmd.setNickname(req.getNickname().getValue());
            if (req.hasAge())        cmd.setAge(req.getAge().getValue());
            if (req.hasLocation())   cmd.setLocation(req.getLocation().getValue());
            if (req.hasBio())        cmd.setBio(req.getBio().getValue());
            if (req.hasOccupation()) cmd.setOccupation(req.getOccupation().getValue());
            if (req.hasEducation())  cmd.setEducation(req.getEducation().getValue());
            if (req.hasHeight())     cmd.setHeight(req.getHeight().getValue());
            profileService.updateProfile(userId, cmd);
            reply(resp, baseOnlyOk());
        } catch (BizException e) {
            reply(resp, baseOnly(err(e)));
        } catch (Exception e) {
            log.error("updateProfile error", e);
            reply(resp, baseOnly(internalErr()));
        }
    }

    @Override
    public void upsertOnboarding(UpsertOnboardingRequest req, StreamObserver<BaseOnlyResponse> resp) {
        try {
            long userId = requireCaller();
            OnboardingCmd cmd = new OnboardingCmd();
            cmd.setNickname(emptyToNull(req.getNickname()));
            cmd.setGender(req.getGender());
            cmd.setBirthday(emptyToNull(req.getBirthday()));
            cmd.setAge(req.getAge());
            cmd.setLocation(emptyToNull(req.getLocation()));
            cmd.setBio(emptyToNull(req.getBio()));
            cmd.setOccupation(emptyToNull(req.getOccupation()));
            cmd.setEducation(emptyToNull(req.getEducation()));
            cmd.setHeight(req.getHeight());
            if (req.hasAvatar()) {
                Avatar a = req.getAvatar();
                cmd.setAvatar(new CustomAvatar(a.getOriginalKey(), a.getMinKey(), a.getMidKey()));
            }
            profileService.upsertOnboarding(userId, cmd);
            reply(resp, baseOnlyOk());
        } catch (BizException e) {
            reply(resp, baseOnly(err(e)));
        } catch (Exception e) {
            log.error("upsertOnboarding error", e);
            reply(resp, baseOnly(internalErr()));
        }
    }

    @Override
    public void replaceUserInterests(ReplaceUserInterestsRequest req, StreamObserver<BaseOnlyResponse> resp) {
        try {
            long userId = requireCaller();
            List<InterestVO> interests = new ArrayList<>();
            for (UserInterest it : req.getInterestsList()) {
                interests.add(new InterestVO(it.getTypeValue(), it.getPicKey(), it.getText(), it.getSortOrder()));
            }
            interestService.replaceInterests(userId, interests);
            reply(resp, baseOnlyOk());
        } catch (BizException e) {
            reply(resp, baseOnly(err(e)));
        } catch (Exception e) {
            log.error("replaceUserInterests error", e);
            reply(resp, baseOnly(internalErr()));
        }
    }

    @Override
    public void presignAvatarUpload(PresignAvatarUploadRequest req, StreamObserver<PresignAvatarUploadResponse> resp) {
        try {
            long userId = requireCaller();
            PresignResultVO r = avatarService.presign(userId, req.getExt());
            reply(resp, PresignAvatarUploadResponse.newBuilder()
                    .setBase(ok()).setPresignedUrl(r.getPresignedUrl()).setObjectKey(r.getObjectKey()).build());
        } catch (BizException e) {
            reply(resp, PresignAvatarUploadResponse.newBuilder().setBase(err(e)).build());
        } catch (Exception e) {
            log.error("presignAvatarUpload error", e);
            reply(resp, PresignAvatarUploadResponse.newBuilder().setBase(internalErr()).build());
        }
    }

    @Override
    public void confirmAvatarUpload(ConfirmAvatarUploadRequest req, StreamObserver<BaseOnlyResponse> resp) {
        try {
            long userId = requireCaller();
            avatarService.confirm(userId, req.getObjectKey());
            reply(resp, baseOnlyOk());
        } catch (BizException e) {
            reply(resp, baseOnly(err(e)));
        } catch (Exception e) {
            log.error("confirmAvatarUpload error", e);
            reply(resp, baseOnly(internalErr()));
        }
    }

    // ── proto 构建 ──

    private static Profile toProto(ProfileVO vo) {
        Profile.Builder b = Profile.newBuilder()
                .setUserId(vo.getUserId() == null ? 0L : vo.getUserId())
                .setPending(Boolean.TRUE.equals(vo.getPending()))
                .setNickname(nz(vo.getNickname()))
                .setGender(GenderMapping.dbToProto(vo.getGender()))
                .setAge(vo.getAge() == null ? 0 : vo.getAge())
                .setBirthday(vo.getBirthday() == null ? "" : vo.getBirthday().toString())
                .setLocation(nz(vo.getLocation()))
                .setBio(nz(vo.getBio()))
                .setOccupation(nz(vo.getOccupation()))
                .setEducation(nz(vo.getEducation()))
                .setHeight(vo.getHeight() == null ? 0 : vo.getHeight())
                .setPhoneNumber(nz(vo.getPhoneNumber()))
                .setEmail(nz(vo.getEmail()))
                .setRegulationStatus(RegulationStatusMapping.dbToProto(vo.getRegulationStatus()))
                .setLastOpenAt(vo.getLastOpenAt() == null ? 0L : vo.getLastOpenAt().toEpochSecond());

        if (vo.getAvatar() != null) {
            b.setAvatar(Avatar.newBuilder()
                    .setOriginalKey(nz(vo.getAvatar().getOriginalKey()))
                    .setMinKey(nz(vo.getAvatar().getMinKey()))
                    .setMidKey(nz(vo.getAvatar().getMidKey()))
                    .build());
        }
        if (vo.getInterests() != null) {
            for (InterestVO it : vo.getInterests()) {
                b.addInterests(UserInterest.newBuilder()
                        .setTypeValue(it.getType())
                        .setPicKey(nz(it.getPicKey()))
                        .setText(nz(it.getText()))
                        .setSortOrder(it.getSortOrder())
                        .build());
            }
        }
        return b.build();
    }

    // ── helpers ──

    private static long requireCaller() {
        Long id = UserContext.callerUserId();
        if (id == null) throw BizException.of(ErrorCodes.UNAUTHENTICATED);
        return id;
    }

    private static <T> void reply(StreamObserver<T> obs, T value) {
        obs.onNext(value);
        obs.onCompleted();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s;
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

    private static BaseOnlyResponse baseOnlyOk() {
        return baseOnly(ok());
    }

    private static BaseOnlyResponse baseOnly(BaseResponse base) {
        return BaseOnlyResponse.newBuilder().setBase(base).build();
    }
}
