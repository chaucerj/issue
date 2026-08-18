package com.issueloop.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.IssueListDTO;

import java.time.LocalDate;

public interface IssueService {

    /** 登记问题并生成整改单（status=待整改）+ 登记日志，同事务 */
    IssueListDTO create(Long operatorId, CreateIssueRequest request);

    /** 基础分页（join 人名 + 实时超期标记）；筛选/排序在 3.3 扩展 */
    IPage<IssueListDTO> page(long page, long size);

    /** 接收：待整改→整改中，仅被指派整改人 */
    IssueListDTO accept(Long operatorId, Long issueId, String comment);

    /** 提交整改：整改中→待验证，仅被指派整改人 */
    IssueListDTO submit(Long operatorId, Long issueId, String comment);

    /** 验证通过即关闭：待验证→已关闭，任意检查人（角色门在 Controller） */
    IssueListDTO approve(Long operatorId, Long issueId, String comment);

    /** 退回：待验证→整改中，任意检查人，退回意见必填 */
    IssueListDTO reject(Long operatorId, Long issueId, String comment);

    /** 修改整改时限：不改状态、不更新列表「更新时间」，写 action=6 日志 */
    IssueListDTO changeDeadline(Long operatorId, Long issueId, LocalDate deadline);
}
