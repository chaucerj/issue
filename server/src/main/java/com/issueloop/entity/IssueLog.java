package com.issueloop.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("issue_log")
public class IssueLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long issueId;

    private Long operatorId;

    /** 操作人姓名快照（审计不可变，不 join 实时名） */
    private String operatorName;

    /** {@link com.issueloop.enums.LogAction} code */
    private Integer action;

    /** 登记时为 NULL */
    private Integer fromStatus;

    /** 修改时限(6)时为 NULL */
    private Integer toStatus;

    /** 退回(5)时应用层必填 */
    private String comment;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
