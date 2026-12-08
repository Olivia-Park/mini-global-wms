package com.jiwon.wms.transport;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.stock.StockRepository;
import com.jiwon.wms.txn.StockTxnRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로봇 상태 보고 처리 (요구사항 F-06, F-10, F-12).
 */
@Service
public class AmrCallbackService {

    public static final String APPLIED = "APPLIED";
    public static final String IGNORED = "IGNORED";

    private final TransportOrderRepository orderRepository;
    private final StockRepository stockRepository;
    private final StockTxnRepository txnRepository;

    public AmrCallbackService(TransportOrderRepository orderRepository, StockRepository stockRepository,
                              StockTxnRepository txnRepository) {
        this.orderRepository = orderRepository;
        this.stockRepository = stockRepository;
        this.txnRepository = txnRepository;
    }

    /**
     * @return APPLIED(이번 보고로 상태가 바뀜) 또는 IGNORED(이미 처리된 보고라 무시)
     *
     * 중복 보고에도 오류가 아니라 정상(IGNORED)으로 답한다.
     * 오류로 답하면 플릿 매니저는 "전달 실패"로 보고 같은 보고를 계속 다시 보내기 때문이다. (요구사항 N-04)
     */
    @Transactional
    public String handle(AmrCallbackRequest req) {
        TransportOrder order = orderRepository.findByNo(req.orderNo())
                .orElseThrow(() -> new WmsException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "없는 작업번호입니다: " + req.orderNo()));

        return switch (req.status()) {
            case "IN_PROGRESS" -> orderRepository.markInProgress(order.orderNo(), req.robotId()) == 1 ? APPLIED : IGNORED;
            case "COMPLETED" -> complete(order, req.robotId());
            case "FAILED" -> fail(order, req.robotId(), req.message());
            default -> throw new WmsException(HttpStatus.BAD_REQUEST, "INVALID_STATUS",
                    "알 수 없는 상태입니다: " + req.status() + " (IN_PROGRESS / COMPLETED / FAILED)");
        };
    }

    /**
     * 트랜잭션 2: 완료 → 상태 변경 + 출발지 재고 차감(예약 확정) + 도착지 재고 증가 + 이력 기록.
     * 넷 중 하나라도 실패하면 상태 변경까지 모두 취소되어, 작업이 COMPLETED인데 재고는 안 옮겨진 상태가 생기지 않는다.
     */
    private String complete(TransportOrder order, String robotId) {
        // 상태 변경이 0건이면 이미 끝난 작업 → 재고를 또 옮기면 안 되므로 여기서 멈춘다 (중복 방지의 핵심)
        // 같은 보고 두 개가 동시에 와도, 두 번째는 첫 번째가 이 줄을 잠그고 커밋할 때까지 기다린 뒤 0건이 된다
        if (orderRepository.markCompleted(order.orderNo(), robotId) == 0) {
            return IGNORED;
        }
        int consumed = stockRepository.consumeReserved(order.plantCode(), order.fromLoc(), order.itemCode(),
                order.lotNo(), order.qty());
        if (consumed == 0) {
            // 예약해 둔 재고가 없다 = 데이터가 어긋남. 상태 변경까지 롤백하고 사람이 보게 500으로 알린다
            throw new IllegalStateException("예약 재고가 부족해 완료 처리를 할 수 없습니다: " + order.orderNo());
        }
        stockRepository.increase(order.plantCode(), order.toLoc(), order.itemCode(), order.lotNo(), order.qty());
        txnRepository.insert(order.plantCode(), "MOVE", order.itemCode(), order.lotNo(), order.qty(),
                order.fromLoc(), order.toLoc(), order.orderNo(), "AMR:" + (robotId == null ? "unknown" : robotId));
        return APPLIED;
    }

    /** 실패 → 상태 FAILED + 예약 해제 (실물은 선반에 그대로 있으므로 실제 수량은 건드리지 않는다) */
    private String fail(TransportOrder order, String robotId, String message) {
        if (orderRepository.markFailed(order.orderNo(), robotId, message == null ? "로봇 실패 보고" : message) == 0) {
            return IGNORED;
        }
        stockRepository.releaseReservation(order.plantCode(), order.fromLoc(), order.itemCode(),
                order.lotNo(), order.qty());
        return APPLIED;
    }
}
