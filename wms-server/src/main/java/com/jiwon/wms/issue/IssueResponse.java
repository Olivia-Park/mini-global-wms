package com.jiwon.wms.issue;

/**
 * 출고 지시 결과: 만들어진 작업번호와 현재 상태 (보통 SENT, 전송 실패면 NEEDS_CHECK)
 */
public record IssueResponse(String orderNo, String status) {
}
