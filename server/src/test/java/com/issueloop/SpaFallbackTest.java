package com.issueloop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SPA 深链回退：非 /api 且非静态资源路径 → index.html；/api 未命中 → 404。
 * （测试环境 classpath:/static 为空，回退 index.html 不存在时表现为 404，
 *   因此这里只断言 /api/** 仍由控制器优先处理且不落入资源链。）
 */
@SpringBootTest
@AutoConfigureMockMvc
class SpaFallbackTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void apiRoutesNotSwallowedBySpaFallback() throws Exception {
        // 已存在的控制器路由正常
        mockMvc.perform(get("/api/ping")).andExpect(status().isOk());
        // API 前缀未命中：登录门先拦（401），绝不落入 SPA 回退（回退会 200 返回 HTML）
        mockMvc.perform(get("/api/nonexistent")).andExpect(status().isUnauthorized());
    }
}
