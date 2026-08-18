package com.issueloop.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.common.Result;
import com.issueloop.dto.UserDTO;
import com.issueloop.dto.user.CreateUserRequest;
import com.issueloop.dto.user.UpdateUserRequest;
import com.issueloop.enums.Role;
import com.issueloop.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户管理：增删改查/重置密码仅检查人；options 供下拉（登录即可）。
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @SaCheckRole(Role.INSPECTOR_NAME)
    @GetMapping
    public Result<IPage<UserDTO>> page(@RequestParam(defaultValue = "1") long page,
                                       @RequestParam(defaultValue = "20") long size,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) Integer role) {
        return Result.ok(userService.page(page, size, keyword, role));
    }

    @SaCheckRole(Role.INSPECTOR_NAME)
    @PostMapping
    public Result<UserDTO> create(@Valid @RequestBody CreateUserRequest request) {
        return Result.ok(userService.create(request));
    }

    @SaCheckRole(Role.INSPECTOR_NAME)
    @PutMapping("/{id}")
    public Result<UserDTO> update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return Result.ok(userService.update(id, request));
    }

    @SaCheckRole(Role.INSPECTOR_NAME)
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.ok();
    }

    @SaCheckRole(Role.INSPECTOR_NAME)
    @PutMapping("/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id) {
        userService.resetPassword(id);
        return Result.ok();
    }

    /** 下拉选项（登记表单/列表筛选），所有登录用户可用 */
    @SaCheckLogin
    @GetMapping("/options")
    public Result<List<UserDTO>> options(@RequestParam(required = false) Integer role) {
        return Result.ok(userService.options(role));
    }
}
