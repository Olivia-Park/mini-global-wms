package com.jiwon.wms.common;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 서버와 DB가 살아 있는지 확인하는 API.
 * 오늘(12/3)의 목표인 "서버가 MS-SQL에 접속된다"를 이 API 하나로 확인한다.
 */
@RestController
public class HealthController {

    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("server", "UP");
        try {
            // DB에 가장 가벼운 질문을 던져서 접속 여부와 현재 DB 이름을 확인
            String dbName = jdbc.queryForObject("SELECT DB_NAME()", String.class);
            Integer plantCount = jdbc.queryForObject("SELECT COUNT(*) FROM dbo.PLANT", Integer.class);
            result.put("db", "UP");
            result.put("database", dbName);
            result.put("plantCount", plantCount);
        } catch (Exception e) {
            result.put("db", "DOWN");
            result.put("reason", e.getMessage());
        }
        return result;
    }
}
