package com.jiwon.fleet;

/**
 * WMS가 보내는 이송 지시 (R-01). 필드 이름은 WMS의 FleetClient.FleetOrderRequest와 같아야 한다.
 * 실제 현장에서는 이 형식을 두 회사(WMS 측, 로봇 회사)가 "인터페이스 정의서"로 미리 합의한다.
 */
public record FleetOrderRequest(
        String orderNo,
        String plantCode,
        String itemCode,
        String lotNo,
        int qty,
        String fromLoc,
        String toLoc
) {
}
