package com.issueloop.dto.issue;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 问题动作（接收/提交/通过/退回）统一请求：文字说明；退回时必填由 Service 校验。
 */
@Data
public class IssueActionRequest {

    @Size(max = 1000, message = "说明最长 1000 字")
    private String comment;
}
