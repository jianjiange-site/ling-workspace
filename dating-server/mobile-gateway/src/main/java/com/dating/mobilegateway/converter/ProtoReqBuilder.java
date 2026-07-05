package com.dating.mobilegateway.converter;

import com.dating.ling.proto.user.*;
import com.dating.mobilegateway.dto.UpdateProfileReq;
import com.google.protobuf.Int32Value;
import com.google.protobuf.StringValue;

/**
 * 请求侧协议转换：VO/DTO → proto request（design §5.2）。
 *
 * 一律手写 builder——MapStruct 不能 target protobuf builder，引第三方扩展会踩红线 6。
 * 响应侧 proto→VO 才用 MapStruct（见 {@link UserProfileConverter}）。
 */
public final class ProtoReqBuilder {

    private ProtoReqBuilder() {}

    // ── 身份解析（app_name 走请求体，x-* 走 Metadata，design §5.1） ──

    public static ResolveByPhoneRequest resolveByPhone(String phoneE164, String appName) {
        return ResolveByPhoneRequest.newBuilder()
                .setPhoneE164(nz(phoneE164))
                .setAppName(nz(appName))
                .build();
    }

    public static ResolveByThirdPartyRequest resolveByThirdParty(
            ThirdPartyPlatform platform, String thirdPartyUserId, String appName, String googleEmail) {
        ResolveByThirdPartyRequest.Builder b = ResolveByThirdPartyRequest.newBuilder()
                .setPlatform(platform)
                .setThirdPartyUserId(nz(thirdPartyUserId))
                .setAppName(nz(appName));
        if (googleEmail != null) {
            b.setGoogleEmail(googleEmail);
        }
        return b.build();
    }

    public static ResolveByDeviceRequest resolveByDevice(String deviceId, DevicePlatform platform, String appName) {
        return ResolveByDeviceRequest.newBuilder()
                .setDeviceId(nz(deviceId))
                .setPlatform(platform)
                .setAppName(nz(appName))
                .build();
    }

    public static CheckBanRequest checkBan(long userId) {
        return CheckBanRequest.newBuilder().setUserId(userId).build();
    }

    // ── 资料读取 / 编辑 ──

    public static GetProfileRequest getProfile(long userId) {
        return GetProfileRequest.newBuilder().setUserId(userId).build();
    }

    /** UpdateProfile：wrapper 类型区分「未传(跳过)」与「传空」，仅 set 非 null 字段 */
    public static UpdateProfileRequest updateProfile(UpdateProfileReq req) {
        UpdateProfileRequest.Builder b = UpdateProfileRequest.newBuilder();
        if (req.getNickname() != null)   b.setNickname(StringValue.of(req.getNickname()));
        if (req.getAge() != null)        b.setAge(Int32Value.of(req.getAge()));
        if (req.getLocation() != null)   b.setLocation(StringValue.of(req.getLocation()));
        if (req.getBio() != null)        b.setBio(StringValue.of(req.getBio()));
        if (req.getOccupation() != null) b.setOccupation(StringValue.of(req.getOccupation()));
        if (req.getEducation() != null)  b.setEducation(StringValue.of(req.getEducation()));
        if (req.getHeight() != null)     b.setHeight(Int32Value.of(req.getHeight()));
        return b.build();
    }

    // ── 枚举解析（App 传字符串 → proto 枚举，非法回落 UNSPECIFIED） ──

    public static DevicePlatform devicePlatform(String raw) {
        if (raw == null) return DevicePlatform.DEVICE_UNSPECIFIED;
        return switch (raw.trim().toUpperCase()) {
            case "IOS" -> DevicePlatform.IOS;
            case "ANDROID" -> DevicePlatform.ANDROID;
            default -> DevicePlatform.DEVICE_UNSPECIFIED;
        };
    }

    public static ThirdPartyPlatform thirdPartyPlatform(String raw) {
        if (raw == null) return ThirdPartyPlatform.PLATFORM_UNSPECIFIED;
        return switch (raw.trim().toUpperCase()) {
            case "GOOGLE" -> ThirdPartyPlatform.GOOGLE;
            case "APPLE" -> ThirdPartyPlatform.APPLE;
            case "FACEBOOK" -> ThirdPartyPlatform.FACEBOOK;
            default -> ThirdPartyPlatform.PLATFORM_UNSPECIFIED;
        };
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
