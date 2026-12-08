package com.jiwon.wms.admin;

import com.jiwon.wms.common.WmsException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 관리자 화면 → WMS → 플릿 매니저 장애 모드(R-03) 중계.
 *
 * 왜 중계하나:
 *  1) 브라우저는 다른 주소(8080 → 9090)로의 요청을 막는다(CORS). 화면이 WMS 한 곳하고만 대화하면 이 문제가 없다.
 *  2) 실무에서도 관리자 화면이 로봇 관제 시스템에 직접 붙지 않는다. 외부 시스템 연동은 서버(WMS)가 맡는 게 원칙.
 * 장애 모드는 시연·테스트용 기능이라 연동 로그(INTEGRATION_LOG)에는 남기지 않는다.
 */
@Tag(name = "관리자 화면 지원")
@RestController
@RequestMapping("/api/admin/fleet-chaos")
public class FleetChaosProxyController {

    private static final String CHAOS_PATH = "/fleet/chaos";

    private final RestClient restClient;

    public FleetChaosProxyController(@Value("${fleet.base-url}") String baseUrl,
                                     @Value("${fleet.connect-timeout-ms}") long connectTimeoutMs,
                                     @Value("${fleet.read-timeout-ms}") long readTimeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Operation(summary = "장애 모드 현재 설정 (플릿 매니저 연결 확인 겸용)")
    @GetMapping
    public ResponseEntity<String> get() {
        return forward(HttpMethod.GET, CHAOS_PATH, null);
    }

    @Operation(summary = "장애 모드 설정", description = "예: {\"acceptFailRate\": 100}. 보낸 칸만 바뀐다")
    @PostMapping
    public ResponseEntity<String> set(@RequestBody String body) {
        return forward(HttpMethod.POST, CHAOS_PATH, body);
    }

    @Operation(summary = "장애 모드 전부 끄기")
    @PostMapping("/reset")
    public ResponseEntity<String> reset() {
        return forward(HttpMethod.POST, CHAOS_PATH + "/reset", null);
    }

    /** 플릿 매니저의 응답(상태코드·본문)을 그대로 화면에 돌려준다. 연결이 안 되면 502 */
    private ResponseEntity<String> forward(HttpMethod method, String path, String body) {
        try {
            RestClient.RequestBodySpec spec = restClient.method(method).uri(path);
            if (body != null) {
                spec = spec.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            return spec.exchange((req, res) -> ResponseEntity.status(res.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
        } catch (RestClientException e) {
            throw new WmsException(HttpStatus.BAD_GATEWAY, "FLEET_UNAVAILABLE",
                    "플릿 매니저에 연결할 수 없습니다. FakeFleetApplication이 켜져 있는지 확인하세요.");
        }
    }
}
