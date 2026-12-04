package com.jiwon.wms.common;

/**
 * 모든 API 오류 응답의 공통 형식 (요구사항 N-09).
 * 예) {"code": "INSUFFICIENT_STOCK", "message": "가용 재고 12개, 요청 20개"}
 *
 * 형식을 하나로 통일해야 화면과 다른 시스템이 오류를 같은 방법으로 처리할 수 있다.
 */
public record ApiError(String code, String message) {
}
