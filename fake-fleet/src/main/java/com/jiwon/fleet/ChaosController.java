package com.jiwon.fleet;

import com.jiwon.fleet.ChaosSettings.ChaosRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * R-03 장애 모드 API. 예) {"acceptFailRate": 100} → 모든 이송 지시를 500으로 거부
 *
 * @CrossOrigin: WMS 관리자 화면(8080)에서 이 서버(9090)의 장애 모드 스위치를 직접 누를 수 있게 허용.
 * 브라우저는 기본적으로 다른 주소(포트가 다르면 다른 주소)로의 요청을 막는데(CORS), 이 주소만 풀어준다.
 */
@Tag(name = "장애 모드")
@RestController
@RequestMapping("/fleet/chaos")
@CrossOrigin(origins = "http://localhost:8080")
public class ChaosController {

    private final ChaosSettings settings;

    public ChaosController(ChaosSettings settings) {
        this.settings = settings;
    }

    @Operation(summary = "현재 장애 모드 설정")
    @GetMapping
    public ChaosRequest get() {
        return settings.snapshot();
    }

    @Operation(summary = "장애 모드 설정", description = "보낸 칸만 바뀐다. 실패율은 0~100(%)")
    @PostMapping
    public ChaosRequest set(@RequestBody ChaosRequest request) {
        settings.apply(request);
        return settings.snapshot();
    }

    @Operation(summary = "장애 모드 전부 끄기")
    @PostMapping("/reset")
    public ChaosRequest reset() {
        settings.reset();
        return settings.snapshot();
    }
}
