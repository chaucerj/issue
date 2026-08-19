package com.issueloop.dto.issue;

import lombok.Data;

/**
 * 列表查询条件（sortField 为白名单键，由 Service 映射为实体列，防注入）。
 */
@Data
public class IssueQuery {

    private Integer status;
    private Integer severity;
    private Long assigneeId;
    private Boolean overdue;
    private String keyword;
    /** 排序字段（白名单键，Service 映射为实体字段方法引用） */
    private String sortField;
    /** 升序=true / 降序=false；缺省按降序 */
    private Boolean asc;
}
