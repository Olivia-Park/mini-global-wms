package com.jiwon.wms.issue;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.master.MasterDataValidator;
import com.jiwon.wms.plant.PlantRepository;
import com.jiwon.wms.stock.StockRepository;
import com.jiwon.wms.stock.StockView;
import com.jiwon.wms.transport.TransportOrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 출고 지시 - 트랜잭션 1: 재고 예약 + 이송 작업 생성 (요구사항 F-04, F-05)
 *
 * 왜 재고를 바로 빼지 않고 "예약"만 하나:
 * 지시 순간에는 물건이 아직 선반에 있다. 로봇이 실제로 옮겨야 재고가 움직인 것이다.
 * 바로 빼버리면 로봇이 실패했을 때 되돌리는 처리가 복잡해지고, 그사이 장부와 실물이 달라진다.
 * 예약해 두면 다른 출고가 같은 재고를 가져가는 것은 막으면서, 실패하면 예약만 풀면 된다.
 */
@Service
public class IssueService {

    private static final DateTimeFormatter YYYYMMDD = DateTimeFormatter.BASIC_ISO_DATE;

    private final MasterDataValidator validator;
    private final StockRepository stockRepository;
    private final TransportOrderRepository orderRepository;
    private final PlantRepository plantRepository;

    public IssueService(MasterDataValidator validator, StockRepository stockRepository,
                        TransportOrderRepository orderRepository, PlantRepository plantRepository) {
        this.validator = validator;
        this.stockRepository = stockRepository;
        this.orderRepository = orderRepository;
        this.plantRepository = plantRepository;
    }

    /** @return 만들어진 작업번호. 이 메서드가 끝나면 커밋되어 다른 요청(로봇 콜백 포함)이 작업을 볼 수 있다 */
    @Transactional
    public String createOrder(IssueRequest req) {
        // 1) 기준정보 검사
        validator.requirePlant(req.plantCode());
        validator.requireItem(req.itemCode());
        String fromType = validator.requireLocation(req.plantCode(), req.fromLoc());
        validator.requireLocation(req.plantCode(), req.toLoc());

        // 2) 업무 규칙
        if (req.fromLoc().equals(req.toLoc())) {
            throw new WmsException(HttpStatus.BAD_REQUEST, "SAME_LOCATION", "출발지와 도착지가 같습니다: " + req.fromLoc());
        }
        if ("LINE".equals(fromType)) {
            throw new WmsException(HttpStatus.BAD_REQUEST, "INVALID_LOCATION_TYPE",
                    "생산 라인(" + req.fromLoc() + ")에서는 출고할 수 없습니다. 라인에 투입된 자재는 생산에 쓰입니다.");
        }

        // 3) 재고 예약: 가용 재고가 충분할 때만 성공 (F-05)
        int reserved = stockRepository.reserve(req.plantCode(), req.fromLoc(), req.itemCode(), req.lotNo(), req.qty());
        if (reserved == 0) {
            int available = stockRepository.findOne(req.plantCode(), req.fromLoc(), req.itemCode(), req.lotNo())
                    .map(StockView::availableQty).orElse(0);
            throw new WmsException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                    "가용 재고 " + available + "개, 요청 " + req.qty() + "개");
        }

        // 4) 작업번호: 법인 현지 날짜 기준 (멕시코 공장의 '오늘'은 한국의 '오늘'과 다를 수 있음)
        String timeZone = plantRepository.findTimeZone(req.plantCode());
        // toLocalDate(): 시간대 정보를 떼고 날짜만 꺼낸다. 떼지 않으면 "20261205+0900"처럼 시간대까지 붙는다
        String localDate = ZonedDateTime.now(ZoneId.of(timeZone)).toLocalDate().format(YYYYMMDD);
        String orderNo = orderRepository.nextOrderNo(req.plantCode(), localDate);

        // 5) 이송 작업 생성 (상태 CREATED)
        orderRepository.insert(orderNo, req.plantCode(), req.itemCode(), req.lotNo(), req.qty(),
                req.fromLoc(), req.toLoc());
        return orderNo;
    }
}
