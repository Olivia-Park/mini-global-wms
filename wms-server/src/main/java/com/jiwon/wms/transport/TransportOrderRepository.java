package com.jiwon.wms.transport;

import com.jiwon.wms.common.TimeUtil;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * TRANSPORT_ORDER 테이블 접근.
 *
 * 상태를 바꾸는 UPDATE에는 항상 "지금 상태가 무엇일 때만"이라는 조건(WHERE status IN ...)을 붙인다.
 * - 이미 COMPLETED인 작업에 완료 보고가 또 오면 → 조건에 안 맞아 0건 변경 → 중복으로 판단하고 무시 (요구사항 N-04)
 * - 끝난 작업이 다른 상태로 되돌아가는 일도 막는다
 * 반환값(바뀐 줄 수)이 1이면 "이번 요청이 상태를 바꿨다", 0이면 "바꿀 수 없는 상태였다"는 뜻이다.
 */
@Repository
public class TransportOrderRepository {

    private static final RowMapper<TransportOrder> MAPPER = (rs, rowNum) -> new TransportOrder(
            rs.getString("order_no"),
            rs.getString("plant_code"),
            rs.getString("item_code"),
            rs.getString("lot_no"),
            rs.getInt("qty"),
            rs.getString("from_loc"),
            rs.getString("to_loc"),
            rs.getString("status"),
            rs.getString("robot_id"),
            rs.getInt("retry_count"),
            rs.getString("last_error"),
            TimeUtil.utc(rs, "created_at"),
            TimeUtil.utc(rs, "sent_at"),
            TimeUtil.utc(rs, "completed_at"),
            TimeUtil.utc(rs, "updated_at"));

    private final NamedParameterJdbcTemplate jdbc;

