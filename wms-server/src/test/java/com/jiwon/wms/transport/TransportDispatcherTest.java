package com.jiwon.wms.transport;

import com.jiwon.wms.transport.FleetClient.FleetCallResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.jiwon.wms.transport.TestOrders.NO;
import static com.jiwon.wms.transport.TestOrders.order;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 전송 결과에 따라 "성공 / 재시도 / 사람 확인" 중 무엇을 고르는지 검사한다.
 * DB와 플릿 매니저는 가짜(mock)로 바꿔서, 판단 로직만 빠르게 확인한다.
 */
class TransportDispatcherTest {

    private FleetClient fleetClient;
    private TransportOrderRepository repository;
    private TransportDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        fleetClient = mock(FleetClient.class);
        repository = mock(TransportOrderRepository.class);
        // 재시도 간격 3개 = 최대 3번 재시도 (application.yml과 같은 설정)
        dispatcher = new TransportDispatcher(fleetClient, repository, new long[]{1000, 2000, 4000});
    }

    private void fleetAnswers(Integer httpStatus) {
        FleetCallResult result = httpStatus == null
                ? new FleetCallResult(null, null, "Read timed out", 5000)
                : new FleetCallResult(httpStatus, "{}", null, 10);
        when(fleetClient.sendOrder(any())).thenReturn(result);
    }

    @Test
    @DisplayName("플릿 매니저가 접수(202)하면 SENT로 바꾼다")
    void accepted_marksSent() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("CREATED", 0)));
        fleetAnswers(202);

        dispatcher.dispatch(NO);

        verify(repository).markSent(NO);
        verify(repository, never()).markRetryPending(anyString(), anyString());
        verify(repository, never()).markNeedsCheck(anyString(), anyString());
    }

    @Test
    @DisplayName("5xx는 일시적 문제일 수 있으므로 재시도 대기로 둔다")
    void serverError_isRetried() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("CREATED", 0)));
        fleetAnswers(500);

        dispatcher.dispatch(NO);

        verify(repository).markRetryPending(eq(NO), anyString());
        verify(repository, never()).markNeedsCheck(anyString(), anyString());
    }

    @Test
    @DisplayName("응답이 없으면(시간 초과) 재시도 대기로 둔다")
    void noResponse_isRetried() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("CREATED", 1)));
        fleetAnswers(null);

        dispatcher.dispatch(NO);

        verify(repository).markRetryPending(eq(NO), anyString());
    }

    @Test
    @DisplayName("429(요청이 너무 많음)도 재시도한다")
    void tooManyRequests_isRetried() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("CREATED", 0)));
        fleetAnswers(429);

        dispatcher.dispatch(NO);

        verify(repository).markRetryPending(eq(NO), anyString());
    }

    @Test
    @DisplayName("재시도를 3번 다 썼으면 사람 확인(NEEDS_CHECK)으로 바꾼다")
    void retriesExhausted_needsCheck() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("CREATED", 3)));
        fleetAnswers(500);

        dispatcher.dispatch(NO);

        verify(repository).markNeedsCheck(eq(NO), anyString());
        verify(repository, never()).markRetryPending(anyString(), anyString());
    }

    @Test
    @DisplayName("4xx는 다시 보내도 똑같이 실패하므로 재시도 없이 바로 NEEDS_CHECK")
    void clientError_needsCheckImmediately() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("CREATED", 0)));
        fleetAnswers(400);

        dispatcher.dispatch(NO);

        verify(repository).markNeedsCheck(eq(NO), anyString());
        verify(repository, never()).markRetryPending(anyString(), anyString());
    }

    @Test
    @DisplayName("이미 전송된 작업은 다시 보내지 않는다")
    void notCreated_isNotSent() {
        when(repository.findByNo(NO)).thenReturn(Optional.of(order("SENT", 0)));

        dispatcher.dispatch(NO);

        verify(fleetClient, never()).sendOrder(any());
    }
}
