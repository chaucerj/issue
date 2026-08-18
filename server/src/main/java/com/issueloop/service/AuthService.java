package com.issueloop.service;

import com.issueloop.dto.UserDTO;
import com.issueloop.dto.auth.ChangePasswordRequest;
import com.issueloop.dto.auth.LoginResponse;
import com.issueloop.dto.auth.UpdateProfileRequest;

public interface AuthService {

    LoginResponse login(String username, String password);

    UserDTO currentUser(Long operatorId);

    /** 记录退出审计日志；token 失效由协议层执行 */
    void logout(Long operatorId);

    void changePassword(Long operatorId, ChangePasswordRequest request);

    UserDTO updateProfile(Long operatorId, UpdateProfileRequest request);
}
