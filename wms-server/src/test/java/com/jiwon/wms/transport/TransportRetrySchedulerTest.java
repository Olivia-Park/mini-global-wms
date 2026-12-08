package com.jiwon.wms.transport;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static com.jiwon.wms.transport.TestOrders.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 재시도 시점 계산(지수 백오프)을 검사한다: 1번째 실패 후 1초, 2번째 후 2초, 3번째 후 4초.
 * 시간을 "지금"이 아니라 고정된 기준 시각으로 넣어서, 실행할 때마다 결과가 같게 한다.
 */
class TransportRetrySchedulerTest {

    private static final Instant BASE = Instant.parse("2026-12-08T09:00:00Z");

    private final TransportRetryScheduler scheduler = new TransportRetryScheduler(
            mock(TransportOrderRepository.class), mock(TransportDispatcher.class),
            new long[]{1000, 2000, 4000}, 15000);

    @Test
    @DisplayName("1번 실패한 작업은 1초가 지나야 다시 보낸다")
    void firstRetry_after1s() {
        TransportOrder failedOnce = order("CREATED", 1, BASE, BASE);
        assertThat(scheduler.isDue(failedOnce, BASE.plusMillis(900))).isFalse();
        assertThat(scheduler.isDue(failedOnce, BASE.plusMillis(1100))).isTrue();
    }

    @Test
    @DisplayName("3번 실패한 작업은 4초를 기다린다 (간격이 점점 늘어남)")
    void thirdRetry_after4s() {
        TransportOrder failedThreeTimes = order("CREATED", 3, BASE, BASE);
        assertThat(scheduler.isDue(failedThreeTimes, BASE.plusMillis(3000))).isFalse();
        assertThat(scheduler.isDue(failedThreeTimes, BASE.plusMillis(4100))).isTrue();
    }

    @Test
    @DisplayName("전송 기록이 없는 작업은 15초가 지나야 스케줄러가 대신 보낸다 (아웃박스)")
    void orphan_after15s() {
        TransportOrder neverSent = order("CREATED", 0, BASE, BASE);
        assertThat(scheduler.isDue(neverSent, BASE.plusSeconds(10))).isFalse();
        assertThat(scheduler.isDue(neverSent, BASE.plusSeconds(16))).isTrue();
    }
}
