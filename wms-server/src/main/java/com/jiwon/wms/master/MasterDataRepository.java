package com.jiwon.wms.master;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * 기준정보(법인·품목·로케이션)가 실제로 있는지 확인하는 조회 모음.
 */
@Repository
public class MasterDataRepository {

    private final JdbcTemplate jdbc;

    public MasterDataRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean plantExists(String plantCode) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM dbo.PLANT WHERE plant_code = ?", Integer.class, plantCode);
        return count != null && count > 0;
    }

    public boolean itemExists(String itemCode) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM dbo.ITEM WHERE item_code = ?", Integer.class, itemCode);
        return count != null && count > 0;
    }

    /** 사용 중인 로케이션이면 종류(RACK/LINE/DOCK)를, 없거나 사용 중지면 빈 값을 돌려준다 */
    public Optional<String> findActiveLocationType(String plantCode, String locCode) {
        return jdbc.query("""
                        SELECT loc_type
                          FROM dbo.LOCATION
                         WHERE plant_code = ? AND loc_code = ? AND active = 1
                        """,
                (rs, rowNum) -> rs.getString("loc_type"), plantCode, locCode)
                .stream().findFirst();
    }
}
