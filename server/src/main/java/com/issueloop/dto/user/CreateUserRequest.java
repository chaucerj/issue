package com.issueloop.dto.user;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateUserRequest {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 50, message = "用户名长度须为 3-50 位")
    private String username;

    @NotBlank(message = "初始密码不能为空")
    @Size(min = 6, max = 64, message = "初始密码长度须为 6-64 位")
    private String password;

    @Size(max = 50, message = "姓名最长 50 字")
    private String realName;

    @NotNull(message = "角色必选")
    @Min(value = 1, message = "角色非法")
    @Max(value = 2, message = "角色非法")
    private Integer role;
}
