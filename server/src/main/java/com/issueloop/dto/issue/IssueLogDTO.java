package com.issueloop.dto.issue;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 问题日志条目（详情页时间线用）。
 */
@Data
public class IssueLogDTO {

    private Long id;
    private Long operatorId;
    private String operatorName;
    /** {@link com.issueloop.enums.LogAction} code */
    private Integer action;
    private Integer fromStatus;
    private Integer toStatus;
    private String comment;
    /** 该次操作附带的附件 */
    private java.util.List<AttachmentDTO> attachments;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
