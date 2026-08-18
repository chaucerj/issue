package com.issueloop.enums;

import lombok.Getter;

/**
 * 用户角色（互斥）。Sa-Token 角色名用 name()，DB 存 int code。
 */
@Getter
public enum Role {

    INSPECTOR(1, "检查人"),
    RECTIFIER(2, "整改人");

    /** Sa-Token 角色名（@SaCheckRole 用） */
    public static final String INSPECTOR_NAME = "INSPECTOR";
    public static final String RECTIFIER_NAME = "RECTIFIER";

    private final int code;
    private final String desc;

    Role(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static Role fromCode(Integer code) {
        for (Role r : values()) {
            if (r.code == code) {
                return r;
            }
        }
        throw new IllegalArgumentException("未知角色 code: " + code);
    }
}
