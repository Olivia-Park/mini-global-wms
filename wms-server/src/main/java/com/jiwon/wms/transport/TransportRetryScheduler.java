package com.jiwon.wms.transport;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 전송 재시도 담당 (요구사항 F-11, N-05). 1초마다 CREATED 상태 작업을 훑어서 보낼 때가 된 것을 다시 보낸다.
 *
 * - 재시도 대기 중(retry_count 1~3): 마지막 실패 후 1초, 2초, 4초가 지나면 다시 보낸다.
 *   간격을 점점 늘리는 이유: 상대 시스템이 과부하로 힘들 때 같은 간격으로 계속 두드리면 회복을 더 늦추기 때문(지수 백오프).
 * - 한 번도 전송 결과가 기록되지 않은 작업(retry_count 0)이 오래 CREATED로 남아 있으면 보낸다.
 *   출고 지시 직후 서버가 꺼져서 전송 단계가 아예 실행되지 못한 경우를 구해준다.
 *   (작업을 DB에 먼저 저장하고, 보내는 일은 따로 챙기는 방식 = "아웃박스 패턴")
 *
 * 왜 출고 API 안에서 바로 반복하지 않나: 재시도까지 기다리면 응답이 수십 초 늦어지고,
 * 그사이 서버가 꺼지면 재시도 자체가 사라진다. 상태를 DB에 남겨두면 서버를 다시 켜도 이어서 처리된다.
 */
@Component
public class TransportRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(TransportRetryScheduler.class);

    private final TransportOrderRepository orderRepository;
    private final TransportDispatcher dispatcher;
    private final long[] retryDelaysMs;
    private final long orphanAfterMs;

    public TransportRetryScheduler(TransportOrderRepository orderRepository, TransportDispatcher dispatcher,
                                   @Value("${wms.dispatch.retry-delays-ms}") long[] retryDelaysMs,
                                   @Value("${wms.dispatch.orphan-after-ms}") long orphanAfterMs) {
        this.orderRepository = orderRepository;
        this.dispatcher = dispatcher;
        this.retryDelaysMs = retryDelaysMs;
        this.orphanAfterMs = orphanAfterMs;
    }

    /** fixedDelay: 앞 실행이 끝난 뒤 1초 쉬고 다시 실행 (실행이 겹치지 않는다) */
    @Scheduled(fixedDelay = 1000, initialDelay = 5000)
    public void retryDueOrders() {
        Instant now = Instant.now();
        for (TransportOrder order : orderRepository.findCreated()) {
            if (isDue(order, now)) {
                log.info("이송 지시 재전송 {} (재시도 {}회째)", order.orderNo(), order.retryCount());
                dispatcher.dispatch(order.orderNo());
            }
        }
    }

    /** 보낼 때가 됐는지 판단. 테스트에서 직접 확인할 수 있게 private 대신 package-private(같은 패키지에서만 접근)으로 둔다 */
    boolean isDue(TransportOrder order, Instant now) {
        int retry = order.retryCount();
        if (retry == 0) {
            return order.createdAt().plusMillis(orphanAfterMs).isBefore(now);
        }
        long delay = retryDelaysMs[Math.min(retry, retryDelaysMs.length) - 1];
        return order.updatedAt().plusMillis(delay).isBefore(now);
    }
}
