package com.issueloop.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.common.Result;
import com.issueloop.dto.issue.ChangeDeadlineRequest;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.IssueActionRequest;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.enums.Role;
import com.issueloop.service.IssueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    /** 问题列表（登录即可）：基础分页，默认更新时间降序 */
    @SaCheckLogin
    @GetMapping
    public Result<IPage<IssueListDTO>> page(@RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "20") long size) {
        return Result.ok(issueService.page(page, size));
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

    /** 修改整改时限（任意检查人）：不改状态，写 action=6 日志 */
    @SaCheckRole(Role.INSPECTOR_NAME)
    @PostMapping("/{id}/deadline")
    public Result<IssueListDTO> changeDeadline(@PathVariable Long id,
                                               @Valid @RequestBody ChangeDeadlineRequest request) {
        return Result.ok(issueService.changeDeadline(StpUtil.getLoginIdAsLong(), id, request.getDeadline()));
    }

    private String commentOf(IssueActionRequest request) {
        return request == null ? null : request.getComment();
    }
}
