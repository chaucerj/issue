package com.issueloop.enums;

import lombok.Getter;

/**
 * 问题状态机：待整改(1)→接收→整改中(2)→提交→待验证(3)→通过→已关闭(4)；退回 3→2。
 */
@Getter
public enum IssueStatus {

    PENDING_RECTIFY(1, "待整改"),
    RECTIFYING(2, "整改中"),
    PENDING_VERIFY(3, "待验证"),
    CLOSED(4, "已关闭");

    private final int code;
    private final String desc;

    IssueStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static IssueStatus fromCode(Integer code) {
        for (IssueStatus s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知问题状态 code: " + code);
    }
}
