package com.jiwon.wms.stock;

import com.jiwon.wms.common.TimeUtil;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * STOCK 테이블 접근.
 * NamedParameterJdbcTemplate: SQL 안에 ? 대신 :plant 처럼 이름을 붙여서, 조건이 많아도 헷갈리지 않게 한다.
 */
@Repository
public class StockRepository {

    private static final String SELECT_VIEW = """
            SELECT s.plant_code, s.loc_code, s.item_code, i.item_name, s.lot_no,
                   s.qty, s.reserved_qty, s.qty - s.reserved_qty AS available_qty, s.updated_at
              FROM dbo.STOCK AS s
              JOIN dbo.ITEM  AS i ON i.item_code = s.item_code
            """;

    private static final RowMapper<StockView> VIEW_MAPPER = (rs, rowNum) -> new StockView(
            rs.getString("plant_code"),
            rs.getString("loc_code"),
            rs.getString("item_code"),
            rs.getString("item_name"),
            rs.getString("lot_no"),
            rs.getInt("qty"),
            rs.getInt("reserved_qty"),
            rs.getInt("available_qty"),
            TimeUtil.utc(rs, "updated_at"));

    private final NamedParameterJdbcTemplate jdbc;

    public StockRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 재고 조회 (A-02). 법인은 필수(요구사항 N-08), 로케이션·품목은 들어온 것만 조건에 붙인다.
     */
    public List<StockView> search(String plantCode, String locCode, String itemCode) {
        StringBuilder sql = new StringBuilder(SELECT_VIEW).append(" WHERE s.plant_code = :plant");
        MapSqlParameterSource params = new MapSqlParameterSource("plant", plantCode);
        if (locCode != null && !locCode.isBlank()) {
            sql.append(" AND s.loc_code = :loc");
            params.addValue("loc", locCode);
        }
        if (itemCode != null && !itemCode.isBlank()) {
            sql.append(" AND s.item_code = :item");
            params.addValue("item", itemCode);
        }
        sql.append(" ORDER BY s.loc_code, s.item_code, s.lot_no");
        return jdbc.query(sql.toString(), params, VIEW_MAPPER);
    }

    /** (법인 + 로케이션 + 품목 + 로트) 한 줄 조회 */
    public Optional<StockView> findOne(String plantCode, String locCode, String itemCode, String lotNo) {
        String sql = SELECT_VIEW + """
                 WHERE s.plant_code = :plant AND s.loc_code = :loc
                   AND s.item_code = :item AND s.lot_no = :lot
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("plant", plantCode).addValue("loc", locCode)
                .addValue("item", itemCode).addValue("lot", lotNo);
        return jdbc.query(sql, params, VIEW_MAPPER).stream().findFirst();
    }

    /**
     * 재고 예약 (출고 지시 때). 가용 재고가 충분할 때만 reserved_qty를 올린다.
     *
     * "확인하고 → 올리기"를 두 문장으로 나누면, 두 요청이 동시에 "충분하네?" 하고 둘 다 예약해서
     * 가용 재고보다 많이 묶일 수 있다. 조건을 WHERE에 넣어 한 문장으로 처리하면 DB가 한 줄씩 차례로
     * 처리하므로 안전하다. (요구사항 N-03)
     *
     * @return 1이면 예약 성공, 0이면 재고 부족(또는 해당 재고 없음)
     */
    public int reserve(String plantCode, String locCode, String itemCode, String lotNo, int qty) {
        String sql = """
                UPDATE dbo.STOCK
                   SET reserved_qty = reserved_qty + :qty, updated_at = SYSUTCDATETIME()
                 WHERE plant_code = :plant AND loc_code = :loc AND item_code = :item AND lot_no = :lot
                   AND qty - reserved_qty >= :qty
                """;
        return jdbc.update(sql, keyParams(plantCode, locCode, itemCode, lotNo).addValue("qty", qty));
    }

    /** 예약 해제 (로봇 실패·작업 취소 때). 실제 수량은 그대로, 묶어둔 것만 푼다 */
    public int releaseReservation(String plantCode, String locCode, String itemCode, String lotNo, int qty) {
        String sql = """
                UPDATE dbo.STOCK
                   SET reserved_qty = reserved_qty - :qty, updated_at = SYSUTCDATETIME()
                 WHERE plant_code = :plant AND loc_code = :loc AND item_code = :item AND lot_no = :lot
                   AND reserved_qty >= :qty
                """;
        return jdbc.update(sql, keyParams(plantCode, locCode, itemCode, lotNo).addValue("qty", qty));
    }

    /** 예약분 확정 차감 (로봇 완료 때). 실제 수량과 예약 수량을 함께 줄인다 */
    public int consumeReserved(String plantCode, String locCode, String itemCode, String lotNo, int qty) {
        String sql = """
                UPDATE dbo.STOCK
                   SET qty = qty - :qty, reserved_qty = reserved_qty - :qty, updated_at = SYSUTCDATETIME()
                 WHERE plant_code = :plant AND loc_code = :loc AND item_code = :item AND lot_no = :lot
                   AND reserved_qty >= :qty
                """;
        return jdbc.update(sql, keyParams(plantCode, locCode, itemCode, lotNo).addValue("qty", qty));
    }

    private MapSqlParameterSource keyParams(String plantCode, String locCode, String itemCode, String lotNo) {
        return new MapSqlParameterSource()
                .addValue("plant", plantCode).addValue("loc", locCode)
                .addValue("item", itemCode).addValue("lot", lotNo);
    }

    /**
     * 재고 증가. 같은 (법인·로케이션·품목·로트) 줄이 있으면 수량을 더하고, 없으면 새 줄을 만든다.
     *
     * MERGE = "있으면 UPDATE, 없으면 INSERT"를 한 문장으로 처리하는 SQL Server 문법.
     * WITH (HOLDLOCK): 두 요청이 동시에 같은 새 로트를 입고할 때, 둘 다 "없네?" 하고 INSERT해서
     * 중복 오류가 나는 것을 막는다. 먼저 온 요청이 끝날 때까지 다음 요청이 기다린다. (요구사항 N-03)
     */
    public void increase(String plantCode, String locCode, String itemCode, String lotNo, int qty) {
        String sql = """
                MERGE dbo.STOCK WITH (HOLDLOCK) AS t
                USING (SELECT :plant AS plant_code, :loc AS loc_code,
                              :item AS item_code, :lot AS lot_no, :qty AS qty) AS s
                   ON t.plant_code = s.plant_code AND t.loc_code = s.loc_code
                  AND t.item_code = s.item_code AND t.lot_no = s.lot_no
                WHEN MATCHED THEN
                    UPDATE SET t.qty = t.qty + s.qty, t.updated_at = SYSUTCDATETIME()
                WHEN NOT MATCHED THEN
                    INSERT (plant_code, loc_code, item_code, lot_no, qty)
                    VALUES (s.plant_code, s.loc_code, s.item_code, s.lot_no, s.qty);
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("plant", plantCode).addValue("loc", locCode)
                .addValue("item", itemCode).addValue("lot", lotNo).addValue("qty", qty);
        jdbc.update(sql, params);
    }
}
