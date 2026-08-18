package com.issueloop.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.issueloop.dto.issue.IssueListDTO;
import com.issueloop.entity.Issue;

public interface IssueMapper extends BaseMapper<Issue> {

    /** 列表分页（join 双 user 取名），SQL 见 resources/mapper/IssueMapper.xml；筛选/排序 3.3 扩展 */
    Page<IssueListDTO> selectIssuePage(Page<IssueListDTO> page);
}
