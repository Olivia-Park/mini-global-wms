package com.jiwon.wms.transport;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.stock.StockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.jiwon.wms.transport.TestOrders.NO;
import static com.jiwon.wms.transport.TestOrders.order;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 사람이 하는 재전송·취소는 확인 필요(NEEDS_CHECK) 상태에서만 허용되는지 검사 */
class TransportAdminServiceTest {

    private TransportOrderRepository orderRepository;
    private TransportDispatcher dispatcher;
    private StockRepository stockRepository;
    private TransportAdminService service;

    @BeforeEach
    void setUp() {
        orderRepository = mock(TransportOrderRepository.class);
        dispatcher = mock(TransportDispatcher.class);
        stockRepository = mock(StockRepository.class);
        service = new TransportAdminService(orderRepository, dispatcher, stockRepository);
    }

    @Test
    @DisplayName("확인 필요 작업 취소: CANCELED + 예약 해제")
    void cancel_releasesReservation() {
        when(orderRepository.findByNo(NO)).thenReturn(Optional.of(order("NEEDS_CHECK", 3)));
        when(orderRepository.markCanceled(NO, "현장 확인 결과 불필요")).thenReturn(1);

        String status = service.cancel(NO, "현장 확인 결과 불필요");

        assertThat(status).isEqualTo("CANCELED");
        verify(stockRepository).releaseReservation("KR-ASAN", "A-01-01-01", "WM-1001", "L20261201-1", 10);
    }

    @Test
    @DisplayName("완료된 작업은 취소할 수 없다 → 409, 예약도 건드리지 않음")
    void cancelCompleted_isConflict() {
        when(orderRepository.findByNo(NO)).thenReturn(Optional.of(order("COMPLETED", 0)));
        when(orderRepository.markCanceled(anyString(), anyString())).thenReturn(0);

        assertThatThrownBy(() -> service.cancel(NO, null))
                .isInstanceOf(WmsException.class)
                .hasMessageContaining("취소는")
                .hasMessageContaining("COMPLETED");
        verifyNoInteractions(stockRepository);
    }

    @Test
    @DisplayName("진행 중인 작업은 재전송할 수 없다 → 409, 플릿 매니저에 보내지 않음")
    void resendInProgress_isConflict() {
        when(orderRepository.findByNo(NO)).thenReturn(Optional.of(order("IN_PROGRESS", 0)));
        when(orderRepository.resetForResend(NO)).thenReturn(0);

        assertThatThrownBy(() -> service.resend(NO))
                .isInstanceOf(WmsException.class)
                .extracting("code").isEqualTo("INVALID_STATE");
        verify(dispatcher, never()).dispatch(anyString());
    }
}
