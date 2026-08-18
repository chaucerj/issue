package com.issueloop.dto.issue;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 问题登记（multipart/form-data 表单绑定）：登记时一并指派整改人 + 截止时间，附件可选。
 */
@Data
public class CreateIssueRequest {

    @NotBlank(message = "主题不能为空")
    @Size(max = 200, message = "主题最长 200 字")
    private String title;

    @NotBlank(message = "描述不能为空")
    private String description;

    @NotNull(message = "严重程度必选")
    @Min(value = 1, message = "严重程度非法")
    @Max(value = 3, message = "严重程度非法")
    private Integer severity;

    @NotNull(message = "整改责任人必选")
    private Long assigneeId;

    @NotNull(message = "整改截止时间必填")
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime deadline;

    /** 可选附件（0..N） */
    private List<MultipartFile> files;
}
