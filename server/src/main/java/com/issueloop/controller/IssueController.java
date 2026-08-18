package com.issueloop.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.common.Result;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.enums.Role;
import com.issueloop.service.IssueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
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
}
