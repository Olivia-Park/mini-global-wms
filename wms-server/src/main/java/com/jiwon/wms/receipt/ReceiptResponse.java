package com.jiwon.wms.receipt;

import com.jiwon.wms.stock.StockView;

/**
 * 입고 결과: 기록된 이력 번호 + 입고 후의 재고 상태
 */
public record ReceiptResponse(long txnId, StockView stockAfter) {
}
