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
        User inspector = userMapper.selectById(operatorId);
        if (inspector == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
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

        IssueLog logEntry = new IssueLog();
        logEntry.setIssueId(issue.getId());
        logEntry.setOperatorId(inspector.getId());
        logEntry.setOperatorName(displayName(inspector));
        logEntry.setAction(LogAction.REGISTER.getCode());
        logEntry.setToStatus(IssueStatus.PENDING_RECTIFY.getCode());
        issueLogMapper.insert(logEntry);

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

    private void fillOverdue(IssueListDTO dto) {
        dto.setOverdue(dto.getDeadline() != null
                && dto.getStatus() != IssueStatus.CLOSED.getCode()
                && dto.getDeadline().isBefore(LocalDate.now()));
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
