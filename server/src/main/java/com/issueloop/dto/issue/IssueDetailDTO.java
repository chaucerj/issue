package com.issueloop.dto.issue;

import lombok.Data;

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
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deadline;
    private Boolean overdue;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
    private List<IssueLogDTO> logs;
    /** 登记附件（基本信息区展示，同时也在登记日志条目中） */
    private List<AttachmentDTO> attachments;
}
