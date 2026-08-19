package com.issueloop.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.issueloop.common.BusinessException;
import com.issueloop.common.ErrorCode;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.EditIssueRequest;
import com.issueloop.dto.issue.IssueDetailDTO;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.dto.issue.IssueLogDTO;
import com.issueloop.dto.issue.IssueQuery;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class IssueServiceImpl implements IssueService {

    /**
     * 排序白名单（防注入）：前端 sortField → 实体字段方法引用。
     * 人名列见 {@link #NAME_SORT_COLUMNS}，按 sys_user 显示名字典序排序。
     */
    private static final Map<String, SFunction<Issue, ?>> SORT_FIELDS = Map.of(
            "title", Issue::getTitle,
            "severity", Issue::getSeverity,
            "status", Issue::getStatus,
            "deadline", Issue::getDeadline,
            "createTime", Issue::getCreateTime,
            "modifyTime", Issue::getModifyTime);

    /** 人名排序列（防注入白名单）：sortField → 持该用户 id 的 issue 列 */
    private static final Map<String, String> NAME_SORT_COLUMNS = Map.of(
            "inspectorName", "inspector_id",
            "assigneeName", "assignee_id");

    private static final String DEFAULT_SORT_FIELD = "modifyTime";

    /**
     * 人名排序键：sys_user 显示名（real_name 空则回退 username）字典序；
     * 相关子查询取排序键，不在列表 SQL join。占位符只接受白名单列名。
     */
    private static final String DISPLAY_NAME_SORT_KEY =
            "(SELECT COALESCE(NULLIF(u.real_name, ''), u.username) FROM sys_user u WHERE u.id = issue.%s)";

    private static final String SORT_ASC = "ASC";
    private static final String SORT_DESC = "DESC";
    /** 排序稳定项：同键按 id 倒序，保证分页顺序确定 */
    private static final String SORT_TIEBREAKER = "issue.id DESC";

    private final IssueMapper issueMapper;
    private final IssueLogMapper issueLogMapper;
    private final UserMapper userMapper;
    private final com.issueloop.service.AttachmentService attachmentService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO create(Long operatorId, CreateIssueRequest request, java.util.List<org.springframework.web.multipart.MultipartFile> files) {
        User inspector = requireUser(operatorId);
        User assignee = requireRectifier(request.getAssigneeId());
        if (!request.getDeadline().isAfter(LocalDateTime.now())) {
            // 不变量：截止时间 > 创建时间（严格大于，等于也不行）
            throw new BusinessException(ErrorCode.INVALID_PARAM, "整改截止时间必须晚于当前时间（创建时间）");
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

        IssueLog registerLog = insertLog(issue, inspector, LogAction.REGISTER, null, IssueStatus.PENDING_RECTIFY.getCode(), null);
        attachmentService.saveFiles(issue.getId(), registerLog.getId(), inspector.getId(), files);
        log.info("问题登记成功: issueId={}, inspectorId={}, assigneeId={}, deadline={}",
                issue.getId(), inspector.getId(), assignee.getId(), request.getDeadline());
        return reloadDto(issue);
    }

    @Override
    public IPage<IssueListDTO> page(Long operatorId, long page, long size, IssueQuery query) {
        User operator = requireUser(operatorId);
        if (operator.getRole() == Role.RECTIFIER.getCode()) {
            // 数据隔离：整改人只可见自己的整改任务（服务端覆写，防绕过）
            query.setAssigneeId(operatorId);
        }
        LambdaQueryWrapper<Issue> wrapper = Wrappers.lambdaQuery(Issue.class)
                .eq(query.getStatus() != null, Issue::getStatus, query.getStatus())
                .eq(query.getSeverity() != null, Issue::getSeverity, query.getSeverity())
                .eq(query.getAssigneeId() != null, Issue::getAssigneeId, query.getAssigneeId());
        if (Boolean.TRUE.equals(query.getOverdue())) {
            wrapper.and(w -> w.lt(Issue::getDeadline, LocalDateTime.now())
                    .ne(Issue::getStatus, IssueStatus.CLOSED.getCode()));
        } else if (Boolean.FALSE.equals(query.getOverdue())) {
            wrapper.and(w -> w.ge(Issue::getDeadline, LocalDateTime.now())
                    .or().eq(Issue::getStatus, IssueStatus.CLOSED.getCode()));
        }
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.and(w -> w.like(Issue::getTitle, query.getKeyword())
                    .or().like(Issue::getDescription, query.getKeyword()));
        }
        String sortField = StringUtils.hasText(query.getSortField()) ? query.getSortField() : DEFAULT_SORT_FIELD;
        boolean asc = Boolean.TRUE.equals(query.getAsc());
        String nameSortColumn = NAME_SORT_COLUMNS.get(sortField);
        if (nameSortColumn != null) {
            wrapper.last(nameSortClause(nameSortColumn, asc));
        } else {
            SFunction<Issue, ?> column = SORT_FIELDS.getOrDefault(sortField, SORT_FIELDS.get(DEFAULT_SORT_FIELD));
            wrapper.orderBy(true, asc, column).orderByDesc(Issue::getId);
        }

        Page<Issue> result = issueMapper.selectPage(Page.of(page, size), wrapper);
        // 人名不进查询列：stream 批量取用户后内存填充
        Set<Long> userIds = result.getRecords().stream()
                .flatMap(i -> Stream.of(i.getInspectorId(), i.getAssigneeId()))
                .collect(Collectors.toSet());
        Map<Long, String> names = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, this::displayName));
        Page<IssueListDTO> converted = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        converted.setRecords(result.getRecords().stream()
                .map(i -> toListDto(i, names.getOrDefault(i.getInspectorId(), ""),
                        names.getOrDefault(i.getAssigneeId(), "")))
                .toList());
        return converted;
    }

    /**
     * 人名排序的完整 ORDER BY 子句，形如
     * {@code ORDER BY (显示名子查询) DESC, issue.id DESC}。
     * 标识符无法绑定参数：列名仅来自 {@link #NAME_SORT_COLUMNS} 白名单、
     * 方向与稳定项均为常量，元素经 joining 组装，无外部输入直拼。
     */
    private static String nameSortClause(String column, boolean asc) {
        return Stream.of(String.format(DISPLAY_NAME_SORT_KEY, column), asc ? SORT_ASC : SORT_DESC)
                .collect(Collectors.joining(" ", "ORDER BY ", ", " + SORT_TIEBREAKER));
    }

    @Override
    public IssueDetailDTO detail(Long operatorId, Long issueId) {
        Issue issue = requireIssue(issueId);
        User operator = requireUser(operatorId);
        if (operator.getRole() == Role.RECTIFIER.getCode()
                && !operator.getId().equals(issue.getAssigneeId())) {
            // 数据隔离：他人的问题对整改人不可见（不泄露存在性）
            throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND);
        }
        User inspector = userMapper.selectById(issue.getInspectorId());
        User assignee = userMapper.selectById(issue.getAssigneeId());
        IssueDetailDTO dto = new IssueDetailDTO();
        dto.setId(issue.getId());
        dto.setTitle(issue.getTitle());
        dto.setDescription(issue.getDescription());
        dto.setSeverity(issue.getSeverity());
        dto.setStatus(issue.getStatus());
        dto.setInspectorId(issue.getInspectorId());
        dto.setInspectorName(inspector != null ? displayName(inspector) : "");
        dto.setAssigneeId(issue.getAssigneeId());
        dto.setAssigneeName(assignee != null ? displayName(assignee) : "");
        dto.setDeadline(issue.getDeadline());
        dto.setCreateTime(issue.getCreateTime());
        dto.setModifyTime(issue.getModifyTime());
        dto.setOverdue(isOverdue(issue.getDeadline(), issue.getStatus()));

        List<IssueLogDTO> logs = issueLogMapper.selectList(new LambdaQueryWrapper<IssueLog>()
                        .eq(IssueLog::getIssueId, issueId)
                        .orderByDesc(IssueLog::getId))
                .stream().map(this::toLogDto).toList();
        dto.setLogs(logs);

        // 附件按 logId 归组：登记日志的附件进基本信息区，全部附件挂到对应日志条目
        Map<Long, List<com.issueloop.dto.issue.AttachmentDTO>> byLog = attachmentService.listByIssue(issueId)
                .stream().collect(Collectors.groupingBy(com.issueloop.dto.issue.AttachmentDTO::getLogId));
        logs.forEach(l -> l.setAttachments(byLog.getOrDefault(l.getId(), List.of())));
        dto.setAttachments(logs.stream()
                .filter(l -> l.getAction() != null && l.getAction() == LogAction.REGISTER.getCode())
                .findFirst().map(l -> l.getAttachments() == null ? List.<com.issueloop.dto.issue.AttachmentDTO>of() : l.getAttachments())
                .orElse(List.of()));
        return dto;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO accept(Long operatorId, Long issueId, String comment, java.util.List<org.springframework.web.multipart.MultipartFile> files) {
        return transition(operatorId, issueId, IssueStatus.PENDING_RECTIFY, IssueStatus.RECTIFYING,
                LogAction.ACCEPT, comment, true, files);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO submit(Long operatorId, Long issueId, String comment, java.util.List<org.springframework.web.multipart.MultipartFile> files) {
        return transition(operatorId, issueId, IssueStatus.RECTIFYING, IssueStatus.PENDING_VERIFY,
                LogAction.SUBMIT, comment, true, files);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO approve(Long operatorId, Long issueId, String comment, java.util.List<org.springframework.web.multipart.MultipartFile> files) {
        return transition(operatorId, issueId, IssueStatus.PENDING_VERIFY, IssueStatus.CLOSED,
                LogAction.APPROVE, comment, false, files);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO reject(Long operatorId, Long issueId, String comment, java.util.List<org.springframework.web.multipart.MultipartFile> files) {
        if (!StringUtils.hasText(comment)) {
            throw new BusinessException(ErrorCode.REJECT_COMMENT_REQUIRED);
        }
        return transition(operatorId, issueId, IssueStatus.PENDING_VERIFY, IssueStatus.RECTIFYING,
                LogAction.REJECT, comment, false, files);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO edit(Long operatorId, Long issueId, EditIssueRequest request) {
        Issue issue = requireIssue(issueId);
        User operator = requireUser(operatorId);
        if (issue.getStatus() == IssueStatus.CLOSED.getCode()) {
            throw new BusinessException(ErrorCode.INVALID_TRANSITION, "已关闭的问题不可编辑");
        }
        if (!request.getDeadline().isAfter(LocalDateTime.now())) {
            // 不变量：截止时间 > 创建时间（now > createTime，故严格晚于 now 即必然晚于创建时间）
            throw new BusinessException(ErrorCode.INVALID_PARAM, "整改截止时间必须晚于当前时间");
        }

        String changes = describeChanges(issue, request);
        issue.setDescription(request.getDescription());
        issue.setSeverity(request.getSeverity());
        issue.setDeadline(request.getDeadline());
        // 注意：编辑不改主题、不改状态、不写 modify_time（列表更新时间 = 最后一次状态变化时间）；不重新指派
        issueMapper.updateById(issue);

        insertLog(issue, operator, LogAction.EDIT, null, null, changes);
        log.info("问题编辑: issueId={}, operatorId={}, changes={}", issueId, operatorId, changes);
        return reloadDto(issue);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public IssueListDTO close(Long operatorId, Long issueId, String comment) {
        Issue issue = requireIssue(issueId);
        User operator = requireUser(operatorId);
        if (issue.getStatus() == IssueStatus.CLOSED.getCode()) {
            throw new BusinessException(ErrorCode.INVALID_TRANSITION, "问题已关闭，不可重复关单");
        }
        int from = issue.getStatus();
        issue.setStatus(IssueStatus.CLOSED.getCode());
        issue.setModifyTime(LocalDateTime.now());
        issueMapper.updateById(issue);
        insertLog(issue, operator, LogAction.CLOSE, from, IssueStatus.CLOSED.getCode(),
                StringUtils.hasText(comment) ? comment : "检查人直接关单");
        log.info("问题关单: issueId={}, fromStatus={}, operatorId={}", issueId, from, operatorId);
        return reloadDto(issue);
    }

    /**
     * 状态机统一流转：前置状态 + （被指派整改人）归属双校验 → 更新 issue（status + modify_time 仅此时写）+ 写日志。
     */
    private IssueListDTO transition(Long operatorId, Long issueId, IssueStatus expected, IssueStatus target,
                                    LogAction action, String comment, boolean assigneeOnly,
                                    java.util.List<org.springframework.web.multipart.MultipartFile> files) {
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
        issue.setModifyTime(LocalDateTime.now());
        issueMapper.updateById(issue);
        IssueLog actionLog = insertLog(issue, operator, action, expected.getCode(), target.getCode(), comment);
        attachmentService.saveFiles(issue.getId(), actionLog.getId(), operator.getId(), files);
        log.info("问题状态流转: issueId={}, {} -> {}, action={}, operatorId={}",
                issueId, expected.getCode(), target.getCode(), action.name(), operatorId);
        return reloadDto(issue);
    }

    private String describeChanges(Issue old, EditIssueRequest next) {
        StringBuilder sb = new StringBuilder("编辑：");
        boolean any = false;
        if (!old.getDescription().equals(next.getDescription())) {
            sb.append("描述、");
            any = true;
        }
        if (!old.getSeverity().equals(next.getSeverity())) {
            sb.append("严重程度、");
            any = true;
        }
        if (!old.getDeadline().equals(next.getDeadline())) {
            sb.append("截止日期→").append(next.getDeadline()).append("、");
            any = true;
        }
        if (!any) {
            sb.append("内容无变化");
        }
        return sb.toString();
    }

    private IssueLogDTO toLogDto(IssueLog l) {
        IssueLogDTO dto = new IssueLogDTO();
        dto.setId(l.getId());
        dto.setOperatorId(l.getOperatorId());
        dto.setOperatorName(l.getOperatorName());
        dto.setAction(l.getAction());
        dto.setFromStatus(l.getFromStatus());
        dto.setToStatus(l.getToStatus());
        dto.setComment(l.getComment());
        dto.setCreateTime(l.getCreateTime());
        return dto;
    }

    private IssueLog insertLog(Issue issue, User operator, LogAction action, Integer fromStatus, Integer toStatus, String comment) {
        IssueLog logEntry = new IssueLog();
        logEntry.setIssueId(issue.getId());
        logEntry.setOperatorId(operator.getId());
        logEntry.setOperatorName(displayName(operator));
        logEntry.setAction(action.getCode());
        logEntry.setFromStatus(fromStatus);
        logEntry.setToStatus(toStatus);
        logEntry.setComment(comment);
        issueLogMapper.insert(logEntry);
        return logEntry;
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

    private User requireRectifier(Long userId) {
        User user = requireUser(userId);
        if (user.getRole() != Role.RECTIFIER.getCode()) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, "整改责任人必须为整改人角色");
        }
        return user;
    }

    /** 超期判定（单一规则，SQL 过滤段同语义）：deadline < now 且状态非已关闭，精确到秒 */
    private boolean isOverdue(LocalDateTime deadline, Integer status) {
        return deadline != null
                && status != IssueStatus.CLOSED.getCode()
                && deadline.isBefore(LocalDateTime.now());
    }

    private void fillOverdue(IssueListDTO dto) {
        dto.setOverdue(isOverdue(dto.getDeadline(), dto.getStatus()));
    }

    private IssueListDTO reloadDto(Issue issue) {
        User inspector = userMapper.selectById(issue.getInspectorId());
        User assignee = userMapper.selectById(issue.getAssigneeId());
        return toListDto(issue,
                inspector != null ? displayName(inspector) : "",
                assignee != null ? displayName(assignee) : "");
    }

    /** Issue → IssueListDTO 字段拷贝（page 记录转换与 reloadDto 共用；人名由调用方解析） */
    private IssueListDTO toListDto(Issue issue, String inspectorName, String assigneeName) {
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
        dto.setModifyTime(issue.getModifyTime());
        fillOverdue(dto);
        return dto;
    }

    private String displayName(User user) {
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }
}
