package com.issueloop.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.IssueListDTO;

public interface IssueService {

    /** 登记问题并生成整改单（status=待整改）+ 登记日志，同事务 */
    IssueListDTO create(Long operatorId, CreateIssueRequest request);

    /** 基础分页（join 人名 + 实时超期标记）；筛选/排序在 3.3 扩展 */
    IPage<IssueListDTO> page(long page, long size);
}
