package com.issueloop.service;

import com.issueloop.dto.issue.AttachmentDTO;
import com.issueloop.entity.Attachment;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface AttachmentService {

    /** 校验并保存附件（落盘 + 元数据入库）。供动作事务内调用；失败时清理已写文件并抛 30008。 */
    List<Attachment> saveFiles(Long issueId, Long logId, Long uploaderId, List<MultipartFile> files);

    /** 按问题加载全部附件并按 logId 分组视图：List<AttachmentDTO>（附件归属哪次操作由 logId 表达） */
    List<AttachmentDTO> listByIssue(Long issueId);

    /** 加载附件（预览/下载）；整改人仅可访问指派给自己的问题的附件，否则视同不存在 */
    Attachment load(Long attachmentId, Long operatorId);

    Resource loadAsResource(Attachment attachment);
}
