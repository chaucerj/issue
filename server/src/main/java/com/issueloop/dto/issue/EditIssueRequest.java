package com.issueloop.dto.issue;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 检查人编辑问题详情：仅 描述 / 严重程度 / 时限（改时限属于编辑的一种）。
 * 主题与整改人不可改；已关闭的问题不可编辑；入口仅在详情页。
 */
@Data
public class EditIssueRequest {

    @NotBlank(message = "描述不能为空")
    private String description;

    @NotNull(message = "严重程度必选")
    @Min(value = 1, message = "严重程度非法")
    @Max(value = 3, message = "严重程度非法")
    private Integer severity;

    @NotNull(message = "整改截止日期必填")
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deadline;
}
