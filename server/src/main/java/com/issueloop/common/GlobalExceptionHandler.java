package com.issueloop.common;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotRoleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常 → 统一信封。业务异常 warn（无堆栈），系统异常 error（带堆栈）。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        log.warn("业务异常: code={}, msg={}", e.getCode(), e.getMessage());
        return Result.fail(e.getCode(), e.getMessage());
    }

    /** Sa-Token 未登录/无效 token → 401 */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Result<Void>> handleNotLogin(NotLoginException e) {
        return ResponseEntity.status(401).body(Result.fail(ErrorCode.NOT_LOGIN));
    }

    /** Sa-Token 角色不符 → 403 */
    @ExceptionHandler(NotRoleException.class)
    public ResponseEntity<Result<Void>> handleNotRole(NotRoleException e) {
        return ResponseEntity.status(403).body(Result.fail(ErrorCode.NO_PERMISSION));
    }

    /** @Valid 参数校验失败 → 30xxx，带首个字段错误 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .orElse(ErrorCode.INVALID_PARAM.getMessage());
        return Result.fail(ErrorCode.INVALID_PARAM.getCode(), msg);
    }

    /** multipart 超限（单文件 10MB / 单请求 60MB）→ 30008 */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public Result<Void> handleMaxUpload(org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        log.warn("上传超限: {}", e.getMessage());
        return Result.fail(ErrorCode.ATTACHMENT_REJECTED.getCode(), "附件总大小超过限制（单文件≤10MB）");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        log.error("系统异常", e);
        return Result.fail(ErrorCode.SYSTEM_ERROR);
    }
}
