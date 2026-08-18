package com.issueloop.dto.auth;

import com.issueloop.dto.UserDTO;
import lombok.Data;

@Data
public class LoginResponse {

    private String token;
    private UserDTO user;

    public static LoginResponse of(String token, UserDTO user) {
        LoginResponse r = new LoginResponse();
        r.token = token;
        r.user = user;
        return r;
    }
}
