package com.jiwon.wms.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.stream.Collectors;

/**
 * 컨트롤러 어디에서 예외가 나든 여기서 받아 ApiError 형식으로 바꿔 응답한다. (요구사항 N-09)
 * 이렇게 한곳에 모아두면 API마다 오류 처리 코드를 반복해서 쓰지 않아도 된다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 업무 규칙 위반: 예외가 가진 상태코드·오류코드 그대로 응답 */
    @ExceptionHandler(WmsException.class)
    public ResponseEntity<ApiError> handleWms(WmsException e) {
        return ResponseEntity.status(e.getStatus()).body(new ApiError(e.getCode(), e.getMessage()));
    }

    /** 입력값 검증 실패 (@Valid): 400 + 어떤 필드가 왜 틀렸는지 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.badRequest().body(new ApiError("INVALID_INPUT", message));
    }

    /** 필수 조회 조건 누락 (예: ?plant= 없이 호출): 400 */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParam(MissingServletRequestParameterException e) {
        return ResponseEntity.badRequest()
                .body(new ApiError("MISSING_PARAMETER", "필수 값이 없습니다: " + e.getParameterName()));
    }

    /** 숫자 자리에 문자가 오는 등 형식 오류 (예: ?limit=abc): 400 */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest()
                .body(new ApiError("INVALID_INPUT", "형식이 잘못된 값입니다: " + e.getName()));
    }

    /** JSON 본문 자체를 읽을 수 없음 (괄호 누락, 수량에 문자 등): 400 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest()
                .body(new ApiError("INVALID_JSON", "요청 본문(JSON)을 읽을 수 없습니다. 형식을 확인하세요."));
    }

    /**
     * DB 제약조건 위반 (음수 재고, 중복 키 등): 409.
     * 코드 검사를 통과했는데 DB가 막았다는 뜻이므로, 원인은 로그에 자세히 남긴다. (요구사항 N-02)
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("DB 제약조건 위반: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("DATA_CONFLICT", "데이터 규칙에 맞지 않아 처리하지 못했습니다. 서버 로그를 확인하세요."));
    }

    /** 없는 주소 (예: 브라우저가 자동으로 요청하는 /favicon.ico): 404. 이게 없으면 아래 500 처리로 떨어진다 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError("NOT_FOUND", "없는 주소입니다: /" + e.getResourcePath()));
    }

    /** GET만 되는 주소에 POST를 보내는 등 메서드 오류: 405 */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethod(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .body(new ApiError("METHOD_NOT_ALLOWED", "지원하지 않는 요청 방식입니다: " + e.getMethod()));
    }

    /** 예상하지 못한 오류: 500. 원인은 서버 로그에만 남기고 응답에는 내부 정보를 숨긴다 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception e) {
        log.error("처리되지 않은 오류", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("INTERNAL_ERROR", "서버 내부 오류가 발생했습니다. 서버 로그를 확인하세요."));
    }
}
