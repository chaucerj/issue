package com.issueloop.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("issue")
public class Issue {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String description;

    /** {@link com.issueloop.enums.Severity} code */
    private Integer severity;

    /** {@link com.issueloop.enums.IssueStatus} code */
    private Integer status;

    /** 登记人（检查人） */
    private Long inspectorId;

    /** 被指派整改人 */
    private Long assigneeId;

    /** 整改截止日期 'yyyy-MM-dd' */
    private LocalDate deadline;

    /** 登记时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 仅状态变更时更新（登记为首次）；不用自动填充，由 Service 在状态迁移时显式写入 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime updateTime;
}
