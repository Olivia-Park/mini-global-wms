package com.jiwon.wms.issue;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.master.MasterDataValidator;
import com.jiwon.wms.plant.PlantRepository;
import com.jiwon.wms.stock.StockRepository;
import com.jiwon.wms.stock.StockView;
import com.jiwon.wms.transport.TransportOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 출고 지시의 업무 규칙과 작업번호(법인 현지 날짜) 검사 */
class IssueServiceTest {

    private MasterDataValidator validator;
    private StockRepository stockRepository;
    private TransportOrderRepository orderRepository;
    private PlantRepository plantRepository;
    private IssueService service;

    @BeforeEach
    void setUp() {
        validator = mock(MasterDataValidator.class);
        stockRepository = mock(StockRepository.class);
        orderRepository = mock(TransportOrderRepository.class);
        plantRepository = mock(PlantRepository.class);
        service = new IssueService(validator, stockRepository, orderRepository, plantRepository);
        when(validator.requireLocation(anyString(), eq("A-01-01-01"))).thenReturn("RACK");
        when(validator.requireLocation(anyString(), eq("LINE-1"))).thenReturn("LINE");
    }

    private static IssueRequest request(String from, String to, int qty) {
        return new IssueRequest("MX-01", "WM-1001", "L20261125-1", qty, from, to);
    }

    @Test
    @DisplayName("정상 출고: 재고 예약 → 작업번호는 법인 현지 날짜 → 작업 생성")
    void createOrder_usesPlantLocalDate() {
        when(stockRepository.reserve("MX-01", "A-01-01-01", "WM-1001", "L20261125-1", 10)).thenReturn(1);
        when(plantRepository.findTimeZone("MX-01")).thenReturn("America/Monterrey");
        String mexicoToday = ZonedDateTime.now(ZoneId.of("America/Monterrey")).toLocalDate()
                .format(DateTimeFormatter.BASIC_ISO_DATE);
        when(orderRepository.nextOrderNo("MX-01", mexicoToday)).thenReturn("T-MX-01-" + mexicoToday + "-0001");

        String orderNo = service.createOrder(request("A-01-01-01", "LINE-1", 10));

        assertThat(orderNo).isEqualTo("T-MX-01-" + mexicoToday + "-0001");
        assertThat(mexicoToday).hasSize(8).doesNotContain("+").doesNotContain("-");   // 시간대가 붙던 버그 재발 방지
        verify(orderRepository).insert(orderNo, "MX-01", "WM-1001", "L20261125-1", 10, "A-01-01-01", "LINE-1");
    }

    @Test
    @DisplayName("가용 재고가 모자라면 409, 메시지에 가용·요청 수량, 작업은 만들지 않음")
    void insufficientStock_isConflict() {
        when(stockRepository.reserve(anyString(), anyString(), anyString(), anyString(), anyInt())).thenReturn(0);
        when(stockRepository.findOne("MX-01", "A-01-01-01", "WM-1001", "L20261125-1")).thenReturn(Optional.of(
                new StockView("MX-01", "A-01-01-01", "WM-1001", "와이퍼 모터 A형", "L20261125-1", 140, 135, 5, Instant.now())));

        assertThatThrownBy(() -> service.createOrder(request("A-01-01-01", "LINE-1", 10)))
                .isInstanceOf(WmsException.class)
                .hasMessage("가용 재고 5개, 요청 10개");
        verify(orderRepository, never()).insert(anyString(), anyString(), anyString(), anyString(), anyInt(), anyString(), anyString());
    }

    @Test
    @DisplayName("출발지와 도착지가 같으면 400, 재고 예약도 하지 않음")
    void sameLocation_isRejected() {
        assertThatThrownBy(() -> service.createOrder(request("A-01-01-01", "A-01-01-01", 10)))
                .isInstanceOf(WmsException.class)
                .extracting("code").isEqualTo("SAME_LOCATION");
        verify(stockRepository, never()).reserve(anyString(), anyString(), anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("생산 라인에서는 출고할 수 없다 → 400")
    void fromLine_isRejected() {
        assertThatThrownBy(() -> service.createOrder(request("LINE-1", "A-01-01-01", 10)))
                .isInstanceOf(WmsException.class)
                .extracting("code").isEqualTo("INVALID_LOCATION_TYPE");
    }
}
