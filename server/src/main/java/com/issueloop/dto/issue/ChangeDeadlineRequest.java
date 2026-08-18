package com.issueloop.dto.issue;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

@Data
public class ChangeDeadlineRequest {

    @NotNull(message = "整改截止日期必填")
    private LocalDate deadline;
}
