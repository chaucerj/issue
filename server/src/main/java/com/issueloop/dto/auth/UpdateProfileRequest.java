package com.issueloop.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 个人资料自查自改：仅 username / realName，角色不可自改（防提权）。
 */
@Data
public class UpdateProfileRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 50, message = "用户名长度须为 3-50 位")
    private String username;

    @Size(max = 50, message = "姓名最长 50 字")
    private String realName;
}
