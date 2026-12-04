package com.jiwon.wms.common;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * DB 시간 컬럼(DATETIME2)을 Java의 Instant(UTC 시각)로 바꾸는 도구.
 *
 * 왜 필요한가: DB에는 UTC로 저장하지만(요구사항 N-07), rs.getTimestamp()로 읽으면
 * Java가 "내 PC 시간대(한국)"의 시각으로 착각해서 9시간이 어긋난다.
 * 그래서 시간대 정보 없이 날짜·시각 그대로 읽은 뒤, "이건 UTC다"라고 명시해서 바꾼다.
 */
public final class TimeUtil {

    private TimeUtil() {
    }

    public static Instant utc(ResultSet rs, String column) throws SQLException {
        LocalDateTime value = rs.getObject(column, LocalDateTime.class);
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
