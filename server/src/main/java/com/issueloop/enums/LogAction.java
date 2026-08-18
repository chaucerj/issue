package com.issueloop.enums;

import lombok.Getter;

/**
 * 问题日志动作类型。
 */
@Getter
public enum LogAction {

    REGISTER(1, "登记"),
    ACCEPT(2, "接收"),
    SUBMIT(3, "提交整改"),
    APPROVE(4, "验证通过"),
    REJECT(5, "退回"),
    CHANGE_DEADLINE(6, "修改时限"),
    EDIT(7, "编辑"),
    CLOSE(8, "关单");

    private final int code;
    private final String desc;

    LogAction(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static LogAction fromCode(Integer code) {
        for (LogAction a : values()) {
            if (a.code == code) {
                return a;
            }
        }
        throw new IllegalArgumentException("未知日志动作 code: " + code);
    }
}
