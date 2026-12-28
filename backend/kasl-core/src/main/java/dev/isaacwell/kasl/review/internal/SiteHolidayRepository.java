package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.HolidayKind;
import dev.isaacwell.kasl.review.HolidaySource;
import java.sql.Date;
import java.sql.Timestamp;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 근무 시간 외 판정의 휴일 저장소 ({@code kasl.site_holiday}, {@code kasl.site_holiday_check}).
 */
public class SiteHolidayRepository {

    private static final String COLUMNS = "id, holiday_on, kind, source, rule_key, name, created_at, created_by_name";

    private final JdbcClient jdbcClient;

    /**
     * 휴일 한 행.
     *
     * @param id
     *            id
     * @param date
     *            날짜
     * @param kind
     *            종류
     * @param source
     *            넣은 곳
     * @param ruleKey
     *            KASL이 넣은 행의 이름 키. 관리자가 더한 행이면 {@code null}
     * @param name
     *            관리자가 적은 이름. KASL이 넣은 행이면 {@code null}
     * @param createdAt
     *            넣은 시각
     * @param createdByName
     *            더한 관리자의 그때 표시 이름. KASL이 넣은 행이면 {@code null}
     */
    public record Row(long id, LocalDate date, HolidayKind kind, HolidaySource source, @Nullable String ruleKey,
            @Nullable String name, Instant createdAt, @Nullable String createdByName) {
    }

    /**
     * 해마다의 공휴일 확인 기록.
     *
     * @param year
     *            확인한 해
     * @param checkedAt
     *            확인한 시각
     * @param checkedByName
     *            확인한 관리자의 그때 표시 이름
     */
    public record YearCheck(int year, Instant checkedAt, String checkedByName) {
    }

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public SiteHolidayRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 모든 휴일(날짜순). */
    public List<Row> all() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.site_holiday ORDER BY holiday_on")
                .query((result, rowNumber) -> row(result))
                .list();
    }

    /** 그 기간(양 끝 포함)의 휴일(날짜순). */
    public List<Row> between(LocalDate from, LocalDate to) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.site_holiday
                 WHERE holiday_on BETWEEN :from AND :to
                 ORDER BY holiday_on
                """.formatted(COLUMNS))
                .param("from", Date.valueOf(from))
                .param("to", Date.valueOf(to))
                .query((result, rowNumber) -> row(result))
                .list();
    }

    /** 휴일의 날짜들(날짜순). 근무 시간 외 판정이 쓴다. */
    public List<LocalDate> days() {
        return jdbcClient.sql("SELECT holiday_on FROM kasl.site_holiday ORDER BY holiday_on")
                .query((result, rowNumber) -> result.getDate(1)
                        .toLocalDate())
                .list();
    }

    public Optional<Row> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.site_holiday WHERE id = :id")
                .param("id", id)
                .query((result, rowNumber) -> row(result))
                .optional();
    }

    public Optional<Row> findByDate(LocalDate day) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.site_holiday WHERE holiday_on = :day")
                .param("day", Date.valueOf(day))
                .query((result, rowNumber) -> row(result))
                .optional();
    }

    /**
     * 관리자가 더한 휴일을 넣는다.
     *
     * @param createdAt
     *            넣은 시각. 지난 날짜의 휴일은 이 시각이 오늘일 때만 지울 수 있어 앱의 시계로 넣는다
     * @return 넣은 행의 id. 같은 날이 이미 있어 넣지 않았으면 비어 있다
     */
    public Optional<Long> insertByAdmin(LocalDate day, HolidayKind kind, String name, Reviewer creator,
            Instant createdAt) {
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.site_holiday (holiday_on, kind, source, name, created_by_id, created_by_name, created_at)
                        VALUES (:day, :kind, 'ADMIN', :name, :creatorId, :creatorName, :createdAt)
                        ON CONFLICT (holiday_on) DO NOTHING
                        RETURNING id
                        """)
                .param("day", Date.valueOf(day))
                .param("kind", kind.name())
                .param("name", name)
                .param("creatorId", creator.id())
                .param("creatorName", creator.name())
                .param("createdAt", Timestamp.from(createdAt))
                .query(Long.class)
                .optional();
    }

    /**
     * KASL이 규칙으로 계산한 공휴일을 넣는다.
     *
     * @return 넣은 행의 id. 같은 날이 이미 있어(관리자가 더한 날 포함) 넣지 않았으면 비어 있다
     */
    public Optional<Long> insertByKasl(LocalDate day, HolidayKind kind, String ruleKey) {
        return jdbcClient.sql("""
                INSERT INTO kasl.site_holiday (holiday_on, kind, source, rule_key)
                VALUES (:day, :kind, 'KASL', :ruleKey)
                ON CONFLICT (holiday_on) DO NOTHING
                RETURNING id
                """)
                .param("day", Date.valueOf(day))
                .param("kind", kind.name())
                .param("ruleKey", ruleKey)
                .query(Long.class)
                .optional();
    }

    /** KASL이 넣은 행의 종류와 이름 키를 고친다. */
    public void updateKasl(long id, HolidayKind kind, String ruleKey) {
        jdbcClient.sql(
                "UPDATE kasl.site_holiday SET kind = :kind, rule_key = :ruleKey WHERE id = :id AND source = 'KASL'")
                .param("kind", kind.name())
                .param("ruleKey", ruleKey)
                .param("id", id)
                .update();
    }

    public boolean delete(long id) {
        return jdbcClient.sql("DELETE FROM kasl.site_holiday WHERE id = :id")
                .param("id", id)
                .update() > 0;
    }

    /** 그 해의 공휴일 확인 기록. */
    public Optional<YearCheck> findCheck(int year) {
        return jdbcClient.sql("""
                SELECT holiday_year, checked_at, checked_by_name FROM kasl.site_holiday_check
                WHERE holiday_year = :year
                """)
                .param("year", year)
                .query((result, rowNumber) -> new YearCheck(result.getInt("holiday_year"), result.getTimestamp(
                        "checked_at")
                        .toInstant(), result.getString("checked_by_name")))
                .optional();
    }

    /**
     * 그 해의 공휴일을 확인했다고 적는다.
     *
     * @return 새로 적었는지. 이미 확인한 해면 {@code false}
     */
    public boolean insertCheck(int year, Reviewer checker) {
        return jdbcClient.sql("""
                INSERT INTO kasl.site_holiday_check (holiday_year, checked_by_id, checked_by_name)
                VALUES (:year, :checkerId, :checkerName)
                ON CONFLICT (holiday_year) DO NOTHING
                """)
                .param("year", year)
                .param("checkerId", checker.id())
                .param("checkerName", checker.name())
                .update() > 0;
    }

    private static Row row(ResultSet result) throws SQLException {
        return new Row(result.getLong("id"), result.getDate("holiday_on")
                .toLocalDate(), HolidayKind.valueOf(result.getString("kind")),
                HolidaySource.valueOf(result.getString(
                        "source")),
                result.getString("rule_key"), result.getString("name"), result.getTimestamp(
                        "created_at")
                        .toInstant(),
                result.getString("created_by_name"));
    }
}
