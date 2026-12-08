package com.jiwon.wms.integration;

import com.jiwon.wms.common.TimeUtil;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * INTEGRATION_LOG 기록 (요구사항 N-06).
 * WMS와 플릿 매니저 사이에 오간 모든 요청·응답을 작업번호 기준으로 남긴다.
 * 장애가 나면 "누가 무엇을 보냈고 무엇을 받았는지"를 작업번호 하나로 시간순 추적할 수 있다.
 */
@Repository
public class IntegrationLogRepository {

    public static final String OUTBOUND = "OUTBOUND";  // WMS → 로봇
    public static final String INBOUND = "INBOUND";    // 로봇 → WMS

    private final NamedParameterJdbcTemplate jdbc;

    public IntegrationLogRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 한 작업의 연동 로그를 시간순으로 (F-17: 화면의 작업 상세에서 사용) */
    public List<IntegrationLog> findByOrderNo(String orderNo) {
        return jdbc.query("""
                        SELECT log_id, order_no, direction, endpoint, request_body, response_body,
                               http_status, duration_ms, created_at
                          FROM dbo.INTEGRATION_LOG
                         WHERE order_no = :no
                         ORDER BY log_id
                        """,
                new MapSqlParameterSource("no", orderNo),
                (rs, rowNum) -> new IntegrationLog(
                        rs.getLong("log_id"),
                        rs.getString("order_no"),
                        rs.getString("direction"),
                        rs.getString("endpoint"),
                        rs.getString("request_body"),
                        rs.getString("response_body"),
                        (Integer) rs.getObject("http_status"),
                        (Integer) rs.getObject("duration_ms"),
                        TimeUtil.utc(rs, "created_at")));
    }

    /** http_status, duration_ms는 NULL일 수 있어서(응답 없음) int가 아닌 Integer로 받는다 */
    public record IntegrationLog(long logId, String orderNo, String direction, String endpoint,
                                 String requestBody, String responseBody, Integer httpStatus,
                                 Integer durationMs, Instant createdAt) {
    }

    public void insert(String orderNo, String direction, String endpoint, String requestBody,
                       String responseBody, Integer httpStatus, Integer durationMs) {
        jdbc.update("""
                        INSERT INTO dbo.INTEGRATION_LOG
                               (order_no, direction, endpoint, request_body, response_body, http_status, duration_ms)
                        VALUES (:no, :dir, :endpoint, :req, :res, :status, :ms)
                        """,
                new MapSqlParameterSource()
                        .addValue("no", orderNo).addValue("dir", direction).addValue("endpoint", endpoint)
                        .addValue("req", requestBody).addValue("res", responseBody)
                        .addValue("status", httpStatus).addValue("ms", durationMs));
    }
}
