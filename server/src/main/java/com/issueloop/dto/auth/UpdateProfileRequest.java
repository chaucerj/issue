package com.issueloop.dto.auth;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 个人资料自查自改：仅姓名/展示名。
 * 用户名是登录唯一标识，不允许修改；角色由检查人在用户管理中分配，不可自改。
 */
@Data
public class UpdateProfileRequest {

    @Size(max = 50, message = "姓名最长 50 字")
    private String realName;
}
