package com.issueloop.dto.issue;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 问题列表行（不含长描述）。overdue 由后端查询时实时计算。
 */
@Data
public class IssueListDTO {

    private Long id;
    private String title;
    /** 1一般 2严重 3紧急 */
    private Integer severity;
    /** 1待整改 2整改中 3待验证 4已关闭 */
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
    private LocalDateTime modifyTime;
}
