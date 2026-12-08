package com.jiwon.fleet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.time.Instant;

/**
 * 로봇 상태를 WMS에 알리는 창구 (콜백). WMS의 /api/amr/callbacks를 호출한다.
 */
@Component
public class WmsCallbackClient {

    private static final Logger log = LoggerFactory.getLogger(WmsCallbackClient.class);

    private final RestClient restClient;
    private final String callbackUrl;

    public WmsCallbackClient(@Value("${wms.callback-url}") String callbackUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.callbackUrl = callbackUrl;
    }

    /** @return WMS가 2xx로 받았으면 true */
    public boolean send(String orderNo, String robotId, String status, String message) {
        CallbackPayload payload = new CallbackPayload(orderNo, robotId, status, Instant.now(), message);
        try {
            String response = restClient.post()
                    .uri(callbackUrl)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            log.info("콜백 전송 성공 {} {} → WMS 응답 {}", orderNo, status, response);
            return true;
        } catch (RestClientException e) {
            log.warn("콜백 전송 실패 {} {} - {}", orderNo, status, e.getMessage());
            return false;
        }
    }

    /** 콜백 본문. 필드 이름은 WMS의 AmrCallbackRequest와 같아야 한다 */
    public record CallbackPayload(String orderNo, String robotId, String status, Instant eventAt, String message) {
    }
}
