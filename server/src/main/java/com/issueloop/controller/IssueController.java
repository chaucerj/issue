package com.issueloop.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.common.Result;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.EditIssueRequest;
import com.issueloop.dto.issue.IssueActionRequest;
import com.issueloop.dto.issue.IssueDetailDTO;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.dto.issue.IssueQuery;
import com.issueloop.enums.Role;
import com.issueloop.service.IssueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/issues")
@RequiredArgsConstructor
public class IssueController {

    private final IssueService issueService;

    /** 问题登记（检查人）：提交即生成整改单，状态=待整改 */
    @SaCheckRole(Role.INSPECTOR_NAME)
    @PostMapping
    public Result<IssueListDTO> create(@Valid @RequestBody CreateIssueRequest request) {
        return Result.ok(issueService.create(StpUtil.getLoginIdAsLong(), request));
    }

    /** 问题列表（登录即可）：筛选（状态/严重程度/整改人/是否超期+关键字）与白名单排序，默认更新时间降序 */
    @SaCheckLogin
    @GetMapping
    public Result<IPage<IssueListDTO>> page(@RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "20") long size,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) Integer severity,
                                            @RequestParam(required = false) Long assigneeId,
                                            @RequestParam(required = false) Boolean overdue,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String sortField,
                                            @RequestParam(required = false) String sortOrder) {
        IssueQuery query = new IssueQuery();
        query.setStatus(status);
        query.setSeverity(severity);
        query.setAssigneeId(assigneeId);
        query.setOverdue(overdue);
        query.setKeyword(keyword);
        query.setSortField(sortField);
        query.setSortOrder(sortOrder);
        return Result.ok(issueService.page(StpUtil.getLoginIdAsLong(), page, size, query));
    }

    /** 问题详情：检查人可看全部；整改人仅可看指派给自己的 */
    @SaCheckLogin
    @GetMapping("/{id}")
    public Result<IssueDetailDTO> detail(@PathVariable Long id) {
        return Result.ok(issueService.detail(StpUtil.getLoginIdAsLong(), id));
    }

    /** 接收（被指派整改人）：待整改 → 整改中 */
    @SaCheckLogin
    @PostMapping("/{id}/accept")
    public Result<IssueListDTO> accept(@PathVariable Long id,
                                       @Valid @RequestBody(required = false) IssueActionRequest request) {
        return Result.ok(issueService.accept(StpUtil.getLoginIdAsLong(), id, commentOf(request)));
    }

    /** 提交整改（被指派整改人）：整改中 → 待验证 */
    @SaCheckLogin
    @PostMapping("/{id}/submit")
    public Result<IssueListDTO> submit(@PathVariable Long id,
                                       @Valid @RequestBody(required = false) IssueActionRequest request) {
        return Result.ok(issueService.submit(StpUtil.getLoginIdAsLong(), id, commentOf(request)));
    }

    /** 验证通过即关闭（任意检查人）：待验证 → 已关闭 */
    @SaCheckRole(Role.INSPECTOR_NAME)
    @PostMapping("/{id}/approve")
    public Result<IssueListDTO> approve(@PathVariable Long id,
                                        @Valid @RequestBody(required = false) IssueActionRequest request) {
        return Result.ok(issueService.approve(StpUtil.getLoginIdAsLong(), id, commentOf(request)));
    }

    /** 退回（任意检查人，意见必填）：待验证 → 整改中 */
    @SaCheckRole(Role.INSPECTOR_NAME)
    @PostMapping("/{id}/reject")
    public Result<IssueListDTO> reject(@PathVariable Long id,
                                       @Valid @RequestBody(required = false) IssueActionRequest request) {
        return Result.ok(issueService.reject(StpUtil.getLoginIdAsLong(), id, commentOf(request)));
    }

    /** 编辑问题详情（检查人，未关闭状态，详情页入口）：主题/描述/严重程度/时限；不改状态与更新时间 */
    @SaCheckRole(Role.INSPECTOR_NAME)
    @PutMapping("/{id}")
    public Result<IssueListDTO> edit(@PathVariable Long id, @Valid @RequestBody EditIssueRequest request) {
        return Result.ok(issueService.edit(StpUtil.getLoginIdAsLong(), id, request));
    }

    /** 关单（任意检查人，任意未关闭状态直接关闭） */
    @SaCheckRole(Role.INSPECTOR_NAME)
    @PostMapping("/{id}/close")
    public Result<IssueListDTO> close(@PathVariable Long id,
                                      @Valid @RequestBody(required = false) IssueActionRequest request) {
        return Result.ok(issueService.close(StpUtil.getLoginIdAsLong(), id, commentOf(request)));
    }

    private String commentOf(IssueActionRequest request) {
        return request == null ? null : request.getComment();
    }
}
