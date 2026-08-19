package com.issueloop.common;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * /api/** 出入参统一留痕（便于定位问题）：单行记录
 * 方法 + URI + 查询串 + JSON 入参（截断）→ HTTP 状态 + Result.code（非 0 附 message）+ 耗时。
 * 红线：请求体出现密码类字段（login/改密/建用户）整段不落日志；附件接口是二进制流只记状态；
 * 响应只提取 code/message，不回显原文（登录响应含 token），绝不打印密码/token。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApiLoggingFilter extends OncePerRequestFilter {

    /** 文件流接口：出入参均不落 body */
    private static final String BINARY_URI_PREFIX = "/api/attachments/";
    private static final int MAX_BODY_LENGTH = 500;
    /** Spring 7 缓存上限（仅限日志缓存副本，不截断下游读取）：够覆盖截断打印即可 */
    private static final int MAX_CACHED_BODY_BYTES = 8 * 1024;

    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        if (uri.startsWith(BINARY_URI_PREFIX)) {
            long start = System.currentTimeMillis();
            chain.doFilter(request, response);
            log.info("API {} {} (binary) → status={} {}ms", request.getMethod(), uri,
                    response.getStatus(), System.currentTimeMillis() - start);
            return;
        }

        // 只包 JSON 请求：multipart 不能包装（会破坏解析），其业务参数已由 Service 层日志覆盖
        String contentType = request.getContentType();
        boolean jsonBody = contentType != null && contentType.contains(MediaType.APPLICATION_JSON_VALUE);
        ContentCachingRequestWrapper wrappedRequest = jsonBody ? new ContentCachingRequestWrapper(request, MAX_CACHED_BODY_BYTES) : null;
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        long start = System.currentTimeMillis();
        try {
            chain.doFilter(wrappedRequest != null ? wrappedRequest : request, wrappedResponse);
        } finally {
            String detail = Stream.of(requestBody(request, wrappedRequest),
                            "status=" + wrappedResponse.getStatus(),
                            resultOf(wrappedResponse),
                            (System.currentTimeMillis() - start) + "ms")
                    .filter(StringUtils::hasLength)
                    .collect(Collectors.joining(" "));
            log.info("API {} {}{} → {}", request.getMethod(), uri, queryOf(request), detail);
            wrappedResponse.copyBodyToResponse();
        }
    }

    private String queryOf(HttpServletRequest request) {
        return request.getQueryString() != null ? "?" + request.getQueryString() : "";
    }

    private String requestBody(HttpServletRequest request, ContentCachingRequestWrapper wrapped) {
        if (wrapped == null) {
            String ct = request.getContentType();
            return ct != null && ct.startsWith("multipart/") ? "(multipart)" : "";
        }
        byte[] bytes = wrapped.getContentAsByteArray();
        if (bytes.length == 0) {
            return "";
        }
        String raw = new String(bytes, StandardCharsets.UTF_8);
        if (raw.toLowerCase().contains("password")) {
            return "body=<masked>";
        }
        return "body=" + (raw.length() > MAX_BODY_LENGTH ? raw.substring(0, MAX_BODY_LENGTH) + "…" : raw);
    }

    private String resultOf(ContentCachingResponseWrapper response) {
        byte[] bytes = response.getContentAsByteArray();
        String contentType = response.getContentType();
        if (bytes.length == 0 || contentType == null || !contentType.contains(MediaType.APPLICATION_JSON_VALUE)) {
            return "";
        }
        try {
            JsonNode envelope = objectMapper.readTree(bytes);
            int code = envelope.path("code").asInt(-1);
            if (code < 0) {
                return "";
            }
            return code == 0 ? "code=0"
                    : "code=" + code + (envelope.hasNonNull("message") ? " msg=" + envelope.get("message").asText() : "");
        } catch (JacksonException e) {
            return "";
        }
    }
}
