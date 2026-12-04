package com.jiwon.wms.txn;

import com.jiwon.wms.master.MasterDataValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * A-07 재고 변동 이력 API (요구사항 F-08).
 * 예) GET /api/stock-txns?plant=KR-ASAN&item=WM-1001&limit=20
 */
@Tag(name = "이력")
@RestController
@RequestMapping("/api/stock-txns")
public class StockTxnController {

    private static final int MAX_LIMIT = 200;

    private final StockTxnRepository txnRepository;
    private final MasterDataValidator validator;

    public StockTxnController(StockTxnRepository txnRepository, MasterDataValidator validator) {
        this.txnRepository = txnRepository;
        this.validator = validator;
    }

    @Operation(summary = "재고 변동 이력 조회", description = "최신순. limit 기본 50, 최대 200")
    @GetMapping
    public List<StockTxn> search(@RequestParam("plant") String plant,
                                 @RequestParam(value = "item", required = false) String item,
                                 @RequestParam(value = "limit", defaultValue = "50") int limit) {
        validator.requirePlant(plant);
        // 한 번에 너무 많이 가져오면 서버와 DB가 느려지므로 1~200건으로 제한
        int safeLimit = Math.max(1, Math.min(limit, MAX_LIMIT));
        return txnRepository.search(plant, item, safeLimit);
    }
}
