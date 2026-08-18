package com.issueloop.dto.user;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateUserRequest {

    @Size(max = 50, message = "姓名最长 50 字")
    private String realName;

    @NotNull(message = "角色必选")
    @Min(value = 1, message = "角色非法")
    @Max(value = 2, message = "角色非法")
    private Integer role;
}
