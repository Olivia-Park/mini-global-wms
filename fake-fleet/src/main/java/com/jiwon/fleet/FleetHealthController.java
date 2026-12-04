package com.jiwon.fleet;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 플릿 매니저가 살아 있는지 확인하는 API. 이송 지시(R-01)·상태 조회(R-02)·장애 모드(R-03)는 12/5~12/6에 추가한다.
 */
@RestController
public class FleetHealthController {

    @GetMapping("/fleet/health")
    public Map<String, String> health() {
        return Map.of("fleet", "UP");
    }
}
