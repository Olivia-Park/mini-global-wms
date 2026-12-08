package com.jiwon.wms.transport;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jiwon.wms.integration.IntegrationLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 플릿 매니저(로봇 관제 시스템)에 HTTP 요청을 보내는 창구.
 * 보낸 내용과 받은 결과는 성공이든 실패든 전부 INTEGRATION_LOG에 남긴다.
 */
@Component
public class FleetClient {

    static final String ORDERS_PATH = "/fleet/orders";

    private final RestClient restClient;
    private final IntegrationLogRepository logRepository;
    private final ObjectMapper objectMapper;

    public FleetClient(@Value("${fleet.base-url}") String baseUrl,
                       @Value("${fleet.connect-timeout-ms}") long connectTimeoutMs,
                       @Value("${fleet.read-timeout-ms}") long readTimeoutMs,
                       IntegrationLogRepository logRepository,
                       ObjectMapper objectMapper) {
        // 시간 제한 설정: 로봇 쪽이 응답하지 않을 때 무한정 기다리지 않게 한다 (요구사항 N-05)
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.logRepository = logRepository;
        this.objectMapper = objectMapper;
    }

    /** 이송 지시 (R-01). 예외를 던지지 않고 결과를 FleetCallResult로 돌려준다 */
    public FleetCallResult sendOrder(FleetOrderRequest request) {
        String requestJson = toJson(request);
        long start = System.currentTimeMillis();
        FleetCallResult result;
        try {
            // exchange: 4xx/5xx 응답이어도 예외 없이 상태코드와 본문을 직접 꺼내 볼 수 있다
            result = restClient.post()
                    .uri(ORDERS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .exchange((req, res) -> new FleetCallResult(
                            res.getStatusCode().value(),
                            new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8),
                            null,
                            System.currentTimeMillis() - start));
        } catch (RestClientException e) {
            // 접속 실패·시간 초과: 응답 자체가 없으므로 상태코드는 null
            result = new FleetCallResult(null, null, e.getMessage(), System.currentTimeMillis() - start);
        }
        logRepository.insert(request.orderNo(), IntegrationLogRepository.OUTBOUND, ORDERS_PATH,
                requestJson, result.error() != null ? "ERROR: " + result.error() : result.body(),
                result.httpStatus(), (int) result.durationMs());
        return result;
    }

    /**
     * 작업 상태 조회 (R-02). 대사 배치가 "로봇 쪽 기록으로는 이 작업이 어떻게 됐나"를 물어볼 때 쓴다.
     * 404면 플릿 매니저가 이 작업을 모른다는 뜻 (예: 플릿 매니저가 재시작되며 기록을 잃음)
     */
    public FleetLookup getOrder(String orderNo) {
        String path = ORDERS_PATH + "/" + orderNo;
        long start = System.currentTimeMillis();
        FleetCallResult result;
        try {
            result = restClient.get()
                    .uri(ORDERS_PATH + "/{orderNo}", orderNo)   // {orderNo}: 특수문자가 있어도 안전하게 주소에 넣어줌
                    .exchange((req, res) -> new FleetCallResult(
                            res.getStatusCode().value(),
                            new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8),
                            null,
                            System.currentTimeMillis() - start));
        } catch (RestClientException e) {
            result = new FleetCallResult(null, null, e.getMessage(), System.currentTimeMillis() - start);
        }
        logRepository.insert(orderNo, IntegrationLogRepository.OUTBOUND, "GET " + path, null,
                result.error() != null ? "ERROR: " + result.error() : result.body(),
                result.httpStatus(), (int) result.durationMs());

        if (result.httpStatus() == null || result.httpStatus() != 200) {
            return new FleetLookup(result.httpStatus(), null, null, result.error());
        }
        try {
            FleetOrderStatus body = objectMapper.readValue(result.body(), FleetOrderStatus.class);
            return new FleetLookup(200, body.status(), body.robotId(), null);
        } catch (JsonProcessingException e) {
            return new FleetLookup(200, null, null, "응답 해석 실패: " + e.getOriginalMessage());
        }
    }

    /** 플릿 매니저 응답 중 필요한 칸만 받는다 (나머지 칸은 무시) */
    public record FleetOrderStatus(String orderNo, String status, String robotId) {
    }

    /** 조회 결과. httpStatus가 null이면 응답 없음, 404면 플릿 매니저가 모르는 작업 */
    public record FleetLookup(Integer httpStatus, String status, String robotId, String error) {
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }

    /** 이송 지시 본문 */
    public record FleetOrderRequest(String orderNo, String plantCode, String itemCode, String lotNo,
                                    int qty, String fromLoc, String toLoc) {
    }

    /** 호출 결과. httpStatus가 null이면 응답 자체를 못 받은 것(접속 실패·시간 초과) */
    public record FleetCallResult(Integer httpStatus, String body, String error, long durationMs) {
        public boolean accepted() {
            return httpStatus != null && httpStatus >= 200 && httpStatus < 300;
        }
    }
}
