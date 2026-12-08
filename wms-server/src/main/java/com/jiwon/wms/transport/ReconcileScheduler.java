package com.jiwon.wms.transport;

import com.jiwon.wms.transport.FleetClient.FleetLookup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 대사(對査) 배치 (요구사항 F-13). 두 시스템의 기록을 맞대어 보고 어긋난 것을 바로잡는다.
 *
 * 왜 필요한가: 콜백은 "로봇 쪽이 알려줘야" 오는 정보라서, 네트워크 문제로 한 번 유실되면 WMS는 영영 모른다.
 * 그러면 실물은 이미 라인에 도착했는데 장부는 창고에 있고, 예약된 재고도 계속 묶여 있게 된다.
 * 그래서 WMS가 주기적으로 먼저 물어본다: "오래 소식이 없는 작업, 너희 쪽에서는 어떻게 됐어?"
 *
 * 처리 규칙:
 * - 플릿 매니저 기록 COMPLETED / FAILED → 콜백을 받은 것과 똑같이 처리 (AmrCallbackService 재사용)
 *   이미 처리된 작업이면 IGNORED로 끝나므로, 콜백과 대사가 동시에 와도 재고가 두 번 움직이지 않는다
 * - IN_PROGRESS → 우리 쪽이 SENT면 IN_PROGRESS로 맞춘다
 * - 404(플릿 매니저가 모르는 작업) → 자동으로 판단할 수 없으므로 NEEDS_CHECK
 * - 응답 없음 → 이번에는 건너뛰고 다음 주기에 다시 묻는다
 */
@Component
public class ReconcileScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReconcileScheduler.class);

    private final TransportOrderRepository orderRepository;
    private final FleetClient fleetClient;
    private final AmrCallbackService callbackService;
    private final long staleAfterMs;

    public ReconcileScheduler(TransportOrderRepository orderRepository, FleetClient fleetClient,
                              AmrCallbackService callbackService,
                              @Value("${wms.reconcile.stale-after-ms}") long staleAfterMs) {
        this.orderRepository = orderRepository;
        this.fleetClient = fleetClient;
        this.callbackService = callbackService;
        this.staleAfterMs = staleAfterMs;
    }

    @Scheduled(fixedDelayString = "${wms.reconcile.interval-ms}", initialDelay = 10000)
    public void reconcile() {
        for (TransportOrder order : orderRepository.findStale(staleAfterMs)) {
            try {
                reconcileOne(order);
            } catch (RuntimeException e) {
                // 한 건이 실패해도 나머지 작업의 대사는 계속한다
                log.error("대사 실패 {} - {}", order.orderNo(), e.getMessage());
            }
        }
    }

    private void reconcileOne(TransportOrder order) {
        FleetLookup fleet = fleetClient.getOrder(order.orderNo());
        if (fleet.httpStatus() == null) {
            log.warn("대사 보류 {} - 플릿 매니저 응답 없음", order.orderNo());
            return;
        }
        if (fleet.httpStatus() == 404) {
            orderRepository.markNeedsCheck(order.orderNo(), "대사: 플릿 매니저에 작업 기록이 없음");
            log.warn("대사 {} - 플릿 매니저에 기록 없음 → NEEDS_CHECK", order.orderNo());
            return;
        }
        if (fleet.status() == null) {
            log.warn("대사 보류 {} - HTTP {} {}", order.orderNo(), fleet.httpStatus(), fleet.error());
            return;
        }
        switch (fleet.status()) {
            case "COMPLETED", "FAILED" -> {
                String result = callbackService.handle(new AmrCallbackRequest(order.orderNo(), fleet.robotId(),
                        fleet.status(), Instant.now(), "대사 배치로 확인"));
                log.info("대사 {} - 플릿 매니저 {} → WMS {}", order.orderNo(), fleet.status(), result);
            }
            case "IN_PROGRESS" -> {
                if ("SENT".equals(order.status())) {
                    orderRepository.markInProgress(order.orderNo(), fleet.robotId());
                    log.info("대사 {} - IN_PROGRESS로 맞춤", order.orderNo());
                }
            }
            default -> log.info("대사 {} - 플릿 매니저 상태 {}, 변경 없음", order.orderNo(), fleet.status());
        }
    }
}