    public TransportOrderRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 다음 작업번호 만들기. 예) T-KR-ASAN-20261205-0001 (법인 + 현지 날짜 + 그날의 순번)
     *
     * WITH (UPDLOCK, HOLDLOCK): 두 출고 지시가 동시에 들어와 둘 다 "오늘 마지막 번호는 3이네" 하고
     * 똑같이 4번을 쓰는 것을 막는다. 먼저 읽은 쪽의 트랜잭션이 끝날 때까지 다음 쪽이 기다린다.
     * 그래서 반드시 트랜잭션 안에서 호출해야 한다.
     */
    public String nextOrderNo(String plantCode, String localDate) {
        String prefix = "T-" + plantCode + "-" + localDate + "-";
        Integer next = jdbc.queryForObject("""
                        SELECT ISNULL(MAX(CAST(RIGHT(order_no, 4) AS INT)), 0) + 1
                          FROM dbo.TRANSPORT_ORDER WITH (UPDLOCK, HOLDLOCK)
                         WHERE order_no LIKE :pattern
                        """,
                new MapSqlParameterSource("pattern", prefix + "%"), Integer.class);
        return prefix + String.format("%04d", next == null ? 1 : next);
    }

    public void insert(String orderNo, String plantCode, String itemCode, String lotNo, int qty,
                       String fromLoc, String toLoc) {
        jdbc.update("""
                        INSERT INTO dbo.TRANSPORT_ORDER
                               (order_no, plant_code, item_code, lot_no, qty, from_loc, to_loc, status)
                        VALUES (:no, :plant, :item, :lot, :qty, :fromLoc, :toLoc, 'CREATED')
                        """,
                new MapSqlParameterSource()
                        .addValue("no", orderNo).addValue("plant", plantCode)
                        .addValue("item", itemCode).addValue("lot", lotNo).addValue("qty", qty)
                        .addValue("fromLoc", fromLoc).addValue("toLoc", toLoc));
    }

    public Optional<TransportOrder> findByNo(String orderNo) {
        return jdbc.query("SELECT * FROM dbo.TRANSPORT_ORDER WHERE order_no = :no",
                new MapSqlParameterSource("no", orderNo), MAPPER).stream().findFirst();
    }

    /** 작업 목록 (A-05). 법인 필수, 상태는 선택. 최신순 */
    public List<TransportOrder> search(String plantCode, String status, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT TOP (:limit) * FROM dbo.TRANSPORT_ORDER WHERE plant_code = :plant");
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", limit).addValue("plant", plantCode);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = :status");
            params.addValue("status", status);
        }
        sql.append(" ORDER BY created_at DESC, order_no DESC");
        return jdbc.query(sql.toString(), params, MAPPER);
    }

    /** 플릿 매니저가 지시를 접수함 → SENT */
    public int markSent(String orderNo) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'SENT', sent_at = SYSUTCDATETIME(), last_error = NULL,
                               updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status IN ('CREATED', 'NEEDS_CHECK')
                        """,
                new MapSqlParameterSource("no", orderNo));
    }

    /**
     * 확인 필요 → NEEDS_CHECK (사람이 확인해야 하는 상태). 예약은 유지한다.
     * - 전송 재시도를 다 써도 실패했을 때 (CREATED에서)
     * - 대사 배치가 플릿 매니저에서 작업을 찾지 못했을 때 (SENT·IN_PROGRESS에서)
     */
    public int markNeedsCheck(String orderNo, String error) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'NEEDS_CHECK', last_error = :err, updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status IN ('CREATED', 'SENT', 'IN_PROGRESS')
                        """,
                new MapSqlParameterSource("no", orderNo).addValue("err", truncate(error)));
    }

    /** 전송 실패, 재시도 예정: 상태는 CREATED 그대로 두고 횟수와 실패 이유만 남긴다 */
    public int markRetryPending(String orderNo, String error) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET retry_count = retry_count + 1, last_error = :err, updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status = 'CREATED'
                        """,
                new MapSqlParameterSource("no", orderNo).addValue("err", truncate(error)));
    }

    /** 아직 전송되지 않은 작업 전체 (재시도 스케줄러용). 오래된 것부터 */
    public List<TransportOrder> findCreated() {
        return jdbc.query("""
                        SELECT * FROM dbo.TRANSPORT_ORDER
                         WHERE status = 'CREATED'
                         ORDER BY created_at
                        """,
                new MapSqlParameterSource(), MAPPER);
    }

    /**
     * 진행 중인데 오래 소식이 없는 작업 (대사 배치용).
     * 마지막 상태 변경(updated_at)이 staleMs보다 오래된 SENT·IN_PROGRESS 작업.
     * DATEADD(ms, -:ms, SYSUTCDATETIME()) = 지금(UTC)에서 staleMs만큼 뺀 시각
     */
    public List<TransportOrder> findStale(long staleMs) {
        return jdbc.query("""
                        SELECT * FROM dbo.TRANSPORT_ORDER
                         WHERE status IN ('SENT', 'IN_PROGRESS')
                           AND updated_at < DATEADD(ms, -:ms, SYSUTCDATETIME())
                         ORDER BY updated_at
                        """,
                new MapSqlParameterSource("ms", staleMs), MAPPER);
    }

    /** 재전송 (F-15): NEEDS_CHECK 작업을 처음 상태(CREATED, 재시도 0회)로 되돌린다 */
    public int resetForResend(String orderNo) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'CREATED', retry_count = 0, last_error = NULL, updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status = 'NEEDS_CHECK'
                        """,
                new MapSqlParameterSource("no", orderNo));
    }

    /** 취소 (F-15): NEEDS_CHECK 작업만 취소할 수 있다 (로봇이 움직이는 중인 작업은 취소하면 실물과 장부가 어긋남) */
    public int markCanceled(String orderNo, String reason) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'CANCELED', last_error = :reason, updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status = 'NEEDS_CHECK'
                        """,
                new MapSqlParameterSource("no", orderNo).addValue("reason", truncate(reason)));
    }

    /** 로봇 배정·출발 → IN_PROGRESS */
    public int markInProgress(String orderNo, String robotId) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'IN_PROGRESS', robot_id = COALESCE(:robot, robot_id),
                               updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status IN ('CREATED', 'SENT', 'NEEDS_CHECK')
                        """,
                new MapSqlParameterSource("no", orderNo).addValue("robot", robotId));
    }

    /**
     * 완료 → COMPLETED.
     * NEEDS_CHECK에서도 완료로 갈 수 있게 한다: 전송 응답만 늦었을 뿐 로봇은 실제로 지시를 받아 일했을 수 있기 때문.
     */
    public int markCompleted(String orderNo, String robotId) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'COMPLETED', robot_id = COALESCE(:robot, robot_id),
                               completed_at = SYSUTCDATETIME(), updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status IN ('CREATED', 'SENT', 'IN_PROGRESS', 'NEEDS_CHECK')
                        """,
                new MapSqlParameterSource("no", orderNo).addValue("robot", robotId));
    }

    /** 로봇 실패 → FAILED */
    public int markFailed(String orderNo, String robotId, String error) {
        return jdbc.update("""
                        UPDATE dbo.TRANSPORT_ORDER
                           SET status = 'FAILED', robot_id = COALESCE(:robot, robot_id),
                               last_error = :err, updated_at = SYSUTCDATETIME()
                         WHERE order_no = :no AND status IN ('CREATED', 'SENT', 'IN_PROGRESS', 'NEEDS_CHECK')
                        """,
                new MapSqlParameterSource("no", orderNo).addValue("robot", robotId)
                        .addValue("err", truncate(error)));
    }

    /** last_error 컬럼이 200자라서 넘치면 잘라서 저장 (넘치면 UPDATE 자체가 실패하므로) */
    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= 200 ? s : s.substring(0, 197) + "...";
    }
}
