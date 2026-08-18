package com.issueloop.dto;

import com.issueloop.entity.User;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对外用户信息（绝不含密码）。
 */
@Data
public class UserDTO {

    private Long id;
    private String username;
    private String realName;
    /** {@link com.issueloop.enums.Role} code：1 检查人 / 2 整改人 */
    private Integer role;
    @com.fasterxml.jackson.annotation.JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    public static UserDTO from(User user) {
        UserDTO dto = new UserDTO();
        dto.setId(user.getId());
        dto.setUsername(user.getUsername());
        dto.setRealName(user.getRealName());
        dto.setRole(user.getRole());
        dto.setCreateTime(user.getCreateTime());
        return dto;
    }
}
