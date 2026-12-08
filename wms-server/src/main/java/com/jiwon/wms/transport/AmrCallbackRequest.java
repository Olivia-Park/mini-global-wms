package com.jiwon.wms.transport;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * 플릿 매니저가 보내는 상태 보고 (A-06).
 * status: IN_PROGRESS(로봇 배정·출발) / COMPLETED(도착·하역 완료) / FAILED(실패)
 */
public record AmrCallbackRequest(
        @NotBlank(message = "작업번호는 필수입니다") String orderNo,
        String robotId,
        @NotBlank(message = "상태는 필수입니다") String status,
        Instant eventAt,
        String message
) {
}
