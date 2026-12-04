package com.jiwon.wms.stock;

import java.time.Instant;

/**
 * 재고 조회 결과 한 줄 (STOCK + 품목명).
 * availableQty(가용 재고) = qty(실제 수량) - reservedQty(출고 지시로 묶인 수량)
 */
public record StockView(
        String plantCode,
        String locCode,
        String itemCode,
        String itemName,
        String lotNo,
        int qty,
        int reservedQty,
        int availableQty,
        Instant updatedAt
) {
}
