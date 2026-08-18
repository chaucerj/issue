package com.issueloop;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.issueloop.entity.Issue;
import com.issueloop.entity.IssueLog;
import com.issueloop.entity.User;
import com.issueloop.enums.Severity;
import com.issueloop.mapper.IssueLogMapper;
import com.issueloop.mapper.IssueMapper;
import com.issueloop.mapper.UserMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 问题登记与整改单生成：校验、事务写入（issue + 登记日志）、基础列表。
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/test-issue.db")
@AutoConfigureMockMvc
class IssueFlowTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserMapper userMapper;
    @Autowired IssueMapper issueMapper;
    @Autowired IssueLogMapper issueLogMapper;
    final ObjectMapper om = new ObjectMapper();

    static String suffix;
    static String inspectorToken;
    static Long inspectorId;
    static Long rectifier1Id;

    @BeforeAll
    static void init() {
        suffix = String.valueOf(System.currentTimeMillis());
    }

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

    private User userByName(String username) {
        return userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
    }

    /** 懒加载种子账号 id（测试方法执行顺序不保证，不能依赖别的用例先跑 registerBody） */
    private void initIds() {
        if (inspectorId == null || rectifier1Id == null) {
            inspectorId = userByName("inspector").getId();
            rectifier1Id = userByName("rectifier1").getId();
        }
    }

    private ObjectNode registerBody() {
        initIds();
        return om.createObjectNode()
                .put("title", "登记测试_" + suffix)
                .put("description", "问题描述：用于登记流程验证")
                .put("severity", 2)
                .put("assigneeId", rectifier1Id)
                .put("deadline", LocalDate.now().plusDays(3).toString());
    }

    private JsonNode register(JsonNode body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/issues").header("Authorization", "Bearer " + inspectorToken())
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andReturn();
        return om.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void registerCreatesIssueAndLog() throws Exception {
        JsonNode resp = register(registerBody());
        assertEquals(0, resp.get("code").asInt());
        JsonNode data = resp.get("data");
        long issueId = data.get("id").asLong();
        assertTrue(issueId > 0);
        assertEquals(1, data.get("status").asInt(), "登记后状态应为待整改");
        assertEquals("检查人甲", data.get("inspectorName").asText());
        assertEquals("整改人甲", data.get("assigneeName").asText());
        assertFalse(data.get("overdue").asBoolean());

        // 同事务写入登记日志：恰好 1 条，action=1，from=null，to=1，操作人快照
        var logs = issueLogMapper.selectList(new LambdaQueryWrapper<IssueLog>().eq(IssueLog::getIssueId, issueId));
        assertEquals(1, logs.size());
        IssueLog logEntry = logs.get(0);
        assertEquals(1, logEntry.getAction());
        assertNull(logEntry.getFromStatus());
        assertEquals(1, logEntry.getToStatus());
        assertEquals(inspectorId, logEntry.getOperatorId());
        assertEquals("检查人甲", logEntry.getOperatorName());

        // update_time 首次写入（登记即首次状态变化）
        Issue issue = issueMapper.selectById(issueId);
        assertEquals(data.get("updateTime").asText().replace("T", " ").substring(0, 19),
                issue.getUpdateTime().toString().replace("T", " ").substring(0, 19));
    }

    @Test
    void registerRejectsInspectorAsAssignee() throws Exception {
        JsonNode resp = register(registerBody().put("assigneeId", inspectorId));
        assertEquals(30007, resp.get("code").asInt());
        assertTrue(resp.get("message").asText().contains("整改人"));
    }

    @Test
    void registerRejectsUnknownAssignee() throws Exception {
        JsonNode resp = register(registerBody().put("assigneeId", 999999L));
        assertEquals(30007, resp.get("code").asInt());
    }

    @Test
    void registerRejectsPastDeadline() throws Exception {
        JsonNode resp = register(registerBody().put("deadline", LocalDate.now().minusDays(1).toString()));
        assertEquals(30007, resp.get("code").asInt());
    }

    @Test
    void registerRejectsBlankTitle() throws Exception {
        JsonNode resp = register(registerBody().put("title", ""));
        assertEquals(30007, resp.get("code").asInt());
    }

    @Test
    void rectifierCannotRegister() throws Exception {
        String body = om.createObjectNode().put("username", "rectifier1").put("password", "123456").toString();
        String token = om.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data").get("token").asText();
        mockMvc.perform(post("/api/issues").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(registerBody().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void pageShowsNamesAndOverdueFlag() throws Exception {
        // 造数：一条昨天截止（应超期）、一条明天截止（不超期）
        insertIssue(LocalDate.now().minusDays(1), "过期问题_" + suffix);
        insertIssue(LocalDate.now().plusDays(1), "未过期问题_" + suffix);

        String resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + inspectorToken())
                        .param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode records = om.readTree(resp).get("data").get("records");
        assertTrue(records.size() >= 2);

        JsonNode overdueRow = null;
        JsonNode okRow = null;
        for (JsonNode r : records) {
            if (r.get("title").asText().equals("过期问题_" + suffix)) overdueRow = r;
            if (r.get("title").asText().equals("未过期问题_" + suffix)) okRow = r;
        }
        assertTrue(overdueRow != null && overdueRow.get("overdue").asBoolean(), "过期未关闭问题应标记超期");
        assertTrue(okRow != null && !okRow.get("overdue").asBoolean());
        assertEquals("检查人甲", overdueRow.get("inspectorName").asText());
        assertEquals("整改人甲", overdueRow.get("assigneeName").asText());
    }

    private void insertIssue(LocalDate deadline, String title) {
        initIds();
        Issue issue = new Issue();
        issue.setTitle(title);
        issue.setDescription("测试造数");
        issue.setSeverity(Severity.NORMAL.getCode());
        issue.setStatus(1);
        issue.setInspectorId(inspectorId);
        issue.setAssigneeId(rectifier1Id);
        issue.setDeadline(deadline);
        issueMapper.insert(issue);
    }
}
