package com.issueloop.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.issueloop.common.BusinessException;
import com.issueloop.common.ErrorCode;
import com.issueloop.dto.UserDTO;
import com.issueloop.dto.auth.ChangePasswordRequest;
import com.issueloop.dto.auth.LoginResponse;
import com.issueloop.dto.auth.UpdateProfileRequest;
import com.issueloop.entity.User;
import com.issueloop.mapper.UserMapper;
import com.issueloop.security.PasswordHasher;
import com.issueloop.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;
    private final PasswordHasher passwordHasher;

    @Override
    public LoginResponse login(String username, String password) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null || !passwordHasher.matches(password, user.getPassword())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        StpUtil.login(user.getId());
        log.info("用户登录成功: userId={}, username={}", user.getId(), user.getUsername());
        return LoginResponse.of(StpUtil.getTokenValue(), UserDTO.from(user));
    }

    @Override
    public UserDTO currentUser(Long operatorId) {
        User user = userMapper.selectById(operatorId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return UserDTO.from(user);
    }

    @Override
    public void logout() {
        Object loginId = StpUtil.getLoginIdDefaultNull();
        StpUtil.logout();
        log.info("用户退出登录: userId={}", loginId);
    }

    @Override
    public void changePassword(Long operatorId, ChangePasswordRequest request) {
        User user = userMapper.selectById(operatorId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        if (!passwordHasher.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.OLD_PASSWORD_MISMATCH);
        }
        User update = new User();
        update.setId(user.getId());
        update.setPassword(passwordHasher.hash(request.getNewPassword()));
        userMapper.updateById(update);
        // 密码已变：注销该账号全部会话，强制用新密码重新登录
        StpUtil.logout(user.getId());
        log.info("用户修改密码并注销全部会话: userId={}", user.getId());
    }

    @Override
    public UserDTO updateProfile(Long operatorId, UpdateProfileRequest request) {
        User user = userMapper.selectById(operatorId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        boolean usernameChanged = !user.getUsername().equals(request.getUsername());
        if (usernameChanged && userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername())) > 0) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }
        User update = new User();
        update.setId(operatorId);
        update.setUsername(request.getUsername());
        update.setRealName(request.getRealName());
        userMapper.updateById(update);
        log.info("用户更新个人资料: userId={}, usernameChanged={}", operatorId, usernameChanged);
        return currentUser(operatorId);
    }
}
