package com.issueloop.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.issueloop.common.BusinessException;
import com.issueloop.common.ErrorCode;
import com.issueloop.dto.UserDTO;
import com.issueloop.dto.user.CreateUserRequest;
import com.issueloop.dto.user.UpdateUserRequest;
import com.issueloop.entity.Issue;
import com.issueloop.entity.User;
import com.issueloop.mapper.IssueMapper;
import com.issueloop.mapper.UserMapper;
import com.issueloop.security.PasswordHasher;
import com.issueloop.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 用户管理（检查人专属，角色门在 Controller 注解）。单表写，无跨表事务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    static final String DEFAULT_PASSWORD = "123456";

    private final UserMapper userMapper;
    private final IssueMapper issueMapper;
    private final PasswordHasher passwordHasher;

    @Override
    public IPage<UserDTO> page(long page, long size, String keyword, Integer role) {
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<User>()
                .eq(role != null, User::getRole, role)
                .and(StringUtils.hasText(keyword),
                        w -> w.like(User::getUsername, keyword).or().like(User::getRealName, keyword))
                .orderByDesc(User::getId);
        Page<User> result = userMapper.selectPage(Page.of(page, size), wrapper);
        Page<UserDTO> converted = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        converted.setRecords(result.getRecords().stream().map(UserDTO::from).toList());
        return converted;
    }

    @Override
    public UserDTO create(CreateUserRequest request) {
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername())) > 0) {
            throw new BusinessException(ErrorCode.USERNAME_EXISTS);
        }
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordHasher.hash(request.getPassword()));
        user.setRealName(request.getRealName());
        user.setRole(request.getRole());
        userMapper.insert(user);
        log.info("用户创建: id={}, username={}, role={}", user.getId(), user.getUsername(), user.getRole());
        return UserDTO.from(user);
    }

    @Override
    public UserDTO update(Long id, UpdateUserRequest request) {
        User user = requireUser(id);
        user.setRealName(request.getRealName());
        user.setRole(request.getRole());
        userMapper.updateById(user);
        log.info("用户更新: id={}, role={}", id, request.getRole());
        return UserDTO.from(user);
    }

    @Override
    public void delete(Long id) {
        requireUser(id);
        Long referenced = issueMapper.selectCount(new LambdaQueryWrapper<Issue>()
                .eq(Issue::getInspectorId, id).or().eq(Issue::getAssigneeId, id));
        if (referenced > 0) {
            throw new BusinessException(ErrorCode.USER_REFERENCED);
        }
        userMapper.deleteById(id);
        log.info("用户删除: id={}", id);
    }

    @Override
    public void resetPassword(Long id) {
        requireUser(id);
        User update = new User();
        update.setId(id);
        update.setPassword(passwordHasher.hash(DEFAULT_PASSWORD));
        userMapper.updateById(update);
        // 被重置账号的全部会话立即失效
        StpUtil.logout(id);
        log.info("密码重置为默认值并注销该账号会话: userId={}", id);
    }

    @Override
    public List<UserDTO> options(Integer role) {
        return userMapper.selectList(new LambdaQueryWrapper<User>()
                        .eq(role != null, User::getRole, role)
                        .orderByAsc(User::getId))
                .stream().map(UserDTO::from).toList();
    }

    private User requireUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return user;
    }
}
