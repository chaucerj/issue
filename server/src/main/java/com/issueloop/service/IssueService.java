package com.issueloop.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.issueloop.dto.issue.CreateIssueRequest;
import com.issueloop.dto.issue.EditIssueRequest;
import com.issueloop.dto.issue.IssueDetailDTO;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.dto.issue.IssueQuery;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface IssueService {

    /** 登记问题并生成整改单（status=待整改）+ 登记日志 + 附件，同事务 */
    IssueListDTO create(Long operatorId, CreateIssueRequest request, List<MultipartFile> files);

    /**
     * 分页：状态/严重程度/整改人/是否超期筛选 + 关键字（主题+描述）+ 白名单排序。
     * 数据隔离：整改人强制只查指派给自己的问题（服务端覆写 assigneeId，防绕过）。
     */
    IPage<IssueListDTO> page(Long operatorId, long page, long size, IssueQuery query);

    /** 详情：基本信息 + 登记附件 + 日志时间线（倒序，含各日志附件）；整改人仅可查看指派给自己的问题 */
    IssueDetailDTO detail(Long operatorId, Long issueId);

    /** 接收：待整改→整改中，仅被指派整改人 */
    IssueListDTO accept(Long operatorId, Long issueId, String comment, List<MultipartFile> files);

    /** 提交整改：整改中→待验证，仅被指派整改人 */
    IssueListDTO submit(Long operatorId, Long issueId, String comment, List<MultipartFile> files);

    /** 验证通过即关闭：待验证→已关闭，任意检查人（角色门在 Controller） */
    IssueListDTO approve(Long operatorId, Long issueId, String comment, List<MultipartFile> files);

    /** 退回：待验证→整改中，任意检查人，退回意见必填 */
    IssueListDTO reject(Long operatorId, Long issueId, String comment, List<MultipartFile> files);

    /** 编辑问题（检查人，未关闭状态）：内容/严重程度/时限/重新指派；不改状态与更新时间，写 action=7 日志 */
    IssueListDTO edit(Long operatorId, Long issueId, EditIssueRequest request);

    /** 关单（检查人，任意未关闭状态直接关闭）：写 action=8 日志 */
    IssueListDTO close(Long operatorId, Long issueId, String comment);
}
