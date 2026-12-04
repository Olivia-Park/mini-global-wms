package com.jiwon.wms.receipt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 입고 등록 요청 (A-03).
 * 어노테이션이 붙은 규칙을 어기면 서비스 코드까지 가지 않고 400으로 바로 거부된다. (요구사항 F-03)
 */
public record ReceiptRequest(
        @NotBlank(message = "법인 코드는 필수입니다") @Size(max = 10) String plantCode,
        @NotBlank(message = "품목 코드는 필수입니다") @Size(max = 20) String itemCode,
        @NotBlank(message = "로트 번호는 필수입니다") @Size(max = 30) String lotNo,
        @Positive(message = "수량은 1 이상이어야 합니다") int qty,
        @NotBlank(message = "로케이션은 필수입니다") @Size(max = 20) String locCode,
        @Size(max = 50) String createdBy
) {
}
