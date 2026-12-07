package com.jiwon.wms.master;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * 기준정보(법인·품목·로케이션) 조회 모음.
 * 존재 여부 확인(검증용)과, 관리자 화면의 선택 목록용 조회가 있다.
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

    /** 품목 전체 (관리자 화면의 입고 품목 선택 목록) */
    public List<Item> findItems() {
        return jdbc.query("SELECT item_code, item_name, unit FROM dbo.ITEM ORDER BY item_code",
                (rs, rowNum) -> new Item(rs.getString("item_code"), rs.getString("item_name"), rs.getString("unit")));
    }

    /** 한 법인의 사용 중인 로케이션 (관리자 화면의 로케이션 선택 목록) */
    public List<Location> findActiveLocations(String plantCode) {
        return jdbc.query("""
                        SELECT loc_code, loc_type, zone
                          FROM dbo.LOCATION
                         WHERE plant_code = ? AND active = 1
                         ORDER BY loc_type DESC, loc_code
                        """,
                (rs, rowNum) -> new Location(rs.getString("loc_code"), rs.getString("loc_type"), rs.getString("zone")),
                plantCode);
    }

    public record Item(String itemCode, String itemName, String unit) {
    }

    public record Location(String locCode, String locType, String zone) {
    }
}
