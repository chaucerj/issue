package com.issueloop.enums;

import lombok.Getter;

/**
 * 问题严重程度。
 */
@Getter
public enum Severity {

    NORMAL(1, "一般"),
    SERIOUS(2, "严重"),
    URGENT(3, "紧急");

    private final int code;
    private final String desc;

    Severity(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static Severity fromCode(Integer code) {
        for (Severity s : values()) {
            if (s.code == code) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知严重程度 code: " + code);
    }
}
