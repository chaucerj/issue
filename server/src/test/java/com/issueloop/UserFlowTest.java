package com.issueloop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.issueloop.entity.Issue;
import com.issueloop.entity.User;
import com.issueloop.enums.Role;
import com.issueloop.enums.Severity;
import com.issueloop.mapper.IssueMapper;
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

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户管理流（检查人身份）：增改查、重名、参数校验、禁删被引用用户、重置密码。
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/test-user.db")
@AutoConfigureMockMvc
class UserFlowTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserMapper userMapper;
    @Autowired IssueMapper issueMapper;
    @Autowired PasswordHasher passwordHasher;
    private final ObjectMapper om = new ObjectMapper();

    static String suffix;
    static String inspectorToken;

    @BeforeAll
    static void init() {
        suffix = String.valueOf(System.currentTimeMillis());
    }

    /** 每个用例用种子 inspector 登录拿 token */
    private String inspectorToken() throws Exception {
        if (inspectorToken != null) {
            return inspectorToken;
        }
        String body = om.createObjectNode().put("username", "inspector").put("password", "123456").toString();
        MvcResult result = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        inspectorToken = om.readTree(result.getResponse().getContentAsString()).get("data").get("token").asText();
        return inspectorToken;
    }

    private ObjectNode createBody(String prefix) {
        return om.createObjectNode()
                .put("username", prefix + "_" + suffix)
                .put("password", "pass123456")
                .put("realName", prefix)
                .put("role", 2);
    }

    private JsonNode createUser(String prefix) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users").header("Authorization", "Bearer " + inspectorToken())
                        .contentType(MediaType.APPLICATION_JSON).content(createBody(prefix).toString()))
                .andExpect(status().isOk()).andReturn();
        return om.readTree(result.getResponse().getContentAsString()).get("data");
    }

    @Test
    void createDuplicateUpdateAndQuery() throws Exception {
        JsonNode created = createUser("crud");
        assertEquals(2, created.get("role").asInt());
        assertTrue(created.get("id").asLong() > 0);

        // 重名被拒
        String dup = mockMvc.perform(post("/api/users").header("Authorization", "Bearer " + inspectorToken())
                        .contentType(MediaType.APPLICATION_JSON).content(createBody("crud").toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30002, om.readTree(dup).get("code").asInt());

        // 编辑：改姓名与角色
        ObjectNode update = om.createObjectNode().put("realName", "crud改").put("role", 1);
        String updated = mockMvc.perform(put("/api/users/" + created.get("id").asLong())
                        .header("Authorization", "Bearer " + inspectorToken())
                        .contentType(MediaType.APPLICATION_JSON).content(update.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, om.readTree(updated).get("data").get("role").asInt());

        // 分页列表 keyword 命中 + 角色筛选
        String page = mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + inspectorToken())
                        .param("keyword", "crud_" + suffix).param("role", "1").param("size", "10"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode records = om.readTree(page).get("data").get("records");
        assertEquals(1, records.size());

        // options 下拉按角色过滤
        String options = mockMvc.perform(get("/api/users/options").header("Authorization", "Bearer " + inspectorToken())
                        .param("role", "2"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        om.readTree(options).get("data").forEach(n -> assertEquals(2, n.get("role").asInt()));
    }

    @Test
    void invalidRoleRejectedByValidation() throws Exception {
        ObjectNode body = createBody("badrole").put("role", 3);
        String resp = mockMvc.perform(post("/api/users").header("Authorization", "Bearer " + inspectorToken())
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30007, om.readTree(resp).get("code").asInt());
    }

    @Test
    void deleteUserBlockedWhenReferencedByIssue() throws Exception {
        JsonNode user = createUser("delref");
        Long userId = user.get("id").asLong();

        // 造一条引用该用户的问题（作为整改人）
        Issue issue = new Issue();
        issue.setTitle("引用测试");
        issue.setDescription("用于禁删校验");
        issue.setSeverity(Severity.NORMAL.getCode());
        issue.setStatus(1);
        issue.setInspectorId(1L);
        issue.setAssigneeId(userId);
        issue.setDeadline(LocalDate.now().plusDays(3).atStartOfDay());
        issueMapper.insert(issue);

        String blocked = mockMvc.perform(delete("/api/users/" + userId).header("Authorization", "Bearer " + inspectorToken()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(30003, om.readTree(blocked).get("code").asInt());

        // 解除引用后可删
        issueMapper.deleteById(issue.getId());
        mockMvc.perform(delete("/api/users/" + userId).header("Authorization", "Bearer " + inspectorToken()))
                .andExpect(status().isOk());
    }

    @Test
    void resetPasswordToDefaultThenLogin() throws Exception {
        JsonNode user = createUser("resetpwd");
        // 该用户先登录拿旧 token
        String oldLogin = om.createObjectNode().put("username", "resetpwd_" + suffix).put("password", "pass123456").toString();
        String oldToken = om.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(oldLogin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data").get("token").asText();

        mockMvc.perform(put("/api/users/" + user.get("id").asLong() + "/reset-password")
                        .header("Authorization", "Bearer " + inspectorToken()))
                .andExpect(status().isOk());

        // 被重置账号旧会话立即失效
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());

        // 默认密码可登录
        String login = om.createObjectNode().put("username", "resetpwd_" + suffix).put("password", "123456").toString();
        String resp = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(0, om.readTree(resp).get("code").asInt());
    }
}
