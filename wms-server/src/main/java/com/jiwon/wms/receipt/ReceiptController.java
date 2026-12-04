package com.jiwon.wms.receipt;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A-03 입고 등록 API. 성공하면 201 Created.
 */
@Tag(name = "입고")
@RestController
@RequestMapping("/api/receipts")
public class ReceiptController {

    private final ReceiptService receiptService;

    public ReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    @Operation(summary = "입고 등록", description = "재고 증가와 이력 기록을 하나의 트랜잭션으로 처리")
    @PostMapping
    public ResponseEntity<ReceiptResponse> receive(
            @Valid @RequestBody ReceiptRequest request,
            @Parameter(description = "시연용. AFTER_STOCK_UPDATE를 넣으면 재고 반영 직후 실패시켜 롤백을 확인한다")
            @RequestHeader(value = "X-Demo-Fail", required = false) String demoFail) {
        ReceiptResponse response = receiptService.receive(request, demoFail);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
