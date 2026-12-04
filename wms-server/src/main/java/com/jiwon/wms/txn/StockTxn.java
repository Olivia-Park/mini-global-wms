package com.jiwon.wms.txn;

import java.time.Instant;

/**
 * 재고 변동 이력 한 줄 (STOCK_TXN). 누가, 언제, 어디서, 어디로, 몇 개를 움직였는지.
 */
public record StockTxn(
        long txnId,
        String plantCode,
        String txnType,
        String itemCode,
        String itemName,
        String lotNo,
        int qty,
        String fromLoc,
        String toLoc,
        String orderNo,
        String createdBy,
        Instant createdAt
) {
}
