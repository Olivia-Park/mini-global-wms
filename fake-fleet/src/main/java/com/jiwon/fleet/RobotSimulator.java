package com.jiwon.fleet;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 로봇 움직임 흉내. 실제 로봇 대신 시간이 지나면 상태를 바꾸고 WMS에 알린다.
 *   접수 → (assignDelay 후) 로봇 배정·출발: IN_PROGRESS 콜백
 *        → (moveDelay 후) 도착·하역: COMPLETED 콜백 (장애 모드면 FAILED, 중복, 유실)
 *
 * 왜 바로 결과를 주지 않고 시간을 두나: 실제 로봇 이송은 몇 분이 걸린다.
 * 그래서 WMS는 지시를 보낸 뒤 결과를 기다리지 않고(비동기), 나중에 오는 콜백으로 결과를 받는다.
 */
@Component
public class RobotSimulator {

    private static final Logger log = LoggerFactory.getLogger(RobotSimulator.class);
    private static final List<String> ROBOTS = List.of("AMR-01", "AMR-02", "AMR-03");

    private final FleetOrderStore store;
    private final WmsCallbackClient callbackClient;
    private final ChaosSettings chaos;
    private final long assignDelayMs;
    private final long moveDelayMs;
    // 일정 시간 뒤에 할 일을 예약해 두는 실행기. 스레드 4개가 예약된 일을 처리한다
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4);
    private final AtomicInteger robotTurn = new AtomicInteger();

    public RobotSimulator(FleetOrderStore store, WmsCallbackClient callbackClient, ChaosSettings chaos,
                          @Value("${fleet.sim.assign-delay-ms}") long assignDelayMs,
                          @Value("${fleet.sim.move-delay-ms}") long moveDelayMs) {
        this.store = store;
        this.callbackClient = callbackClient;
        this.chaos = chaos;
        this.assignDelayMs = assignDelayMs;
        this.moveDelayMs = moveDelayMs;
    }

    public void start(String orderNo) {
        scheduler.schedule(() -> assign(orderNo), assignDelayMs, TimeUnit.MILLISECONDS);
    }

    private void assign(String orderNo) {
        // 로봇 3대를 돌아가며 배정 (AMR-01 → 02 → 03 → 01 ...)
        String robotId = ROBOTS.get(Math.floorMod(robotTurn.getAndIncrement(), ROBOTS.size()));
        store.updateStatus(orderNo, "IN_PROGRESS", robotId);
        log.info("{} 로봇 배정: {} 출발", orderNo, robotId);
        notifyWms(orderNo, robotId, "IN_PROGRESS", null);
        scheduler.schedule(() -> finish(orderNo, robotId), moveDelayMs, TimeUnit.MILLISECONDS);
    }

    private void finish(String orderNo, String robotId) {
        // [장애 모드] 로봇 실패: 이동 중 장애물 등으로 작업을 끝내지 못함
        if (chaos.shouldRobotFail()) {
            store.updateStatus(orderNo, "FAILED", robotId);
            log.info("{} [장애 모드] 로봇 실패: {}", orderNo, robotId);
            notifyWms(orderNo, robotId, "FAILED", "[장애 모드] 이동 중 장애물 감지로 작업 중단");
            return;
        }
        store.updateStatus(orderNo, "COMPLETED", robotId);
        log.info("{} 도착·하역 완료: {}", orderNo, robotId);
        // [장애 모드] 완료 콜백 유실: 로봇 쪽 기록은 COMPLETED인데 WMS는 소식을 못 받음 → WMS 대사 배치가 찾아내야 함
        if (chaos.dropCompletedCallback()) {
            log.info("{} [장애 모드] 완료 콜백을 보내지 않음(유실)", orderNo);
            return;
        }
        notifyWms(orderNo, robotId, "COMPLETED", null);
    }

    private void notifyWms(String orderNo, String robotId, String status, String message) {
        callbackClient.send(orderNo, robotId, status, message);
        // [장애 모드] 중복 콜백: 네트워크 재시도 등으로 같은 보고가 두 번 가는 상황
        if (chaos.duplicateCallbacks()) {
            log.info("{} [장애 모드] 같은 콜백을 한 번 더 보냄: {}", orderNo, status);
            callbackClient.send(orderNo, robotId, status, message);
        }
    }

    /** 서버를 끌 때 실행기도 같이 정리 (안 하면 스레드가 남아 종료가 늦어질 수 있음) */
    @PreDestroy
    public void shutdown() {
        scheduler.shutdownNow();
    }
}
