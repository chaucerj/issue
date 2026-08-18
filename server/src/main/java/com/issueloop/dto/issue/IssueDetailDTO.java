package com.issueloop.dto.issue;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 问题详情：基本信息 + 日志时间线（倒序）。
 */
@Data
public class IssueDetailDTO {

    private Long id;
    private String title;
    private String description;
    private Integer severity;
    private Integer status;
    private Long inspectorId;
    private String inspectorName;
    private Long assigneeId;
    private String assigneeName;
    private LocalDate deadline;
    private Boolean overdue;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private List<IssueLogDTO> logs;
}
