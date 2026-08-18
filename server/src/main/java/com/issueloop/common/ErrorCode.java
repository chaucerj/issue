package com.issueloop.common;

import lombok.Getter;

/**
 * 错误码分段：10xxx 系统 / 20xxx 认证权限 / 30xxx 业务。
 */
@Getter
public enum ErrorCode {

    SYSTEM_ERROR(10000, "系统异常，请稍后重试"),

    NOT_LOGIN(20001, "未登录或登录已过期"),
    NO_PERMISSION(20002, "无权限执行该操作"),
    LOGIN_FAILED(20003, "用户名或密码错误"),

    USERNAME_EXISTS(30002, "用户名已存在"),
    USER_REFERENCED(30003, "该用户已被问题引用，禁止删除"),
    INVALID_TRANSITION(30004, "当前状态不允许该操作"),
    NOT_ASSIGNEE(30005, "仅被指派的整改人可执行该操作"),
    REJECT_COMMENT_REQUIRED(30006, "退回意见必填"),
    INVALID_PARAM(30007, "参数非法"),
    ATTACHMENT_REJECTED(30008, "附件超过大小限制或类型不允许"),
    ISSUE_NOT_FOUND(30009, "问题不存在"),
    USER_NOT_FOUND(30010, "用户不存在"),
    OLD_PASSWORD_MISMATCH(30011, "旧密码错误"),
    ATTACHMENT_NOT_FOUND(30012, "附件不存在");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
