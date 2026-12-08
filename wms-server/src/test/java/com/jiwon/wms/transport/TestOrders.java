package com.jiwon.wms.transport;

import java.time.Instant;

/** 테스트용 이송 작업을 짧게 만드는 도우미 */
final class TestOrders {

    static final String NO = "T-KR-ASAN-20261208-0001";

    private TestOrders() {
    }

    static TransportOrder order(String status, int retryCount) {
        return order(status, retryCount, Instant.now(), Instant.now());
    }

    static TransportOrder order(String status, int retryCount, Instant createdAt, Instant updatedAt) {
        return new TransportOrder(NO, "KR-ASAN", "WM-1001", "L20261201-1", 10,
                "A-01-01-01", "LINE-1", status, null, retryCount, null,
                createdAt, null, null, updatedAt);
    }
}
