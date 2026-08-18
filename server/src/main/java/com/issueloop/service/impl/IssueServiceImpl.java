package com.issueloop.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.issueloop.common.BusinessException;
import com.issueloop.common.ErrorCode;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.entity.Issue;
import com.issueloop.entity.IssueLog;
import com.issueloop.entity.User;
import com.issueloop.enums.IssueStatus;
import com.issueloop.enums.LogAction;
import com.issueloop.enums.Role;
import com.issueloop.mapper.IssueLogMapper;
import com.issueloop.mapper.IssueMapper;
import com.issueloop.mapper.UserMapper;
import com.issueloop.service.IssueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class IssueServiceImpl implements IssueService {

    private final IssueMapper issueMapper;
    private final IssueLogMapper issueLogMapper;
    private final UserMapper userMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO create(Long operatorId, CreateIssueRequest request) {
        User inspector = requireUser(operatorId);
        User assignee = userMapper.selectById(request.getAssigneeId());
        if (assignee == null || assignee.getRole() != Role.RECTIFIER.getCode()) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "整改责任人必须为整改人角色");
        }
        if (request.getDeadline().isBefore(LocalDate.now())) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "整改截止日期不能早于今天");
        }

        Issue issue = new Issue();
        issue.setTitle(request.getTitle());
        issue.setDescription(request.getDescription());
        issue.setSeverity(request.getSeverity());
        issue.setStatus(IssueStatus.PENDING_RECTIFY.getCode());
        issue.setInspectorId(inspector.getId());
        issue.setAssigneeId(assignee.getId());
        issue.setDeadline(request.getDeadline());
        issueMapper.insert(issue);

        insertLog(issue, inspector, LogAction.REGISTER, null, IssueStatus.PENDING_RECTIFY.getCode(), null);
        log.info("问题登记成功: issueId={}, inspectorId={}, assigneeId={}, deadline={}",
                issue.getId(), inspector.getId(), assignee.getId(), request.getDeadline());
        return toDto(issue, displayName(inspector), displayName(assignee));
    }

    @Override
    public IPage<IssueListDTO> page(long page, long size) {
        Page<IssueListDTO> result = issueMapper.selectIssuePage(Page.of(page, size));
        result.getRecords().forEach(this::fillOverdue);
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO accept(Long operatorId, Long issueId, String comment) {
        return transition(operatorId, issueId, IssueStatus.PENDING_RECTIFY, IssueStatus.RECTIFYING,
                LogAction.ACCEPT, comment, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO submit(Long operatorId, Long issueId, String comment) {
        return transition(operatorId, issueId, IssueStatus.RECTIFYING, IssueStatus.PENDING_VERIFY,
                LogAction.SUBMIT, comment, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO approve(Long operatorId, Long issueId, String comment) {
        return transition(operatorId, issueId, IssueStatus.PENDING_VERIFY, IssueStatus.CLOSED,
                LogAction.APPROVE, comment, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO reject(Long operatorId, Long issueId, String comment) {
        if (!StringUtils.hasText(comment)) {
            throw new BusinessException(ErrorCode.REJECT_COMMENT_REQUIRED);
        }
        return transition(operatorId, issueId, IssueStatus.PENDING_VERIFY, IssueStatus.RECTIFYING,
                LogAction.REJECT, comment, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO changeDeadline(Long operatorId, Long issueId, LocalDate deadline) {
        Issue issue = requireIssue(issueId);
        User operator = requireUser(operatorId);
        if (deadline.isBefore(LocalDate.now())) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "整改截止日期不能早于今天");
        }
        issue.setDeadline(deadline);
        // 注意：不改状态、不写 update_time（列表更新时间 = 最后一次状态变化时间）
        issueMapper.updateById(issue);
        insertLog(issue, operator, LogAction.CHANGE_DEADLINE, null, null,
                "整改时限调整为 " + deadline);
        log.info("问题时限修改: issueId={}, newDeadline={}, operatorId={}", issueId, deadline, operatorId);
        return reloadDto(issue);
    }

    /**
     * 状态机统一流转：前置状态 + （被指派整改人）归属双校验 → 更新 issue（status + update_time 仅此时写）+ 写日志。
     */
    private IssueListDTO transition(Long operatorId, Long issueId, IssueStatus expected, IssueStatus target,
                                    LogAction action, String comment, boolean assigneeOnly) {
        Issue issue = requireIssue(issueId);
        User operator = requireUser(operatorId);
        if (assigneeOnly && (operator.getRole() != Role.RECTIFIER.getCode()
                || !operator.getId().equals(issue.getAssigneeId()))) {
            throw new BusinessException(ErrorCode.NOT_ASSIGNEE);
        }
        if (issue.getStatus() != expected.getCode()) {
            throw new BusinessException(ErrorCode.INVALID_TRANSITION);
        }
        issue.setStatus(target.getCode());
        issue.setUpdateTime(LocalDateTime.now());
        issueMapper.updateById(issue);
        insertLog(issue, operator, action, expected.getCode(), target.getCode(), comment);
        log.info("问题状态流转: issueId={}, {} -> {}, action={}, operatorId={}",
                issueId, expected.getCode(), target.getCode(), action.name(), operatorId);
        return reloadDto(issue);
    }

    private void insertLog(Issue issue, User operator, LogAction action, Integer fromStatus, Integer toStatus, String comment) {
        IssueLog logEntry = new IssueLog();
        logEntry.setIssueId(issue.getId());
        logEntry.setOperatorId(operator.getId());
        logEntry.setOperatorName(displayName(operator));
        logEntry.setAction(action.getCode());
        logEntry.setFromStatus(fromStatus);
        logEntry.setToStatus(toStatus);
        logEntry.setComment(comment);
        issueLogMapper.insert(logEntry);
    }

    private Issue requireIssue(Long issueId) {
        Issue issue = issueMapper.selectById(issueId);
        if (issue == null) {
            throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND);
        }
        return issue;
    }

    private User requireUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        return user;
    }

    private void fillOverdue(IssueListDTO dto) {
        dto.setOverdue(dto.getDeadline() != null
                && dto.getStatus() != IssueStatus.CLOSED.getCode()
                && dto.getDeadline().isBefore(LocalDate.now()));
    }

    private IssueListDTO reloadDto(Issue issue) {
        User inspector = userMapper.selectById(issue.getInspectorId());
        User assignee = userMapper.selectById(issue.getAssigneeId());
        return toDto(issue,
                inspector != null ? displayName(inspector) : "",
                assignee != null ? displayName(assignee) : "");
    }

    private IssueListDTO toDto(Issue issue, String inspectorName, String assigneeName) {
        IssueListDTO dto = new IssueListDTO();
        dto.setId(issue.getId());
        dto.setTitle(issue.getTitle());
        dto.setSeverity(issue.getSeverity());
        dto.setStatus(issue.getStatus());
        dto.setInspectorId(issue.getInspectorId());
        dto.setInspectorName(inspectorName);
        dto.setAssigneeId(issue.getAssigneeId());
        dto.setAssigneeName(assigneeName);
        dto.setDeadline(issue.getDeadline());
        dto.setCreateTime(issue.getCreateTime());
        dto.setUpdateTime(issue.getUpdateTime());
        fillOverdue(dto);
        return dto;
    }

    private String displayName(User user) {
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }
}
