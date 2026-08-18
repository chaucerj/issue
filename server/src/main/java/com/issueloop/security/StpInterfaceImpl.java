package com.issueloop.security;

import com.issueloop.entity.User;
import com.issueloop.enums.Role;
import com.issueloop.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * Sa-Token 角色来源：实时查库（用户改角色立即生效，无需等 token 过期）。
 */
@Component
@RequiredArgsConstructor
public class StpInterfaceImpl implements cn.dev33.satoken.stp.StpInterface {

    private final UserMapper userMapper;

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        User user = userMapper.selectById(Long.valueOf(loginId.toString()));
        if (user == null) {
            return Collections.emptyList();
        }
        return List.of(Role.fromCode(user.getRole()).name());
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return Collections.emptyList();
    }
}
