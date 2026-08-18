package com.issueloop.service.impl;

import com.issueloop.common.BusinessException;
import com.issueloop.common.ErrorCode;
import com.issueloop.dto.issue.AttachmentDTO;
import com.issueloop.entity.Attachment;
import com.issueloop.entity.Issue;
import com.issueloop.entity.User;
import com.issueloop.enums.Role;
import com.issueloop.mapper.AttachmentMapper;
import com.issueloop.mapper.IssueMapper;
import com.issueloop.mapper.UserMapper;
import com.issueloop.service.AttachmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 附件：白名单 + ≤10MB，UUID 存 upload-dir，元数据入库（调用方事务内）。
 * 落盘失败或调用方事务回滚时清理已写文件，避免孤儿文件。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttachmentServiceImpl implements AttachmentService {

    /** 扩展名白名单：图片 + pdf/word/excel/txt */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "bmp",
            "pdf", "doc", "docx", "xls", "xlsx", "txt");

    private static final long MAX_SIZE_BYTES = 10 * 1024 * 1024;

    private final AttachmentMapper attachmentMapper;
    private final IssueMapper issueMapper;
    private final UserMapper userMapper;

    @Value("${app.upload-dir:./data/uploads}")
    private String uploadDir;

    @Override
    public List<Attachment> saveFiles(Long issueId, Long logId, Long uploaderId, List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        List<Path> written = new ArrayList<>();
        try {
            Path dir = Path.of(uploadDir);
            Files.createDirectories(dir);
            List<Attachment> saved = new ArrayList<>();
            for (MultipartFile file : files) {
                if (file == null || file.isEmpty()) {
                    continue;
                }
                validate(file);
                String original = StringUtils.hasText(file.getOriginalFilename()) ? file.getOriginalFilename() : "file";
                String ext = extension(original);
                String stored = UUID.randomUUID() + "." + ext;
                Path target = dir.resolve(stored);
                file.transferTo(target);   // MultipartFile 已落盘到临时位置时为移动，否则复制
                written.add(target);
                registerRollbackCleanup(target);

                Attachment att = new Attachment();
                att.setIssueId(issueId);
                att.setLogId(logId);
                att.setOriginalName(original);
                att.setStoredName(stored);
                att.setFileSize(file.getSize());
                att.setContentType(file.getContentType());
                att.setUploaderId(uploaderId);
                attachmentMapper.insert(att);
                saved.add(att);
                log.info("附件保存: id={}, issueId={}, logId={}, name={}, size={}",
                        att.getId(), issueId, logId, original, file.getSize());
            }
            return saved;
        } catch (BusinessException e) {
            cleanup(written);
            throw e;
        } catch (IOException e) {
            cleanup(written);
            log.error("附件落盘失败: issueId={}", issueId, e);
            throw new BusinessException(ErrorCode.ATTACHMENT_REJECTED, "附件保存失败");
        }
    }

    @Override
    public List<AttachmentDTO> listByIssue(Long issueId) {
        return attachmentMapper.selectList(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<Attachment>()
                                .eq(Attachment::getIssueId, issueId)
                                .orderByAsc(Attachment::getId))
                .stream().map(this::toDto).toList();
    }

    @Override
    public Attachment load(Long attachmentId, Long operatorId) {
        Attachment att = attachmentMapper.selectById(attachmentId);
        if (att == null) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND);
        }
        User operator = userMapper.selectById(operatorId);
        if (operator == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        Issue issue = issueMapper.selectById(att.getIssueId());
        if (operator.getRole() == Role.RECTIFIER.getCode()
                && (issue == null || !operator.getId().equals(issue.getAssigneeId()))) {
            // 数据隔离：他人问题的附件对整改人不可见（同 detail()，不泄露存在性）
            throw new BusinessException(ErrorCode.ISSUE_NOT_FOUND);
        }
        return att;
    }

    @Override
    public Resource loadAsResource(Attachment attachment) {
        Path path = Path.of(uploadDir).resolve(attachment.getStoredName());
        if (!Files.exists(path)) {
            throw new BusinessException(ErrorCode.ATTACHMENT_REJECTED, "附件文件缺失");
        }
        return new FileSystemResource(path);
    }

    private void validate(MultipartFile file) {
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new BusinessException(ErrorCode.ATTACHMENT_REJECTED, "附件「" + file.getOriginalFilename() + "」超过 10MB 限制");
        }
        String ext = extension(file.getOriginalFilename() == null ? "" : file.getOriginalFilename());
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BusinessException(ErrorCode.ATTACHMENT_REJECTED,
                    "附件「" + file.getOriginalFilename() + "」类型不允许（仅支持图片/pdf/word/excel/txt）");
        }
    }

    private String extension(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot >= 0 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    /** 每写一个文件即注册：元数据入库失败、调用方后续失败或提交失败回滚时，由 afterCompletion 删文件 */
    private void registerRollbackCleanup(Path file) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                    cleanup(List.of(file));
                }
            }
        });
    }

    private void cleanup(List<Path> written) {
        for (Path p : written) {
            try {
                Files.deleteIfExists(p);
            } catch (IOException ignore) {
                // 清理失败仅记录，不掩盖原始异常
                log.warn("临时附件清理失败: {}", p);
            }
        }
    }

    private AttachmentDTO toDto(Attachment a) {
        AttachmentDTO dto = new AttachmentDTO();
        dto.setId(a.getId());
        dto.setLogId(a.getLogId());
        dto.setOriginalName(a.getOriginalName());
        dto.setFileSize(a.getFileSize());
        dto.setContentType(a.getContentType());
        dto.setUploaderId(a.getUploaderId());
        dto.setCreateTime(a.getCreateTime());
        return dto;
    }
}
