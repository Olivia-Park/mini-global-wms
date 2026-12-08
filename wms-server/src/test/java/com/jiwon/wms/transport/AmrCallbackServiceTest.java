package com.jiwon.wms.transport;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.stock.StockRepository;
import com.jiwon.wms.txn.StockTxnRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static com.jiwon.wms.transport.TestOrders.NO;
import static com.jiwon.wms.transport.TestOrders.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 로봇 보고 처리 검사. 핵심은 "같은 완료 보고가 두 번 와도 재고는 한 번만 움직인다"(멱등성).
 */
class AmrCallbackServiceTest {

    private TransportOrderRepository orderRepository;
    private StockRepository stockRepository;
    private StockTxnRepository txnRepository;
    private AmrCallbackService service;

    @BeforeEach
    void setUp() {
        orderRepository = mock(TransportOrderRepository.class);
        stockRepository = mock(StockRepository.class);
        txnRepository = mock(StockTxnRepository.class);
        service = new AmrCallbackService(orderRepository, stockRepository, txnRepository);
        when(orderRepository.findByNo(NO)).thenReturn(Optional.of(order("IN_PROGRESS", 0)));
    }

    private static AmrCallbackRequest report(String status) {
        return new AmrCallbackRequest(NO, "AMR-01", status, Instant.now(), null);
    }

    @Test
    @DisplayName("첫 완료 보고: 예약분 차감 + 도착지 증가 + 이동 이력")
    void completed_movesStock() {
        when(orderRepository.markCompleted(NO, "AMR-01")).thenReturn(1);
        when(stockRepository.consumeReserved("KR-ASAN", "A-01-01-01", "WM-1001", "L20261201-1", 10)).thenReturn(1);

        String result = service.handle(report("COMPLETED"));

        assertThat(result).isEqualTo(AmrCallbackService.APPLIED);
        verify(stockRepository).increase("KR-ASAN", "LINE-1", "WM-1001", "L20261201-1", 10);
        verify(txnRepository).insert("KR-ASAN", "MOVE", "WM-1001", "L20261201-1", 10,
                "A-01-01-01", "LINE-1", NO, "AMR:AMR-01");
    }

    @Test
    @DisplayName("같은 완료 보고가 또 오면 IGNORED, 재고는 건드리지 않는다")
    void duplicateCompleted_isIgnored() {
        when(orderRepository.markCompleted(NO, "AMR-01")).thenReturn(0);   // 이미 COMPLETED라 바뀐 줄이 없음

        String result = service.handle(report("COMPLETED"));

        assertThat(result).isEqualTo(AmrCallbackService.IGNORED);
        verifyNoInteractions(stockRepository, txnRepository);
    }

    @Test
    @DisplayName("예약 재고가 없으면 예외 → 트랜잭션 전체 롤백 (상태만 완료되는 일 방지)")
    void completedWithoutReservation_throws() {
        when(orderRepository.markCompleted(NO, "AMR-01")).thenReturn(1);
        when(stockRepository.consumeReserved(anyString(), anyString(), anyString(), anyString(), anyInt())).thenReturn(0);

        assertThatThrownBy(() -> service.handle(report("COMPLETED")))
                .isInstanceOf(IllegalStateException.class);
        verify(stockRepository, never()).increase(anyString(), anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("실패 보고: FAILED + 예약 해제 (실제 수량은 그대로)")
    void failed_releasesReservation() {
        when(orderRepository.markFailed(NO, "AMR-01", "로봇 실패 보고")).thenReturn(1);

        String result = service.handle(report("FAILED"));

        assertThat(result).isEqualTo(AmrCallbackService.APPLIED);
        verify(stockRepository).releaseReservation("KR-ASAN", "A-01-01-01", "WM-1001", "L20261201-1", 10);
        verify(stockRepository, never()).increase(anyString(), anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("모르는 상태값은 400 INVALID_STATUS")
    void unknownStatus_isRejected() {
        assertThatThrownBy(() -> service.handle(report("FLYING")))
                .isInstanceOf(WmsException.class)
                .hasMessageContaining("FLYING");
    }

    @Test
    @DisplayName("없는 작업번호는 404 ORDER_NOT_FOUND")
    void unknownOrder_isNotFound() {
        AmrCallbackRequest unknown = new AmrCallbackRequest("T-NONE", "AMR-01", "COMPLETED", Instant.now(), null);
        when(orderRepository.findByNo("T-NONE")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.handle(unknown))
                .isInstanceOf(WmsException.class)
                .extracting("code").isEqualTo("ORDER_NOT_FOUND");
    }
}
