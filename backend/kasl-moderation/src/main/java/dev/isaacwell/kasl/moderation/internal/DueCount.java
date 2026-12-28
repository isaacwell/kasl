package dev.isaacwell.kasl.moderation.internal;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import dev.isaacwell.kasl.i18n.KstTime;
import org.jspecify.annotations.Nullable;

/**
 * 기한이 있는 할 일의 수와 가장 이른 기한. 점검 알림에 기한을 실어야 대시보드의 "기한 임박"에 세어지고 기한이 가까운 순서로 놓인다.
 *
 * @param count
 *            할 일의 수
 * @param earliest
 *            가장 이른 기한(한국 시간). 할 일이 없으면 {@code null}
 */
public record DueCount(int count, @Nullable LocalDate earliest) {

    /** 하나를 더한다. */
    DueCount plus(LocalDate due) {
        return new DueCount(count + 1, earliest == null || due.isBefore(earliest) ? due : earliest);
    }

    /** {@code SELECT count(*), min(날짜)}의 한 줄. */
    static DueCount ofDate(ResultSet result, int rowNumber) throws SQLException {
        Date earliest = result.getDate(2);
        return new DueCount(result.getInt(1), earliest == null ? null : earliest.toLocalDate());
    }

    /** {@code SELECT count(*), min(시각)}의 한 줄. 시각은 한국 날짜로 바꾼다. */
    static DueCount ofInstant(ResultSet result, int rowNumber) throws SQLException {
        Timestamp earliest = result.getTimestamp(2);
        return new DueCount(result.getInt(1), earliest == null ? null : KstTime.toDate(earliest.toInstant()));
    }
}
