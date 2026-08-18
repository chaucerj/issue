package com.issueloop.dto.issue;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 附件信息（详情/时间线展示用）。
 */
@Data
public class AttachmentDTO {

    private Long id;
    private Long logId;
    private String originalName;
    /** 字节 */
    private Long fileSize;
    private String contentType;
    private Long uploaderId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
}
