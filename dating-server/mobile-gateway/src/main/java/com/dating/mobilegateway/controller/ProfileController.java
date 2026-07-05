package com.dating.mobilegateway.controller;

import com.dating.mobilegateway.common.Result;
import com.dating.mobilegateway.context.RequestContext;
import com.dating.mobilegateway.dto.UpdateProfileReq;
import com.dating.mobilegateway.service.ProfileService;
import com.dating.mobilegateway.vo.ProfileVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 用户资料 REST 接口（design §5.2 协议转换示例）。
 * 需登录：经 JwtAuthFilter 验签后，userId 在 RequestContext，并经 gRPC Metadata 透传下游。
 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class ProfileController {

    private final ProfileService profileService;

    /** 当前登录用户资料 */
    @GetMapping("/me/profile")
    public Result<ProfileVO> me() {
        return Result.ok(profileService.getProfile(RequestContext.requireUserId()));
    }

    /** 指定用户资料 */
    @GetMapping("/{userId}/profile")
    public Result<ProfileVO> profile(@PathVariable long userId) {
        return Result.ok(profileService.getProfile(userId));
    }

    /** 编辑当前登录用户资料（patch，仅传需要改的字段） */
    @PutMapping("/me/profile")
    public Result<Void> updateMe(@Valid @RequestBody UpdateProfileReq req) {
        RequestContext.requireUserId();   // 确保已登录；目标 userId 经 metadata 透传
        profileService.updateProfile(req);
        return Result.ok();
    }
}
