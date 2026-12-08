package com.jiwon.fleet;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;

/**
 * 가짜 플릿 매니저 API.
 * R-01 이송 지시 접수, R-02 작업 상태 조회 (12/6 대사 배치가 사용)
 */
@Tag(name = "플릿 매니저")
@RestController
@RequestMapping("/fleet/orders")
@CrossOrigin(origins = "http://localhost:8080")   // 관리자 화면(8080)에서 로봇 쪽 기록을 조회할 수 있게 허용
public class FleetOrderController {

    private final FleetOrderStore store;
    private final RobotSimulator simulator;
    private final ChaosSettings chaos;

    public FleetOrderController(FleetOrderStore store, RobotSimulator simulator, ChaosSettings chaos) {
        this.store = store;
        this.simulator = simulator;
        this.chaos = chaos;
    }

    /**
     * R-01 이송 지시 접수. 실제 이송은 나중에 일어나므로 "접수했다"는 202 Accepted로 즉시 답한다.
     * 같은 작업번호가 또 오면(WMS 재시도 등) 로봇을 한 번 더 보내지 않고 기존 상태만 알려준다.
     */
    @Operation(summary = "이송 지시 접수 (R-01)")
    @PostMapping
    public ResponseEntity<Map<String, Object>> accept(@RequestBody FleetOrderRequest req) throws InterruptedException {
        if (req.orderNo() == null || req.orderNo().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "orderNo는 필수입니다"));
        }
        // [장애 모드] 응답 지연: WMS의 응답 대기 한도(5초)를 넘기면 WMS는 "응답 없음"으로 처리한다
        if (chaos.acceptDelayMs() > 0) {
            Thread.sleep(chaos.acceptDelayMs());
        }
        // [장애 모드] 일시적 오류: 작업을 저장하기 전에 거부해서, WMS가 재시도하면 성공할 수 있게 한다
        if (chaos.shouldFailAccept()) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "[장애 모드] 일시적 오류로 접수하지 못했습니다"));
        }
        FleetOrder newOrder = new FleetOrder(req.orderNo(), req.plantCode(), req.itemCode(), req.lotNo(),
                req.qty(), req.fromLoc(), req.toLoc(), "ACCEPTED", null, Instant.now());
        FleetOrder existing = store.putIfAbsent(newOrder);
        if (existing != null) {
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .body(Map.of("orderNo", req.orderNo(), "status", existing.status(), "duplicate", true));
        }
        simulator.start(req.orderNo());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(Map.of("orderNo", req.orderNo(), "status", "ACCEPTED", "duplicate", false));
    }

    @Operation(summary = "작업 상태 조회 (R-02)")
    @GetMapping("/{orderNo}")
    public ResponseEntity<FleetOrder> get(@PathVariable String orderNo) {
        return store.find(orderNo)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @Operation(summary = "전체 작업 목록 (확인용)")
    @GetMapping
    public Collection<FleetOrder> list() {
        return store.all();
    }
}
