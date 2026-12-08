package com.jiwon.wms.transport;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.stock.StockRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사람이 하는 작업 조치 (요구사항 F-15): 확인 필요(NEEDS_CHECK) 작업의 재전송·취소.
 * IT 담당자가 원인을 확인한 뒤 "다시 보내도 된다" 또는 "이 작업은 접는다"를 결정하는 기능이다.
 */
@Service
public class TransportAdminService {

    private final TransportOrderRepository orderRepository;
    private final TransportDispatcher dispatcher;
    private final StockRepository stockRepository;

    public TransportAdminService(TransportOrderRepository orderRepository, TransportDispatcher dispatcher,
                                 StockRepository stockRepository) {
        this.orderRepository = orderRepository;
        this.dispatcher = dispatcher;
        this.stockRepository = stockRepository;
    }

    /**
     * 재전송: CREATED·재시도 0회로 되돌린 뒤 바로 한 번 보낸다. 실패하면 다시 자동 재시도 흐름을 탄다.
     * 예약은 NEEDS_CHECK 동안 유지돼 있었으므로 다시 잡을 필요가 없다.
     */
    public String resend(String orderNo) {
        TransportOrder order = require(orderNo);
        if (orderRepository.resetForResend(orderNo) == 0) {
            throw invalidState(order, "재전송은");
        }
        return dispatcher.dispatch(orderNo);
    }

    /** 취소: 상태 CANCELED + 예약 해제를 한 트랜잭션으로 (둘 중 하나만 되면 재고가 묶인 채 남거나 풀린 채 작업이 살아 있음) */
    @Transactional
    public String cancel(String orderNo, String reason) {
        TransportOrder order = require(orderNo);
        String why = (reason == null || reason.isBlank()) ? "담당자 취소" : reason;
        if (orderRepository.markCanceled(orderNo, why) == 0) {
            throw invalidState(order, "취소는");
        }
        stockRepository.releaseReservation(order.plantCode(), order.fromLoc(), order.itemCode(),
                order.lotNo(), order.qty());
        return "CANCELED";
    }

    private TransportOrder require(String orderNo) {
        return orderRepository.findByNo(orderNo)
                .orElseThrow(() -> new WmsException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "없는 작업번호입니다: " + orderNo));
    }

    private WmsException invalidState(TransportOrder order, String actionWithParticle) {
        return new WmsException(HttpStatus.CONFLICT, "INVALID_STATE",
                actionWithParticle + " 확인 필요(NEEDS_CHECK) 상태에서만 할 수 있습니다. 현재 상태: " + order.status());
    }
}
