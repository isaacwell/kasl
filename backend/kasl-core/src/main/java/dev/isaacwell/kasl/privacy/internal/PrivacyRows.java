package dev.isaacwell.kasl.privacy.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * privacy 영역 저장소의 행 읽기·값 바꾸기 도우미.
 */
final class PrivacyRows {

    private PrivacyRows() {
    }

    /** 비어 있을 수 있는 시각 열. */
    static @Nullable Instant instant(ResultSet result, String column) throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    /** 비어 있을 수 있는 날짜 열. */
    static @Nullable LocalDate date(ResultSet result, String column) throws SQLException {
        return result.getObject(column, LocalDate.class);
    }

    /** 비어 있을 수 있는 id 열. */
    static @Nullable Long id(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    /** 비어 있을 수 있는 시각을 DB 값으로. */
    static @Nullable Timestamp timestamp(@Nullable Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
