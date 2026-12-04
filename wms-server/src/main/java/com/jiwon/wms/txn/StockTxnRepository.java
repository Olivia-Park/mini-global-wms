package com.jiwon.wms.txn;

import com.jiwon.wms.common.TimeUtil;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * STOCK_TXN 테이블 접근. 이력은 쌓기만 하고 수정·삭제하지 않는다.
 */
@Repository
public class StockTxnRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public StockTxnRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 이력 한 줄 기록 후, 새로 만들어진 txn_id를 돌려준다.
     * OUTPUT INSERTED.txn_id: SQL Server에서 방금 INSERT한 줄의 값(자동 번호)을 바로 돌려받는 문법.
     */
    public long insert(String plantCode, String txnType, String itemCode, String lotNo, int qty,
                       String fromLoc, String toLoc, String orderNo, String createdBy) {
        String sql = """
                INSERT INTO dbo.STOCK_TXN
                       (plant_code, txn_type, item_code, lot_no, qty, from_loc, to_loc, order_no, created_by)
                OUTPUT INSERTED.txn_id
                VALUES (:plant, :type, :item, :lot, :qty, :fromLoc, :toLoc, :orderNo, :createdBy)
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("plant", plantCode).addValue("type", txnType)
                .addValue("item", itemCode).addValue("lot", lotNo).addValue("qty", qty)
                .addValue("fromLoc", fromLoc).addValue("toLoc", toLoc)
                .addValue("orderNo", orderNo).addValue("createdBy", createdBy);
        Long id = jdbc.queryForObject(sql, params, Long.class);
        if (id == null) {
            throw new IllegalStateException("이력 번호를 받지 못했습니다");
        }
        return id;
    }

    /** 이력 조회 (A-07). 최신순, 최대 limit건 */
    public List<StockTxn> search(String plantCode, String itemCode, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT TOP (:limit)
                       t.txn_id, t.plant_code, t.txn_type, t.item_code, i.item_name, t.lot_no, t.qty,
                       t.from_loc, t.to_loc, t.order_no, t.created_by, t.created_at
                  FROM dbo.STOCK_TXN AS t
                  JOIN dbo.ITEM      AS i ON i.item_code = t.item_code
                 WHERE t.plant_code = :plant
                """);
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", limit).addValue("plant", plantCode);
        if (itemCode != null && !itemCode.isBlank()) {
            sql.append(" AND t.item_code = :item");
            params.addValue("item", itemCode);
        }
        sql.append(" ORDER BY t.created_at DESC, t.txn_id DESC");
        return jdbc.query(sql.toString(), params, (rs, rowNum) -> new StockTxn(
                rs.getLong("txn_id"),
                rs.getString("plant_code"),
                rs.getString("txn_type"),
                rs.getString("item_code"),
                rs.getString("item_name"),
                rs.getString("lot_no"),
                rs.getInt("qty"),
                rs.getString("from_loc"),
                rs.getString("to_loc"),
                rs.getString("order_no"),
                rs.getString("created_by"),
                TimeUtil.utc(rs, "created_at")));
    }
}
