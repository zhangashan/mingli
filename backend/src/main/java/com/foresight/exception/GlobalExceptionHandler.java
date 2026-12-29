package com.foresight.exception;

import com.foresight.dto.ApiResponse;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record FieldError(String field, String reason) {}

    private static ResponseEntity<ApiResponse<Object>> body(ErrorCode e, String msg, Object data) {
        return ResponseEntity.status(e.http).body(ApiResponse.fail(e.code, msg, data));
    }

    private static ResponseEntity<ApiResponse<Object>> validation(List<FieldError> errors) {
        String msg = errors.isEmpty() ? ErrorCode.VALIDATION.message : errors.get(0).reason();
        return body(ErrorCode.VALIDATION, msg, Map.of("errors", errors));
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Object>> api(ApiException ex) {
        if (ex.field() != null) return validation(List.of(new FieldError(ex.field(), ex.getMessage())));
        return body(ex.error(), ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Object>> invalid(MethodArgumentNotValidException ex) {
        return validation(ex.getBindingResult().getFieldErrors().stream()
                .map(f -> new FieldError(f.getField(), f.getDefaultMessage())).toList());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Object>> constraint(ConstraintViolationException ex) {
        return validation(ex.getConstraintViolations().stream()
                .map(v -> new FieldError(v.getPropertyPath().toString(), v.getMessage())).toList());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Object>> unreadable(HttpMessageNotReadableException ex) {
        if (ex.getCause() instanceof JsonMappingException j && !j.getPath().isEmpty()) {
            String field = j.getPath().stream().map(r -> r.getFieldName() != null ? r.getFieldName() : String.valueOf(r.getIndex()))
                    .collect(Collectors.joining("."));
            String reason = j instanceof InvalidFormatException ? field + " 取值不合法" : field + " 格式错误";
            return validation(List.of(new FieldError(field, reason)));
        }
        return validation(List.of(new FieldError("body", "请求体格式错误")));
    }

    /** 日期时间解析或运算越界统一返回 400，避免落到 500。 */
    @ExceptionHandler(java.time.DateTimeException.class)
    public ResponseEntity<ApiResponse<Object>> dateTime(java.time.DateTimeException ex) {
        return validation(List.of(new FieldError("date", "日期或时间格式错误或超出范围")));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Object>> mismatch(MethodArgumentTypeMismatchException ex) {
        return validation(List.of(new FieldError(ex.getName(), ex.getName() + " 格式错误")));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Object>> missing(MissingServletRequestParameterException ex) {
        return validation(List.of(new FieldError(ex.getParameterName(), "缺少参数 " + ex.getParameterName())));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiResponse<Object>> notFound(Exception ex) {
        return body(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.message, null);
    }

    @ExceptionHandler({HttpRequestMethodNotSupportedException.class, HttpMediaTypeNotSupportedException.class})
    public ResponseEntity<ApiResponse<Object>> method(Exception ex) {
        return validation(List.of(new FieldError("request", "不支持的请求方式或内容类型")));
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Object>> tooLarge(Exception ex) {
        return validation(List.of(new FieldError("file", "图片不能超过 2MB")));
    }

    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    public ResponseEntity<ApiResponse<Object>> multipart(Exception ex) {
        return validation(List.of(new FieldError("file", "上传内容格式错误，请使用 multipart/form-data 并提供 file 字段")));
    }

    @ExceptionHandler(org.springframework.web.multipart.support.MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Object>> missingPart(Exception ex) {
        return validation(List.of(new FieldError("file", "请选择要上传的图片")));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Object>> other(Exception ex) {
        log.error("Unhandled error", ex);
        return body(ErrorCode.INTERNAL, ErrorCode.INTERNAL.message, null);
    }
}
