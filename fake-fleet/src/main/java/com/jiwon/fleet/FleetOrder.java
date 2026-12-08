package com.jiwon.fleet;

import java.time.Instant;

/**
 * 플릿 매니저가 들고 있는 작업 한 건. DB 없이 메모리에만 보관한다(서버를 끄면 사라짐).
 * status: ACCEPTED(접수) → IN_PROGRESS(로봇 이동 중) → COMPLETED / FAILED
 */
public record FleetOrder(
        String orderNo,
        String plantCode,
        String itemCode,
        String lotNo,
        int qty,
        String fromLoc,
        String toLoc,
        String status,
        String robotId,
        Instant updatedAt
) {
    /** 상태만 바꾼 새 객체 (record는 값을 바꿀 수 없어서 새로 만든다) */
    public FleetOrder withStatus(String newStatus, String newRobotId) {
        return new FleetOrder(orderNo, plantCode, itemCode, lotNo, qty, fromLoc, toLoc,
                newStatus, newRobotId, Instant.now());
    }
}
