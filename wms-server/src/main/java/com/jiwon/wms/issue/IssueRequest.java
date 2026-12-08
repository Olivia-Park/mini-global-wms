package com.jiwon.wms.issue;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 출고 지시 요청 (A-04): 어느 법인의 어느 재고를 몇 개, 어디서 어디로 옮길지
 */
public record IssueRequest(
        @NotBlank(message = "법인 코드는 필수입니다") @Size(max = 10) String plantCode,
        @NotBlank(message = "품목 코드는 필수입니다") @Size(max = 20) String itemCode,
        @NotBlank(message = "로트 번호는 필수입니다") @Size(max = 30) String lotNo,
        @Positive(message = "수량은 1 이상이어야 합니다") int qty,
        @NotBlank(message = "출발 로케이션은 필수입니다") @Size(max = 20) String fromLoc,
        @NotBlank(message = "도착 로케이션은 필수입니다") @Size(max = 20) String toLoc
) {
}
