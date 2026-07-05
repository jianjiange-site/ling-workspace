package com.dating.mobilegateway.exception;

import com.dating.mobilegateway.common.Result;
import com.dating.mobilegateway.context.RequestContext;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理（design §5.6）。
 * 统一 Result 包装；HTTP status 默认 200，鉴权(401)/限流(429)/系统(500) 升状态码。
 * 业务码不直接接触 gRPC 异常——client/ 层已转成 BizException。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 业务异常：HTTP 状态取自 BizException.httpStatus */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBiz(BizException e) {
        if (e.getHttpStatus() >= 500) {
            log.error("biz error[{}] {}", e.getCode(), e.getMessage(), e);
        } else {
            log.warn("biz error[{}] {}", e.getCode(), e.getMessage());
        }
        return ResponseEntity.status(e.getHttpStatus())
                .body(Result.fail(e.getCode(), e.getMessage()));
    }

    /** Resilience4j 接口级限流命中 → 429（design §5.4） */
    @ExceptionHandler(RequestNotPermitted.class)
    public ResponseEntity<Result<Void>> handleRateLimit(RequestNotPermitted e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Result.fail(ErrorCodes.TOO_MANY_REQUESTS));
    }

    /** @Valid body 校验失败 → 200 + code=400（design §5.6 默认 200） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleInvalidBody(MethodArgumentNotValidException e) {
        FieldError fe = e.getBindingResult().getFieldError();
        String msg = fe == null ? ErrorCodes.INVALID_ARGUMENT.getMessage()
                : fe.getField() + ": " + fe.getDefaultMessage();
        return Result.fail(ErrorCodes.INVALID_ARGUMENT.getCode(), msg);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraint(ConstraintViolationException e) {
        return Result.fail(ErrorCodes.INVALID_ARGUMENT.getCode(), e.getMessage());
    }

    /** 兜底：未捕获系统异常 → 500，回 traceId，不暴露堆栈（design §5.6） */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnknown(Exception e) {
        String traceId = RequestContext.traceId();
        log.error("unhandled error, traceId={}", traceId, e);
        Result<Void> r = Result.fail(ErrorCodes.INTERNAL_ERROR);
        r.setTraceId(traceId);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(r);
    }
}
