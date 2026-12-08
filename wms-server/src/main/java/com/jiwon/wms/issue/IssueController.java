package com.jiwon.wms.issue;

import com.jiwon.wms.transport.TransportDispatcher;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * A-04 출고 지시 API.
 * 처리 순서: [트랜잭션 1] 재고 예약 + 작업 생성 → 커밋 → 플릿 매니저에 이송 지시 → 상태 SENT
 * 로봇의 진행·완료 보고는 나중에 /api/amr/callbacks로 따로 들어온다 (비동기).
 */
@Tag(name = "출고")
@RestController
@RequestMapping("/api/issues")
public class IssueController {

    private final IssueService issueService;
    private final TransportDispatcher dispatcher;

    public IssueController(IssueService issueService, TransportDispatcher dispatcher) {
        this.issueService = issueService;
        this.dispatcher = dispatcher;
    }

    @Operation(summary = "출고 지시", description = "가용 재고를 예약하고 AMR 이송 작업을 만들어 플릿 매니저에 보낸다")
    @PostMapping
    public ResponseEntity<IssueResponse> issue(@Valid @RequestBody IssueRequest request) {
        String orderNo = issueService.createOrder(request);   // 여기서 커밋됨
        String status = dispatcher.dispatch(orderNo);         // 트랜잭션 밖에서 전송
        return ResponseEntity.status(HttpStatus.CREATED).body(new IssueResponse(orderNo, status));
    }
}
