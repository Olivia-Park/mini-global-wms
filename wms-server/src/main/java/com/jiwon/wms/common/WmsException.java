package com.jiwon.wms.common;

import org.springframework.http.HttpStatus;

/**
 * 업무 규칙 위반을 알리는 예외. (예: 재고 부족 → 409, 없는 로케이션 → 404)
 * 어떤 HTTP 상태코드와 오류 코드로 응답할지를 예외 자체가 들고 다닌다.
 */
public class WmsException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public WmsException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
