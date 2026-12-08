package com.jiwon.wms.transport;

import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.integration.IntegrationLogRepository;
import com.jiwon.wms.integration.IntegrationLogRepository.IntegrationLog;
import com.jiwon.wms.master.MasterDataValidator;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 이송 작업 API.
 * A-05 목록·단건 조회 (F-14), A-08 재전송·취소 (F-15), 작업별 연동 로그 (F-17)
 */
@Tag(name = "AMR 이송 작업")
@RestController
@RequestMapping("/api/transport-orders")
public class TransportOrderController {

    private final TransportOrderRepository orderRepository;
    private final MasterDataValidator validator;
    private final TransportAdminService adminService;
    private final IntegrationLogRepository logRepository;

    public TransportOrderController(TransportOrderRepository orderRepository, MasterDataValidator validator,
                                    TransportAdminService adminService, IntegrationLogRepository logRepository) {
        this.orderRepository = orderRepository;
        this.validator = validator;
        this.adminService = adminService;
        this.logRepository = logRepository;
    }

    @Operation(summary = "이송 작업 목록", description = "법인 필수, 상태 선택. 최신순 최대 limit건(기본 50)")
    @GetMapping
    public List<TransportOrder> search(@RequestParam("plant") String plant,
                                       @RequestParam(value = "status", required = false) String status,
                                       @RequestParam(value = "limit", defaultValue = "50") int limit) {
        validator.requirePlant(plant);
        return orderRepository.search(plant, status, Math.max(1, Math.min(limit, 200)));
    }

    @Operation(summary = "이송 작업 한 건 조회")
    @GetMapping("/{orderNo}")
    public TransportOrder get(@PathVariable String orderNo) {
        return orderRepository.findByNo(orderNo)
                .orElseThrow(() -> new WmsException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND",
                        "없는 작업번호입니다: " + orderNo));
    }

    @Operation(summary = "작업별 연동 로그", description = "WMS와 플릿 매니저가 주고받은 요청·응답을 시간순으로")
    @GetMapping("/{orderNo}/logs")
    public List<IntegrationLog> logs(@PathVariable String orderNo) {
        return logRepository.findByOrderNo(orderNo);
    }

    @Operation(summary = "재전송", description = "확인 필요(NEEDS_CHECK) 작업을 플릿 매니저에 다시 보낸다")
    @PostMapping("/{orderNo}/resend")
    public Map<String, String> resend(@PathVariable String orderNo) {
        return Map.of("orderNo", orderNo, "status", adminService.resend(orderNo));
    }

    @Operation(summary = "취소", description = "확인 필요(NEEDS_CHECK) 작업을 취소하고 재고 예약을 푼다. 본문 예: {\"reason\": \"현장 확인 결과 불필요\"}")
    @PostMapping("/{orderNo}/cancel")
    public Map<String, String> cancel(@PathVariable String orderNo,
                                      @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? null : body.get("reason");
        return Map.of("orderNo", orderNo, "status", adminService.cancel(orderNo, reason));
    }
}
