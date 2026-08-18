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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 问题登记与状态机：校验、事务写入、列表筛选/排序、详情。
 * 每次运行使用独立 SQLite 文件（target/ 下，gitignore），避免跨运行数据累计破坏计数断言。
 */
@SpringBootTest
@AutoConfigureMockMvc
class IssueFlowTest {

    @org.springframework.test.context.DynamicPropertySource
    static void freshDb(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> "jdbc:sqlite:target/test-issue-" + System.currentTimeMillis() + ".db");
    }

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
                .put("deadline", LocalDate.now().plusDays(3) + " 18:00:00");
    }

    private JsonNode register(JsonNode body) throws Exception {
        var builder = (org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder)
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/issues");
        body.fields().forEachRemaining(e -> builder.param(e.getKey(), e.getValue().asText()));
        MvcResult result = mockMvc.perform(builder.header("Authorization", "Bearer " + inspectorToken()))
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

        // modify_time 首次写入（登记即首次状态变化）；实体 toString 秒为 0 时省略 :ss，故按 JSON 格式解析比较
        Issue issue = issueMapper.selectById(issueId);
        assertEquals(LocalDateTime.parse(data.get("modifyTime").asText(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")),
                issue.getModifyTime());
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
        assertEquals(30010, resp.get("code").asInt(), "未知整改人 → 用户不存在");
    }

    @Test
    void registerRejectsPastDeadline() throws Exception {
        JsonNode resp = register(registerBody().put("deadline", LocalDate.now().minusDays(1) + " 00:00:00"));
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
        var rb = (org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder)
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/issues");
        registerBody().fields().forEachRemaining(e -> rb.param(e.getKey(), e.getValue().asText()));
        mockMvc.perform(rb.header("Authorization", "Bearer " + token))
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
        // 时限精确到秒：造数按当天 12:00 计
        java.time.LocalDateTime deadlineAt = deadline.atTime(12, 0);
        Issue issue = new Issue();
        issue.setTitle(title);
        issue.setDescription("测试造数");
        issue.setSeverity(Severity.NORMAL.getCode());
        issue.setStatus(1);
        issue.setInspectorId(inspectorId);
        issue.setAssigneeId(rectifier1Id);
        issue.setDeadline(deadlineAt);
        issueMapper.insert(issue);
    }

    // ========== 3.2 状态机流转 ==========

    private String tokenFor(String username) throws Exception {
        String body = om.createObjectNode().put("username", username).put("password", "123456").toString();
        return om.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data").get("token").asText();
    }

    /** 走登记 API 建一条指派给 rectifier1 的问题，返回 issueId */
    private long newIssue(String title) throws Exception {
        JsonNode resp = register(registerBody().put("title", title).put("deadline", LocalDate.now().plusDays(7) + " 18:00:00"));
        return resp.get("data").get("id").asLong();
    }

    private JsonNode action(String token, long issueId, String verb, JsonNode body) throws Exception {
        var builder = (org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder)
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/issues/" + issueId + "/" + verb);
        if (body != null && body.hasNonNull("comment")) {
            builder.param("comment", body.get("comment").asText());
        }
        MvcResult result = mockMvc.perform(builder.header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn();
        return om.readTree(result.getResponse().getContentAsString());
    }

    private JsonNode commentBody(String comment) {
        return om.createObjectNode().put("comment", comment);
    }

    @Test
    void fullLifecycleHappyPath() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        long id = newIssue("全链路_" + suffix);

        assertEquals(2, action(t1, id, "accept", commentBody("已收到，开始整改")).get("data").get("status").asInt());
        assertEquals(3, action(t1, id, "submit", commentBody("已清理完毕，附现场照片说明")).get("data").get("status").asInt());
        JsonNode closed = action(ti, id, "approve", commentBody("验证通过"));
        assertEquals(4, closed.get("data").get("status").asInt());
        assertFalse(closed.get("data").get("overdue").asBoolean());

        var logs = issueLogMapper.selectList(new LambdaQueryWrapper<IssueLog>()
                .eq(IssueLog::getIssueId, id).orderByAsc(IssueLog::getId));
        assertEquals(4, logs.size());
        int[] actions = logs.stream().mapToInt(IssueLog::getAction).toArray();
        assertArrayEquals(new int[]{1, 2, 3, 4}, actions);
        assertArrayEquals(new Integer[]{null, 1, 2, 3}, logs.stream().map(IssueLog::getFromStatus).toArray(Integer[]::new));
        assertArrayEquals(new Integer[]{1, 2, 3, 4}, logs.stream().map(IssueLog::getToStatus).toArray(Integer[]::new));
        // 操作人快照：登记/通过=检查人甲，接收/提交=整改人甲
        assertEquals("检查人甲", logs.get(0).getOperatorName());
        assertEquals("整改人甲", logs.get(1).getOperatorName());
        assertEquals("检查人甲", logs.get(3).getOperatorName());
    }

    @Test
    void rejectRequiresCommentAndLoopBack() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        long id = newIssue("退回链路_" + suffix);
        action(t1, id, "accept", null);
        action(t1, id, "submit", commentBody("第一次提交"));

        // 退回缺意见被拒，状态不变
        assertEquals(30006, action(ti, id, "reject", commentBody(" ")).get("code").asInt());
        assertEquals(3, issueMapper.selectById(id).getStatus());

        JsonNode rejected = action(ti, id, "reject", commentBody("现场照片与描述不符，请补充整改后重传"));
        assertEquals(2, rejected.get("data").get("status").asInt());

        // 原整改人继续整改，重新提交后再通过
        action(t1, id, "submit", commentBody("二次整改完成"));
        assertEquals(4, action(ti, id, "approve", null).get("data").get("status").asInt());

        var logs = issueLogMapper.selectList(new LambdaQueryWrapper<IssueLog>()
                .eq(IssueLog::getIssueId, id).orderByAsc(IssueLog::getId));
        assertEquals(6, logs.size());
        assertEquals(5, logs.get(3).getAction());
        assertEquals(3, logs.get(3).getFromStatus());
        assertEquals(2, logs.get(3).getToStatus());
        assertTrue(logs.get(3).getComment().contains("照片与描述不符"));
    }

    @Test
    void illegalTransitionsRejected() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        long id = newIssue("非法流转_" + suffix);

        // 待整改状态下直接提交 / 直接通过 → 30004
        assertEquals(30004, action(t1, id, "submit", null).get("code").asInt());
        assertEquals(30004, action(ti, id, "approve", null).get("code").asInt());

        action(t1, id, "accept", null);
        // 重复接收 → 30004
        assertEquals(30004, action(t1, id, "accept", null).get("code").asInt());
        // 整改中不能直接通过
        assertEquals(30004, action(ti, id, "approve", null).get("code").asInt());

        action(t1, id, "submit", null);
        action(ti, id, "approve", null);
        // 已关闭后一切流转拒绝
        assertEquals(30004, action(t1, id, "accept", null).get("code").asInt());
        assertEquals(30004, action(ti, id, "reject", commentBody("关闭后不可退回")).get("code").asInt());
    }

    @Test
    void ownershipEnforcedOnAssigneeActions() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        String t2 = tokenFor("rectifier2");
        long id = newIssue("归属校验_" + suffix);

        // 非被指派整改人（rectifier2）接收 → 30005
        assertEquals(30005, action(t2, id, "accept", null).get("code").asInt());
        // 检查人也不是被指派整改人 → 30005
        assertEquals(30005, action(ti, id, "accept", null).get("code").asInt());
        // 被指派人本人可以
        assertEquals(2, action(t1, id, "accept", null).get("data").get("status").asInt());
    }

    @Test
    void inspectorOnlyActionsRoleGated() throws Exception {
        String t1 = tokenFor("rectifier1");
        long id = newIssue("角色门_" + suffix);
        action(t1, id, "accept", null);
        action(t1, id, "submit", null);
        // 整改人不能 通过/退回/关单/编辑 → 403（注解角色门）
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/issues/" + id + "/approve").header("Authorization", "Bearer " + t1))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/issues/" + id + "/reject").param("comment", "x")
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/issues/" + id + "/close").header("Authorization", "Bearer " + t1))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/issues/" + id).header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.createObjectNode().put("description", "x").put("severity", 1)
                                .put("deadline", LocalDate.now().plusDays(9) + " 18:00:00").toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void editIssueDetailKeepsStatusAndModifyTime() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        long id = newIssue("编辑前_" + suffix);
        action(t1, id, "accept", null);
        Issue before = issueMapper.selectById(id);

        JsonNode resp = put(ti, id, om.createObjectNode()
                .put("description", "更新后的描述")
                .put("severity", 3)
                .put("deadline", LocalDate.now().plusDays(15) + " 18:00:00"));
        assertEquals(0, resp.get("code").asInt());

        Issue after = issueMapper.selectById(id);
        assertEquals(2, after.getStatus(), "编辑不改状态");
        assertEquals(before.getModifyTime(), after.getModifyTime(), "编辑不更新列表更新时间");
        assertEquals("编辑前_" + suffix, after.getTitle(), "主题不可改，保持原值");
        assertEquals("更新后的描述", after.getDescription());
        assertEquals(3, after.getSeverity());
        assertEquals(LocalDate.now().plusDays(15).atTime(18, 0), after.getDeadline());

        var lastLog = issueLogMapper.selectList(new LambdaQueryWrapper<IssueLog>()
                .eq(IssueLog::getIssueId, id).orderByDesc(IssueLog::getId)).get(0);
        assertEquals(7, lastLog.getAction());
        assertNull(lastLog.getFromStatus());
        assertNull(lastLog.getToStatus());
        assertTrue(lastLog.getComment().contains("描述"));

        // 过去日期被拒；已关闭不可编辑；整改人 403
        assertEquals(30007, put(ti, id, om.createObjectNode()
                .put("description", "x").put("severity", 1)
                .put("deadline", LocalDate.now().minusDays(1) + " 00:00:00")).get("code").asInt());
        action(t1, id, "submit", null);
        action(ti, id, "approve", null);
        assertEquals(30004, put(ti, id, om.createObjectNode()
                .put("description", "y").put("severity", 1)
                .put("deadline", LocalDate.now().plusDays(3) + " 18:00:00")).get("code").asInt());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/issues/" + id).header("Authorization", "Bearer " + t1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.createObjectNode().put("description", "z").put("severity", 1)
                                .put("deadline", LocalDate.now().plusDays(3) + " 18:00:00").toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    void closeIssueFromAnyNonClosedState() throws Exception {
        String ti = inspectorToken();
        long id = newIssue("关单_" + suffix);
        assertEquals(1, issueMapper.selectById(id).getStatus());

        JsonNode resp = action(ti, id, "close", commentBody("误登记，直接关单"));
        assertEquals(0, resp.get("code").asInt());
        assertEquals(4, resp.get("data").get("status").asInt());

        var lastLog = issueLogMapper.selectList(new LambdaQueryWrapper<IssueLog>()
                .eq(IssueLog::getIssueId, id).orderByDesc(IssueLog::getId)).get(0);
        assertEquals(8, lastLog.getAction());
        assertEquals(1, lastLog.getFromStatus());
        assertEquals(4, lastLog.getToStatus());

        // 重复关单 → 30004
        assertEquals(30004, action(ti, id, "close", null).get("code").asInt());
    }

    @Test
    void pageFiltersAndSorts() throws Exception {
        String ti = inspectorToken();
        String t2 = tokenFor("rectifier2");
        long idA = newIssue("筛选甲_" + suffix);                                        // severity2 rectifier1
        JsonNode resp = register(registerBody()
                .put("title", "筛选乙_" + suffix)
                .put("severity", 3)
                .put("assigneeId", userByName("rectifier2").getId())
                .put("deadline", LocalDate.now().plusDays(5) + " 18:00:00"));
        long idB = resp.get("data").get("id").asLong();
        // 造一条超期
        Issue od = new Issue();
        od.setTitle("筛选超期_" + suffix);
        od.setDescription("desc");
        od.setSeverity(1);
        od.setStatus(2);
        od.setInspectorId(inspectorId);
        od.setAssigneeId(rectifier1Id);
        od.setDeadline(java.time.LocalDateTime.now().minusDays(2));
        issueMapper.insert(od);

        // 状态筛选（待整改）：组合唯一关键字避免历史数据干扰
        String p1Resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("status", "1").param("keyword", "筛选甲").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, om.readTree(p1Resp).get("data").get("total").asInt());
        assertEquals(idA, om.readTree(p1Resp).get("data").get("records").get(0).get("id").asLong());
        // 严重程度=3 + 关键字 → 只有乙
        String p2Resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("severity", "3").param("keyword", "筛选乙").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, om.readTree(p2Resp).get("data").get("total").asInt());
        assertEquals(idB, om.readTree(p2Resp).get("data").get("records").get(0).get("id").asLong());
        // 整改人筛选（rectifier2 + 关键字）
        String p3Resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("assigneeId", String.valueOf(userByName("rectifier2").getId()))
                        .param("keyword", "筛选乙").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, om.readTree(p3Resp).get("data").get("total").asInt());
        // 超期筛选 + 关键字 → 命中超期那条
        String p4Resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("overdue", "true").param("keyword", "筛选超期").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(1, om.readTree(p4Resp).get("data").get("total").asInt());
        assertEquals("筛选超期_" + suffix, om.readTree(p4Resp).get("data").get("records").get(0).get("title").asText());
        // 超期=false + 关键字 → 不含超期那条
        String p5Resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("overdue", "false").param("keyword", "筛选超期").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(0, om.readTree(p5Resp).get("data").get("total").asInt());
        // 排序：title 升序第一条 < 最后一条；非法排序字段回退默认不报错
        String sorted = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("sortField", "title").param("sortOrder", "asc").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode recs = om.readTree(sorted).get("data").get("records");
        assertTrue(recs.get(0).get("title").asText().compareTo(recs.get(recs.size() - 1).get("title").asText()) <= 0);
        mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + ti)
                        .param("sortField", "hacker; DROP TABLE issue"))
                .andExpect(status().isOk());
    }

    @Test
    void sortsByInspectorDisplayNameNotId() throws Exception {
        initIds();
        // 造一个 id 更大、显示名字典序更靠前的检查人（"安检查" < "检查人甲"，UTF-8 字节序）
        User lateInspector = new User();
        lateInspector.setUsername("insp-sort-" + suffix);
        lateInspector.setPassword("not-a-login-hash");
        lateInspector.setRealName("安检查");
        lateInspector.setRole(1);
        userMapper.insert(lateInspector);
        assertTrue(lateInspector.getId() > inspectorId, "造数前提：新检查人 id 更大");

        // 同一关键字两条问题：乙的检查人显示名靠前但 id 更大（若按 id 排序则乙在后）
        Issue late = new Issue();
        late.setTitle("人名排序乙_" + suffix);
        late.setDescription("测试造数");
        late.setSeverity(Severity.NORMAL.getCode());
        late.setStatus(1);
        late.setInspectorId(lateInspector.getId());
        late.setAssigneeId(rectifier1Id);
        late.setDeadline(LocalDate.now().plusDays(1).atTime(12, 0));
        issueMapper.insert(late);
        insertIssue(LocalDate.now().plusDays(2), "人名排序甲_" + suffix);

        String resp = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + inspectorToken())
                        .param("sortField", "inspectorName").param("sortOrder", "asc")
                        .param("keyword", "人名排序").param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // 分页语义不受人名排序影响：total 仍正确（count 查询剥离 ORDER BY）
        assertEquals(2, om.readTree(resp).get("data").get("total").asInt());
        JsonNode recs = om.readTree(resp).get("data").get("records");
        assertEquals(2, recs.size());
        assertEquals("人名排序乙_" + suffix, recs.get(0).get("title").asText(), "按显示名排序：安检查应排在检查人甲前");
        assertEquals("安检查", recs.get(0).get("inspectorName").asText());
        assertEquals("检查人甲", recs.get(1).get("inspectorName").asText());
    }

    @Test
    void detailReturnsLogsDescending() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        long id = newIssue("详情_" + suffix);
        action(t1, id, "accept", null);
        action(t1, id, "submit", commentBody("整改完成"));
        action(ti, id, "approve", commentBody("验证通过"));

        JsonNode detail = om.readTree(mockMvc.perform(get("/api/issues/" + id)
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("data");
        assertEquals("详情_" + suffix, detail.get("title").asText());
        assertTrue(detail.get("description").asText().contains("问题描述"));
        assertEquals("整改人甲", detail.get("assigneeName").asText());
        assertEquals(4, detail.get("logs").size());
        assertEquals(4, detail.get("logs").get(0).get("action").asInt(), "倒序：最新在前");
        assertEquals(1, detail.get("logs").get(3).get("action").asInt());
        assertEquals("整改人甲", detail.get("logs").get(1).get("operatorName").asText());
    }

    @Test
    void rectifierOnlySeesOwnAssignments() throws Exception {
        String t1 = tokenFor("rectifier1");
        long mine = newIssue("隔离-甲_" + suffix);
        long others = register(registerBody()
                .put("title", "隔离-乙_" + suffix)
                .put("assigneeId", userByName("rectifier2").getId()))
                .get("data").get("id").asLong();

        // 整改人1：列表只含自己的
        String list = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + t1)
                        .param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String titles = om.readTree(list).get("data").get("records").toString();
        assertTrue(titles.contains("隔离-甲_" + suffix));
        assertFalse(titles.contains("隔离-乙_" + suffix));

        // 伪造 assigneeId 查他人 → 服务端覆写，仍只见自己的
        String spoof = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + t1)
                        .param("assigneeId", String.valueOf(userByName("rectifier2").getId())).param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(om.readTree(spoof).get("data").get("records").toString().contains("隔离-乙_" + suffix));

        // 整改人1 看他人详情 → 30009（不泄露存在性）
        assertEquals(30009, om.readTree(mockMvc.perform(get("/api/issues/" + others)
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("code").asInt());
        // 自己的详情可见
        assertEquals(0, om.readTree(mockMvc.perform(get("/api/issues/" + mine)
                        .header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("code").asInt());

        // 检查人不受影响：两条都可见且可按整改人筛选
        String inspList = mockMvc.perform(get("/api/issues").header("Authorization", "Bearer " + inspectorToken())
                        .param("size", "50"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String inspTitles = om.readTree(inspList).get("data").get("records").toString();
        assertTrue(inspTitles.contains("隔离-甲_" + suffix) && inspTitles.contains("隔离-乙_" + suffix));
    }

    @Test
    void overdueCountsBeforeAcceptanceEvenWhenSubmitted() throws Exception {
        String ti = inspectorToken();
        String t1 = tokenFor("rectifier1");
        long id = newIssue("验收前超时_" + suffix);
        action(t1, id, "accept", null);
        action(t1, id, "submit", commentBody("已按期完成整改"));   // → 待验证（整改完成、验收前）
        assertEquals(3, issueMapper.selectById(id).getStatus());

        // 截止时间改到过去：待验证仍属"验收前"，应判超时
        Issue stale = issueMapper.selectById(id);
        stale.setDeadline(java.time.LocalDateTime.now().minusMinutes(5));
        issueMapper.updateById(stale);
        assertEquals(true, om.readTree(mockMvc.perform(get("/api/issues/" + id)
                        .header("Authorization", "Bearer " + ti))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data").get("overdue").asBoolean());

        // 验收通过后不再超时（超时窗口止于验收关闭）
        action(ti, id, "approve", null);
        assertEquals(false, om.readTree(mockMvc.perform(get("/api/issues/" + id)
                        .header("Authorization", "Bearer " + ti))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data").get("overdue").asBoolean());
    }

    private JsonNode put(String token, long issueId, JsonNode body) throws Exception {
        MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/issues/" + issueId).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andReturn();
        return om.readTree(result.getResponse().getContentAsString());
    }
}
