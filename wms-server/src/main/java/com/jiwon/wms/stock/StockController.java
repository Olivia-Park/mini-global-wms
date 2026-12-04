package com.jiwon.wms.stock;

import com.jiwon.wms.master.MasterDataValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * A-02 재고 조회 API (요구사항 F-07).
 * 예) GET /api/stocks?plant=KR-ASAN&item=WM-1001
 */
@Tag(name = "재고")
@RestController
@RequestMapping("/api/stocks")
public class StockController {

    private final StockRepository stockRepository;
    private final MasterDataValidator validator;

    public StockController(StockRepository stockRepository, MasterDataValidator validator) {
        this.stockRepository = stockRepository;
        this.validator = validator;
    }

    @Operation(summary = "재고 조회", description = "법인은 필수. 로케이션·품목은 선택. 가용 재고 = 수량 - 예약 수량")
    @GetMapping
    public List<StockView> search(@RequestParam("plant") String plant,
                                  @RequestParam(value = "loc", required = false) String loc,
                                  @RequestParam(value = "item", required = false) String item) {
        // 법인 코드를 잘못 넣으면 빈 목록 대신 404로 알려준다 (빈 목록이면 "재고가 없다"로 오해할 수 있음)
        validator.requirePlant(plant);
        return stockRepository.search(plant, loc, item);
    }
}
