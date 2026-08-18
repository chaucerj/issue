package com.issueloop.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.issueloop.entity.Attachment;
import com.issueloop.service.AttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 附件查看：默认 inline（图片浏览器直接预览），?download=true 时附件下载（RFC 5987 文件名）。
 */
@RestController
@RequestMapping("/api/attachments")
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    @SaCheckLogin
    @GetMapping("/{id}")
    public ResponseEntity<Resource> view(@PathVariable Long id,
                                         @RequestParam(required = false, defaultValue = "false") boolean download) {
        Attachment att = attachmentService.load(id, StpUtil.getLoginIdAsLong());
        Resource resource = attachmentService.loadAsResource(att);

        ContentDisposition disposition = download
                ? ContentDisposition.attachment().filename(att.getOriginalName(), StandardCharsets.UTF_8).build()
                : ContentDisposition.inline().filename(att.getOriginalName(), StandardCharsets.UTF_8).build();

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (att.getContentType() != null) {
            try {
                mediaType = MediaType.parseMediaType(att.getContentType());
            } catch (Exception ignore) {
                // 非法 content-type 回退为流
            }
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaType)
                .body(resource);
    }
}
