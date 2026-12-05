package com.jiwon.wms.plant;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * PLANT 테이블 접근. SQL을 직접 써서 어떤 쿼리가 DB로 가는지 그대로 보이게 한다.
 */
@Repository
public class PlantRepository {

    private final JdbcTemplate jdbc;

    public PlantRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 법인의 시간대 (예: Asia/Seoul). 작업번호의 날짜를 현지 날짜로 붙일 때 쓴다 */
    public String findTimeZone(String plantCode) {
        return jdbc.queryForObject(
                "SELECT time_zone FROM dbo.PLANT WHERE plant_code = ?", String.class, plantCode);
    }

    public List<Plant> findAll() {
        String sql = """
                SELECT plant_code, plant_name, time_zone
                  FROM dbo.PLANT
                 ORDER BY plant_code
                """;
        return jdbc.query(sql, (rs, rowNum) -> new Plant(
                rs.getString("plant_code"),
                rs.getString("plant_name"),
                rs.getString("time_zone")));
    }
}
