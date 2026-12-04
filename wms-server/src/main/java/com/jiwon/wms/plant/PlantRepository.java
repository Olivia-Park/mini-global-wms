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
