package com.issueloop.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.issueloop.common.Result;
import com.issueloop.dto.UserDTO;
import com.issueloop.dto.auth.ChangePasswordRequest;
import com.issueloop.dto.auth.LoginRequest;
import com.issueloop.dto.auth.LoginResponse;
import com.issueloop.dto.auth.UpdateProfileRequest;
import com.issueloop.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request.getUsername(), request.getPassword()));
    }

    @GetMapping("/me")
    public Result<UserDTO> me() {
        return Result.ok(authService.currentUser(StpUtil.getLoginIdAsLong()));
    }

    /** 服务端真注销：原 token 立即失效 */
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Result.ok();
    }

    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(StpUtil.getLoginIdAsLong(), request);
        return Result.ok();
    }

    /** 个人中心：自查自改 username / realName（角色不可自改） */
    @PutMapping("/profile")
    public Result<UserDTO> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return Result.ok(authService.updateProfile(StpUtil.getLoginIdAsLong(), request));
    }
}
