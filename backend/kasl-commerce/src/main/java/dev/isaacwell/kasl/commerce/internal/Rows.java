package dev.isaacwell.kasl.commerce.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * DB의 값과 Java 값의 변환.
 */
public final class Rows {

    private Rows() {
    }

    /** 첫 열이 번호인 행. */
    public static Long id(ResultSet result, int rowNumber) throws SQLException {
        return result.getLong(1);
    }

    /** NULL일 수 없는 시각. */
    public static Instant instant(ResultSet result, String column) throws SQLException {
        return result.getTimestamp(column)
                .toInstant();
    }

    /** NULL일 수 있는 시각. */
    public static @Nullable Instant optionalInstant(ResultSet result, String column) throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    /** NULL일 수 있는 날짜. */
    public static @Nullable LocalDate optionalDate(ResultSet result, String column) throws SQLException {
        return result.getObject(column, LocalDate.class);
    }

    /** NULL일 수 있는 정수. */
    public static @Nullable Long optionalLong(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    /** NULL일 수 있는 정수. */
    public static @Nullable Integer optionalInt(ResultSet result, String column) throws SQLException {
        int value = result.getInt(column);
        return result.wasNull() ? null : value;
    }

    /** NULL일 수 있는 enum. */
    public static <E extends Enum<E>> @Nullable E optionalEnum(ResultSet result, String column, Class<E> type)
            throws SQLException {
        String value = result.getString(column);
        return value == null ? null : Enum.valueOf(type, value);
    }

    /** DB에 저장하는 시각. */
    public static @Nullable Timestamp timestamp(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
