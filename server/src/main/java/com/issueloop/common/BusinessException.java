package com.issueloop.common;

import lombok.Getter;

/**
 * 统一业务异常：抛出处不打日志，由 GlobalExceptionHandler 统一记录与映射。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }
}
