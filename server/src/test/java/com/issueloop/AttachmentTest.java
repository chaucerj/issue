package com.issueloop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.issueloop.entity.User;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.issueloop.mapper.UserMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 附件：随操作上传（登记/接收）、归属日志、下载内容一致、大小/类型限制、匿名拒绝。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AttachmentTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserMapper userMapper;
    final ObjectMapper om = new ObjectMapper();

    static String suffix;
    static String inspectorToken;
    static String rectifierToken;
    static Long rectifier1Id;
    static String uploadDir;

    @org.springframework.test.context.DynamicPropertySource
    static void props(org.springframework.test.context.DynamicPropertyRegistry registry) {
        long ts = System.currentTimeMillis();
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:target/test-att-" + ts + ".db");
        uploadDir = "target/test-uploads-" + ts;
        registry.add("app.upload-dir", () -> uploadDir);
    }

    @BeforeAll
    static void init() {
        suffix = String.valueOf(System.currentTimeMillis());
    }

    private MockMultipartHttpServletRequestBuilder registerBuilder(MockMultipartFile... files) {
        var b = (MockMultipartHttpServletRequestBuilder) multipart("/api/issues");
        b.param("title", "附件测试_" + suffix)
                .param("description", "附件流程验证")
                .param("severity", "2")
                .param("assigneeId", String.valueOf(rectifier1Id))
                .param("deadline", LocalDate.now().plusDays(5) + " 18:00:00");
        for (MockMultipartFile f : files) {
            b.file(f);
        }
        return b;
    }

    @Test
    void fullFlow() throws Exception {
        inspectorToken = token("inspector");
        rectifierToken = token("rectifier1");
        rectifier1Id = userMapper.selectOne(new LambdaQueryWrapper<User>().eq(User::getUsername, "rectifier1")).getId();

        byte[] png = "fake-png-bytes-89504e47".getBytes();
        byte[] txt = "整改说明文字附件内容".getBytes();
        MockMultipartFile file1 = new MockMultipartFile("files", "现场照片.png", "image/png", png);
        MockMultipartFile file2 = new MockMultipartFile("files", "说明.txt", "text/plain", txt);

        JsonNode resp = om.readTree(mockMvc.perform(registerBuilder(file1, file2)
                        .header("Authorization", "Bearer " + inspectorToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(0, resp.get("code").asInt());
        long issueId = resp.get("data").get("id").asLong();

        // 详情：登记附件 2 条；登记日志条目也挂 2 条
        JsonNode detail = detail(issueId, inspectorToken);
        assertEquals(2, detail.get("attachments").size());
        JsonNode registerLog = findLogByAction(detail, 1);
        assertEquals(2, registerLog.get("attachments").size());
        long attId1 = detail.get("attachments").get(0).get("id").asLong();

        // 接收时带 1 个佐证附件 → 归属接收日志
        MockMultipartFile file3 = new MockMultipartFile("files", "接单确认.txt", "text/plain", "ok".getBytes());
        mockMvc.perform(multipart("/api/issues/" + issueId + "/accept")
                        .param("comment", "已收到")
                        .file(file3)
                        .header("Authorization", "Bearer " + rectifierToken))
                .andExpect(status().isOk());
        JsonNode acceptLog = findLogByAction(detail(issueId, inspectorToken), 2);
        assertEquals(1, acceptLog.get("attachments").size());
        long attId3 = acceptLog.get("attachments").get(0).get("id").asLong();

        // 下载/预览：内容一致；inline 与 attachment disposition；匿名 401
        byte[] got = mockMvc.perform(get("/api/attachments/" + attId1)
                        .header("Authorization", "Bearer " + inspectorToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(png, got);

        MvcResult download = mockMvc.perform(get("/api/attachments/" + attId1 + "?download=true")
                        .header("Authorization", "Bearer " + inspectorToken))
                .andExpect(status().isOk()).andReturn();
        assertTrue(download.getResponse().getHeader("Content-Disposition").contains("attachment"));
        assertTrue(download.getResponse().getHeader("Content-Disposition").contains("filename*"));

        mockMvc.perform(get("/api/attachments/" + attId1))
                .andExpect(status().isUnauthorized());

        // 落盘存在 3 个文件
        assertEquals(3, Files.list(Path.of(uploadDir)).count());

        // 白名单外类型 → 30008，无文件无元数据
        MockMultipartFile exe = new MockMultipartFile("files", "恶意.exe", "application/x-msdownload", "MZ".getBytes());
        JsonNode badType = om.readTree(mockMvc.perform(multipart("/api/issues/" + issueId + "/submit")
                        .file(exe).header("Authorization", "Bearer " + rectifierToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(30008, badType.get("code").asInt());
        // 状态未变（校验先于流转）
        assertEquals(2, detail(issueId, inspectorToken).get("status").asInt());

        // 超 10MB → 30008
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        MockMultipartFile bigFile = new MockMultipartFile("files", "超大.png", "image/png", big);
        JsonNode oversize = om.readTree(mockMvc.perform(multipart("/api/issues/" + issueId + "/submit")
                        .file(bigFile).header("Authorization", "Bearer " + rectifierToken))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertEquals(30008, oversize.get("code").asInt());

        // 超限/坏类型后无新增文件（仍 3 个）
        assertEquals(3, Files.list(Path.of(uploadDir)).count());
    }

    private String token(String username) throws Exception {
        String body = om.createObjectNode().put("username", username).put("password", "123456").toString();
        return om.readTree(mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("data").get("token").asText();
    }

    private JsonNode detail(long id, String token) throws Exception {
        return om.readTree(mockMvc.perform(get("/api/issues/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("data");
    }

    private JsonNode findLogByAction(JsonNode detail, int action) {
        for (JsonNode log : detail.get("logs")) {
            if (log.get("action").asInt() == action) {
                return log;
            }
        }
        throw new AssertionError("log action=" + action + " not found");
    }
}
