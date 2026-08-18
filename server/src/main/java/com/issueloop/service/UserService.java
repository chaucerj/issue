package com.issueloop.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.dto.UserDTO;
import com.issueloop.dto.user.CreateUserRequest;
import com.issueloop.dto.user.UpdateUserRequest;

import java.util.List;

public interface UserService {

    IPage<UserDTO> page(long page, long size, String keyword, Integer role);

    UserDTO create(CreateUserRequest request);

    UserDTO update(Long id, UpdateUserRequest request);

    void delete(Long id);

    void resetPassword(Long id);

    List<UserDTO> options(Integer role);
}
