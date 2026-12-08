package com.jiwon.wms.transport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiwon.wms.common.WmsException;
import com.jiwon.wms.integration.IntegrationLogRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * A-06 로봇 상태 보고 수신 API. 플릿 매니저가 호출한다.
 *
 * 받은 보고는 처리 결과와 상관없이 INTEGRATION_LOG에 남긴다(요구사항 N-06).
 * 로그는 처리 트랜잭션 밖에서 쓰기 때문에, 처리가 실패해 롤백돼도 "이런 보고가 왔었다"는 기록은 남는다.
 */
@Tag(name = "AMR 이송 작업")
@RestController
@RequestMapping("/api/amr/callbacks")
public class AmrCallbackController {

    private static final String PATH = "/api/amr/callbacks";

    private final AmrCallbackService callbackService;
    private final IntegrationLogRepository logRepository;
    private final ObjectMapper objectMapper;

    public AmrCallbackController(AmrCallbackService callbackService, IntegrationLogRepository logRepository,
                                 ObjectMapper objectMapper) {
        this.callbackService = callbackService;
        this.logRepository = logRepository;
        this.objectMapper = objectMapper;
    }

    @Operation(summary = "로봇 상태 보고 수신", description = "플릿 매니저 전용. 같은 보고가 다시 와도 한 번만 반영하고 200(IGNORED)으로 답한다")
    @PostMapping
    public Map<String, String> receive(@Valid @RequestBody AmrCallbackRequest request) {
        long start = System.currentTimeMillis();
        try {
            String result = callbackService.handle(request);
            Map<String, String> body = Map.of("orderNo", request.orderNo(), "result", result);
            log(request, toJson(body), 200, start);
            return body;
        } catch (WmsException e) {
            log(request, e.getCode() + ": " + e.getMessage(), e.getStatus().value(), start);
            throw e;
        } catch (RuntimeException e) {
            log(request, "INTERNAL_ERROR: " + e.getMessage(), 500, start);
            throw e;
        }
    }

    private void log(AmrCallbackRequest request, String response, int status, long start) {
        logRepository.insert(request.orderNo(), IntegrationLogRepository.INBOUND, PATH,
                toJson(request), response, status, (int) (System.currentTimeMillis() - start));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }
}
