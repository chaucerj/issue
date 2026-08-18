package com.issueloop.dto.issue;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 问题登记：登记时一并指派整改人 + 截止日期，提交即生成整改单（状态=待整改）。
 */
@Data
public class CreateIssueRequest {

    @NotBlank(message = "主题不能为空")
    @Size(max = 200, message = "主题最长 200 字")
    private String title;

    @NotBlank(message = "描述不能为空")
    private String description;

    /** 1一般 2严重 3紧急 */
    @NotNull(message = "严重程度必选")
    @Min(value = 1, message = "严重程度非法")
    @Max(value = 3, message = "严重程度非法")
    private Integer severity;

    @NotNull(message = "整改责任人必选")
    private Long assigneeId;

    @NotNull(message = "整改截止日期必选")
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deadline;
}
