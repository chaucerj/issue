package com.issueloop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.issueloop.entity.User;
import com.issueloop.enums.Role;
import com.issueloop.mapper.UserMapper;
import com.issueloop.security.PasswordHasher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证流：登录成败、登录门 401、真注销、自助改密、角色门 403、角色实时切换。
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/test-auth.db")
@AutoConfigureMockMvc
class AuthFlowTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserMapper userMapper;
    @Autowired PasswordHasher passwordHasher;
    private final ObjectMapper om = new ObjectMapper();

    static String suffix;

    @BeforeAll
    static void init() {
        suffix = String.valueOf(System.currentTimeMillis());
    }

    private Long newUser(String prefix, Role role, String rawPassword) {
        User user = new User();
        user.setUsername(prefix + "_" + suffix);
        user.setPassword(passwordHasher.hash(rawPassword));
        user.setRealName(prefix);
        user.setRole(role.getCode());
        userMapper.insert(user);
        return user.getId();
    }

    private JsonNode loginAndGet(String prefix, String rawPassword) throws Exception {
        String body = om.createObjectNode().put("username", prefix + "_" + suffix).put("password", rawPassword).toString();
        MvcResult result = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return om.readTree(result.getResponse().getContentAsString()).get("data");
    }

    @Test
    void loginSuccessReturnsTokenAndUser() throws Exception {
        newUser("loginok", Role.RECTIFIER, "pass123");
        JsonNode data = loginAndGet("loginok", "pass123");
        assertFalse(data.get("token").asText().isBlank());
        assertEquals(2, data.get("user").get("role").asInt());
        assertTrue(data.get("user").has("username"));
    }

    @Test
    void loginWrongPasswordRejected() throws Exception {
        newUser("badpwd", Role.INSPECTOR, "pass123");
        String body = om.createObjectNode().put("username", "badpwd_" + suffix).put("password", "wrong123").toString();
        String resp = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30001, om.readTree(resp).get("code").asInt());
    }

    @Test
    void protectedApiWithoutTokenIs401() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutInvalidatesTokenServerSide() throws Exception {
        newUser("logout", Role.INSPECTOR, "pass123");
        String token = loginAndGet("logout", "pass123").get("token").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordRequiresCorrectOldPassword() throws Exception {
        newUser("chpwd", Role.RECTIFIER, "oldpass1");
        String token = loginAndGet("chpwd", "oldpass1").get("token").asText();
        String wrongOld = om.createObjectNode().put("oldPassword", "nope1234").put("newPassword", "newpass1").toString();
        String rejected = mockMvc.perform(put("/api/auth/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(wrongOld))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30011, om.readTree(rejected).get("code").asInt());

        String correct = om.createObjectNode().put("oldPassword", "oldpass1").put("newPassword", "newpass1").toString();
        mockMvc.perform(put("/api/auth/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(correct))
                .andExpect(status().isOk());
        // 改密后该账号全部会话失效：原 token 401，需用新密码重新登录
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        assertNotEquals("", loginAndGet("chpwd", "newpass1").get("token").asText());
    }

    @Test
    void profileSelfUpdateWithRules() throws Exception {
        newUser("profile", Role.RECTIFIER, "pass123");
        String token = loginAndGet("profile", "pass123").get("token").asText();

        // 改 username + realName 成功，/me 反映
        String body = om.createObjectNode().put("username", "profile2_" + suffix).put("realName", "新名字").toString();
        mockMvc.perform(put("/api/auth/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        String me = mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals("profile2_" + suffix, om.readTree(me).get("data").get("username").asText());
        assertEquals("新名字", om.readTree(me).get("data").get("realName").asText());

        // 用户名与他人重复被拒
        newUser("occupied", Role.INSPECTOR, "pass123");
        String dup = om.createObjectNode().put("username", "occupied_" + suffix).put("realName", "x").toString();
        String resp = mockMvc.perform(put("/api/auth/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(dup))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30002, om.readTree(resp).get("code").asInt());

        // 用户名过短被参数校验拦截
        String short1 = om.createObjectNode().put("username", "ab").put("realName", "x").toString();
        String invalid = mockMvc.perform(put("/api/auth/profile").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(short1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30007, om.readTree(invalid).get("code").asInt());
    }

    @Test
    void rectifierForbiddenOnUserManagement() throws Exception {
        newUser("forbid", Role.RECTIFIER, "pass123");
        String token = loginAndGet("forbid", "pass123").get("token").asText();
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/options").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void roleChangeTakesEffectImmediately() throws Exception {
        Long id = newUser("switch", Role.RECTIFIER, "pass123");
        String token = loginAndGet("switch", "pass123").get("token").asText();
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        // DB 改角色 → 同一 token 立即获得检查人权限（StpInterface 实时查库）
        User update = new User();
        update.setId(id);
        update.setRole(Role.INSPECTOR.getCode());
        userMapper.updateById(update);
        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
