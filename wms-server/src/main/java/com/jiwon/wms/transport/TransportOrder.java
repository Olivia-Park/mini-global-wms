package com.jiwon.wms.transport;

import java.time.Instant;

/**
 * AMR 이송 작업 한 건 (TRANSPORT_ORDER).
 * status: CREATED → SENT → IN_PROGRESS → COMPLETED / FAILED / NEEDS_CHECK / CANCELED
 */
public record TransportOrder(
        String orderNo,
        String plantCode,
        String itemCode,
        String lotNo,
        int qty,
        String fromLoc,
        String toLoc,
        String status,
        String robotId,
        int retryCount,
        String lastError,
        Instant createdAt,
        Instant sentAt,
        Instant completedAt,
        Instant updatedAt
) {
}
