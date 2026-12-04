package com.jiwon.wms.receipt;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.master.MasterDataValidator;
import com.jiwon.wms.stock.StockRepository;
import com.jiwon.wms.stock.StockView;
import com.jiwon.wms.txn.StockTxnRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 입고 처리 (요구사항 F-02, F-03, N-01).
 */
@Service
public class ReceiptService {

    /** 롤백 시연용 헤더 값. 이 값이 오면 재고를 올린 직후 일부러 실패시킨다. */
    public static final String DEMO_FAIL_AFTER_STOCK = "AFTER_STOCK_UPDATE";

    private final MasterDataValidator validator;
    private final StockRepository stockRepository;
    private final StockTxnRepository txnRepository;

    public ReceiptService(MasterDataValidator validator, StockRepository stockRepository,
                          StockTxnRepository txnRepository) {
        this.validator = validator;
        this.stockRepository = stockRepository;
        this.txnRepository = txnRepository;
    }

    /**
     * @Transactional: 이 메서드 안의 DB 작업(재고 증가 + 이력 기록)을 하나로 묶는다.
     * 중간에 예외가 나면 이미 실행한 재고 증가까지 전부 취소(롤백)된다.
     * → "재고는 늘었는데 이력이 없는" 상태가 절대 생기지 않는다. (요구사항 N-01)
     */
    @Transactional
    public ReceiptResponse receive(ReceiptRequest req, String demoFail) {
        // 1) 기준정보 검사: 없는 법인·품목·로케이션이면 404
        validator.requirePlant(req.plantCode());
        validator.requireItem(req.itemCode());
        String locType = validator.requireLocation(req.plantCode(), req.locCode());

        // 2) 업무 규칙: 생산 라인에는 입고할 수 없다 (라인으로는 출고·이송으로만 들어감)
        if ("LINE".equals(locType)) {
            throw new WmsException(HttpStatus.BAD_REQUEST, "INVALID_LOCATION_TYPE",
                    "생산 라인(" + req.locCode() + ")에는 입고할 수 없습니다. 보관(RACK) 또는 입고장(DOCK)을 지정하세요.");
        }

        // 3) 재고 증가
        stockRepository.increase(req.plantCode(), req.locCode(), req.itemCode(), req.lotNo(), req.qty());

        // [시연용] 재고는 이미 올렸지만 이력은 아직 안 쓴 시점에서 일부러 실패 → 롤백 확인
        if (DEMO_FAIL_AFTER_STOCK.equals(demoFail)) {
            throw new IllegalStateException("[시연] 재고 반영 직후 강제 실패 - 트랜잭션 롤백 확인용");
        }

        // 4) 이력 기록
        String createdBy = (req.createdBy() == null || req.createdBy().isBlank()) ? "admin" : req.createdBy();
        long txnId = txnRepository.insert(req.plantCode(), "RECEIPT", req.itemCode(), req.lotNo(), req.qty(),
                null, req.locCode(), null, createdBy);

        // 5) 입고 후 재고 상태를 돌려준다 (화면이 다시 조회하지 않아도 결과를 바로 보여줄 수 있음)
        StockView after = stockRepository
                .findOne(req.plantCode(), req.locCode(), req.itemCode(), req.lotNo())
                .orElseThrow(() -> new IllegalStateException("입고 후 재고를 찾을 수 없습니다"));
        return new ReceiptResponse(txnId, after);
    }
}
