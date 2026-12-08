package com.jiwon.wms.transport;

import com.jiwon.wms.transport.FleetClient.FleetCallResult;
import com.jiwon.wms.transport.FleetClient.FleetOrderRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 만들어진 이송 작업을 플릿 매니저에 보내고, 결과에 따라 작업 상태를 바꾼다.
 *
 * 왜 출고 지시 트랜잭션 밖에서 보내나:
 * 1) 네트워크 호출은 몇 초씩 걸릴 수 있다. 그동안 DB 트랜잭션을 열어두면 재고 줄에 잠금이 걸린 채로
 *    다른 출고·입고 요청이 모두 기다리게 된다.
 * 2) 로봇의 콜백이 오기 전에 작업이 DB에 확정(커밋)돼 있어야 한다. 커밋 전에 콜백이 오면
 *    WMS는 "그런 작업 없다"고 답하게 된다.
 * 그래서 [트랜잭션 1: 예약 + 작업 생성 → 커밋] → [전송] → [상태 변경] 순서로 처리한다.
 *
 * 전송 실패 처리 (요구사항 F-11, N-05):
 * - 응답이 없거나(접속 실패·시간 초과) 5xx·429면 "일시적 문제일 수 있다"고 보고 CREATED 상태로 두고
 *   재시도 횟수만 올린다. 실제 재시도는 TransportRetryScheduler가 1·2·4초 간격으로 한다.
 * - 재시도를 다 써도 안 되면 NEEDS_CHECK(사람이 확인)로 바꾼다.
 * - 4xx(요청 형식 오류 등)는 다시 보내도 똑같이 실패하므로 재시도하지 않고 바로 NEEDS_CHECK.
 *
 * 같은 작업을 두 번 보내게 되더라도 플릿 매니저는 같은 작업번호를 한 번만 받아들이므로 로봇이 두 대 출동하지 않는다.
 */
@Component
public class TransportDispatcher {

    private static final Logger log = LoggerFactory.getLogger(TransportDispatcher.class);

    private final FleetClient fleetClient;
    private final TransportOrderRepository orderRepository;
    private final int maxRetries;

    public TransportDispatcher(FleetClient fleetClient, TransportOrderRepository orderRepository,
                               @Value("${wms.dispatch.retry-delays-ms}") long[] retryDelaysMs) {
        this.fleetClient = fleetClient;
        this.orderRepository = orderRepository;
        this.maxRetries = retryDelaysMs.length;   // 대기 간격이 3개면 최대 3번 재시도
    }

    /** @return 전송 후 작업 상태 (SENT / CREATED(재시도 대기) / NEEDS_CHECK / 그사이 로봇이 바꾼 상태) */
    public String dispatch(String orderNo) {
        TransportOrder order = orderRepository.findByNo(orderNo)
                .orElseThrow(() -> new IllegalStateException("작업을 찾을 수 없습니다: " + orderNo));
        if (!"CREATED".equals(order.status())) {
            return order.status();   // 이미 전송됐거나 끝난 작업은 다시 보내지 않는다
        }

        FleetCallResult result = fleetClient.sendOrder(new FleetOrderRequest(
                order.orderNo(), order.plantCode(), order.itemCode(), order.lotNo(),
                order.qty(), order.fromLoc(), order.toLoc()));

        if (result.accepted()) {
            orderRepository.markSent(orderNo);
        } else {
            String reason = result.httpStatus() == null
                    ? "플릿 매니저 응답 없음: " + result.error()
                    : "플릿 매니저 거부 HTTP " + result.httpStatus() + ": " + result.body();
            boolean retryable = result.httpStatus() == null
                    || result.httpStatus() >= 500 || result.httpStatus() == 429;
            if (retryable && order.retryCount() < maxRetries) {
                orderRepository.markRetryPending(orderNo, reason);
                log.warn("이송 지시 실패 {} - 재시도 예정 ({}/{}) - {}", orderNo, order.retryCount() + 1, maxRetries, reason);
            } else {
                orderRepository.markNeedsCheck(orderNo, reason);
                log.warn("이송 지시 실패 {} - 확인 필요로 전환 - {}", orderNo, reason);
            }
        }
        return orderRepository.findByNo(orderNo).map(TransportOrder::status).orElse("UNKNOWN");
    }
}
