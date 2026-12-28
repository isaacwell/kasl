package dev.isaacwell.kasl.exposure.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.exposure.ExposureFinding;
import dev.isaacwell.kasl.exposure.ExposureGrade;
import dev.isaacwell.kasl.exposure.ExposureSource.TargetState;
import dev.isaacwell.kasl.exposure.ExposureKind;
import dev.isaacwell.kasl.publishing.ContentType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 노출 점검의 표({@code kasl.exposure_*})와, 점검할 콘텐츠 종류의 표를 읽는 SQL. 콘텐츠 종류의 표·열 이름은 {@link ContentType}이 등록할 때 형식을 검사한 값이라
 * SQL에 그대로 잇는다.
 */
public class ExposureRepository {

    private static final String FINDING_COLUMNS = """
            f.id, f.target_type, f.target_id, f.label, f.top_grade, f.listed, f.content_hash, f.status, f.origin,
            f.first_found_at, f.checked_at, f.handled_by_name, f.handled_at, f.note, f.version, f.hidden_state,
            f.author_edited_at, f.recheck::text AS recheck""";

    private static final String BY_STATUS = """
            CASE f.status WHEN 'OPEN' THEN 0 WHEN 'AUTHOR_EDITED' THEN 0 ELSE 1 END, f.top_grade, f.id DESC""";

    private static final String BY_DEADLINE = "f.handled_at, f.id";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public ExposureRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 목록의 행 하나. */
    public record Row(long id, String targetType, long targetId, @Nullable String label, ExposureGrade topGrade,
            boolean listed, String contentHash, String status, String origin, Instant firstFoundAt, Instant checkedAt,
            @Nullable String handledByName, @Nullable Instant handledAt, @Nullable String note, long version,
            @Nullable String hiddenState, @Nullable Instant authorEditedAt, @Nullable List<ExposureFinding> recheck) {
    }

    /**
     * 숨긴 행을 처음 숨긴 때({@code handled_at})로 거르는 조건. 작성자가 고친 행도 숨겨져 있으므로 든다.
     *
     * @param after
     *            처음 숨긴 때가 이 시각보다 뒤
     * @param until
     *            처음 숨긴 때가 이 시각과 같거나 앞
     * @param trashable
     *            휴지통이 있는 콘텐츠 종류. 휴지통에 있는 대상은 뺀다(이미 삭제를 골랐다)
     */
    public record HiddenSince(Instant after, Instant until, List<ContentType<?>> trashable) {

        /** 목록을 바뀌지 않게 복사한다. */
        public HiddenSince {
            trashable = List.copyOf(trashable);
        }
    }

    /** 허용 값 하나. {@code display}는 가린 형태다(원문은 두지 않는다). */
    public record AllowedRow(long id, String display, String description, Instant createdAt) {
    }

    /** 점검할 콘텐츠 글 하나. */
    public record ContentRow(long id, String title, Map<String, String> html) {
    }

    /** 점검 커서. */
    public record Cursor(long lastId, int rulesVersion, Instant passStartedAt, @Nullable Instant lastPassFinishedAt) {
    }

    // ---- 행 ----

    public Optional<Row> find(long id) {
        return jdbcClient.sql("SELECT " + FINDING_COLUMNS + " FROM kasl.exposure_finding f WHERE f.id = :id")
                .param("id", id)
                .query(ExposureRepository::mapRow)
                .optional();
    }

    public Optional<Row> findByTarget(String type, long targetId) {
        return jdbcClient
                .sql("SELECT " + FINDING_COLUMNS
                        + " FROM kasl.exposure_finding f WHERE f.target_type = :type AND f.target_id = :id")
                .param("type", type)
                .param("id", targetId)
                .query(ExposureRepository::mapRow)
                .optional();
    }

    /**
     * 새 행(처리 전)을 넣는다. 같은 대상의 행이 이미 있으면(밤마다의 점검과 저장 확인이 동시에 넣었을 때) 넣지 않고 빈 값이다.
     */
    public Optional<Long> insert(String type, long targetId, @Nullable String label, List<ExposureFinding> findings,
            String hash, String origin, Instant now) {
        Optional<Long> inserted = jdbcClient.sql("""
                INSERT INTO kasl.exposure_finding (target_type, target_id, label, top_grade, listed, content_hash,
                                                   status, origin, first_found_at, checked_at)
                VALUES (:type, :targetId, :label, :grade, :listed, :hash, 'OPEN', :origin, :now, :now)
                ON CONFLICT (target_type, target_id) DO NOTHING
                RETURNING id
                """)
                .param("type", type)
                .param("targetId", targetId)
                .param("label", label)
                .param("grade", topGrade(findings).name())
                .param("listed", listed(findings))
                .param("hash", hash)
                .param("origin", origin)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional();
        inserted.ifPresent(id -> insertItems(id, findings));
        return inserted;
    }

    /** 다시 올릴 때 처리 기록을 비운다(이유는 감사 로그에 남는다). */
    private static final String REOPEN = """
            , status = 'OPEN', handled_by = NULL, handled_by_name = NULL, handled_at = NULL, note = NULL, \
            hidden_state = NULL, author_edited_at = NULL, recheck = NULL, overdue_recorded_at = NULL""";

    /**
     * 찾은 것을 새로 적는다. {@code reopen}이면 처리 상태를 비우고 처리 전으로 돌린다(문제없음으로 둔 글의 내용이 바뀌었거나 가린 글이 다시 공개됐을 때).
     */
    public void refresh(long id, @Nullable String label, List<ExposureFinding> findings, String hash, String origin,
            boolean reopen, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.exposure_finding
                   SET label = :label, top_grade = :grade, listed = :listed, content_hash = :hash, origin = :origin,
                       checked_at = :now, version = version + 1%s
                 WHERE id = :id
                """.formatted(reopen ? REOPEN : ""))
                .param("label", label)
                .param("grade", topGrade(findings).name())
                .param("listed", listed(findings))
                .param("hash", hash)
                .param("origin", origin)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
        jdbcClient.sql("DELETE FROM kasl.exposure_finding_item WHERE finding_id = :id")
                .param("id", id)
                .update();
        insertItems(id, findings);
    }

    /** 다시 봤지만 그대로인 행의 검사 시각만 고친다. */
    public void touch(long id, Instant now) {
        jdbcClient.sql("UPDATE kasl.exposure_finding SET checked_at = :now WHERE id = :id")
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    public int deleteByTarget(String type, long targetId) {
        return jdbcClient.sql("DELETE FROM kasl.exposure_finding WHERE target_type = :type AND target_id = :id")
                .param("type", type)
                .param("id", targetId)
                .update();
    }

    /**
     * 처리 상태를 바꾼다. {@code hiddenState}는 가리기 전 대상의 상태다(가릴 때만). 기한을 넘긴 기록은 비운다(다시 숨기면 처리 기한을 새로 센다). 버전이 다르면 0.
     */
    public int handle(long id, long version, String status, @Nullable Long by, @Nullable String byName,
            @Nullable String note, @Nullable String hiddenState, @Nullable Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.exposure_finding
                   SET status = :status, handled_by = :by, handled_by_name = :byName, handled_at = :now, note = :note,
                       hidden_state = :hiddenState, author_edited_at = NULL, recheck = NULL, overdue_recorded_at = NULL,
                       version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("status", status)
                .param("hiddenState", hiddenState)
                .param("by", by)
                .param("byName", byName)
                .param("now", now == null ? null : Timestamp.from(now))
                .param("note", note)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 작성자가 가린 글을 고쳤다고 적는다: 상태를 {@code AUTHOR_EDITED}로, 다시 검사한 결과를 {@code recheck}에 둔다. 가릴 때 찾은
     * 것({@code exposure_finding_item})과 가린 사람·때는 그대로 둔다. 가린 행({@code HIDDEN}, {@code AUTHOR_EDITED})이 아니면 바꾸지 않는다.
     *
     * @param hiddenState
     *            가리기 전 대상의 상태를 바꿀 값. {@code keepState}면 쓰지 않는다
     * @return 바꿨으면 참
     */
    public boolean markAuthorEdited(long id, List<ExposureFinding> recheck, boolean keepState,
            @Nullable String hiddenState, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.exposure_finding
                   SET status = 'AUTHOR_EDITED', author_edited_at = :now, recheck = CAST(:recheck AS jsonb),
                       hidden_state = CASE WHEN :keep THEN hidden_state ELSE :hiddenState END, version = version + 1
                 WHERE id = :id AND status IN ('HIDDEN', 'AUTHOR_EDITED')
                """)
                .param("now", Timestamp.from(now))
                .param("recheck", Json.write(summary(recheck)))
                .param("keep", keepState)
                .param("hiddenState", hiddenState, Types.VARCHAR)
                .param("id", id)
                .update() > 0;
    }

    /**
     * 작성자가 고친 행을 가린 채로 되돌린다. 처음 숨긴 사람·때와 기한을 넘긴 기록은 그대로 둔다(처리 기한이 늘지 않는다). 버전이 다르거나 작성자가 고친 행이 아니면 0.
     */
    public int keepHidden(long id, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.exposure_finding
                   SET status = 'HIDDEN', author_edited_at = NULL, recheck = NULL, version = version + 1
                 WHERE id = :id AND version = :version AND status = 'AUTHOR_EDITED'
                """)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 조건에 맞는 숨긴 행의 수(휴지통에 있는 대상은 뺀다). */
    public int countHidden(HiddenSince since) {
        SqlFragment condition = hiddenSinceCondition(since.trashable());
        return jdbcClient.sql("SELECT count(*) FROM kasl.exposure_finding f WHERE %s".formatted(condition.sql()))
                .params(sinceParams(since))
                .query(Integer.class)
                .single();
    }

    /** 처리 기한을 넘겼다고 아직 적지 않은 숨긴 행을 행 번호 순서로 {@code limit}개까지 읽는다(휴지통에 있는 대상은 뺀다). */
    public List<Row> overdueUnrecorded(HiddenSince since, long afterId, int limit) {
        SqlFragment condition = hiddenSinceCondition(since.trashable());
        return jdbcClient.sql("""
                SELECT %s FROM kasl.exposure_finding f
                 WHERE %s AND f.overdue_recorded_at IS NULL AND f.id > :afterId
                 ORDER BY f.id
                 LIMIT :limit
                """.formatted(FINDING_COLUMNS, condition.sql()))
                .params(sinceParams(since))
                .param("afterId", afterId)
                .param("limit", limit)
                .query(ExposureRepository::mapRow)
                .list();
    }

    /**
     * 처리 기한을 넘겼다고 적는다. 이미 적었거나 그 사이 숨긴 행이 아니게 됐거나 다시 숨겨 기한이 새로 시작됐으면 바꾸지 않는다. 관리자가 보던 화면이 충돌하지 않게 버전은 올리지 않는다.
     *
     * @return 이번에 적었으면 참
     */
    public boolean markOverdue(long id, Instant hiddenUntil, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.exposure_finding
                   SET overdue_recorded_at = :now
                 WHERE id = :id AND status IN ('HIDDEN', 'AUTHOR_EDITED') AND overdue_recorded_at IS NULL
                   AND handled_at <= :until
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("until", Timestamp.from(hiddenUntil))
                .update() > 0;
    }

    /**
     * 휴지통에 있는 대상의 id. 그 종류에 휴지통이 없으면 빈 값.
     *
     * @param ids
     *            볼 대상의 id
     */
    public Set<Long> trashedIds(ContentType<?> type, List<Long> ids) {
        if (!type.trashable() || ids.isEmpty()) {
            return Set.of();
        }
        SqlFragment table = SqlFragment.identifier(type.table());
        return new HashSet<>(jdbcClient
                .sql("SELECT id FROM %s WHERE id IN (:ids) AND deleted_at IS NOT NULL".formatted(table.sql()))
                .param("ids", ids)
                .query(Long.class)
                .list());
    }

    /** 숨겨져 있고(작성자가 고친 것도) 휴지통에 없는 행. */
    private static SqlFragment hiddenNotTrashed(List<ContentType<?>> trashable) {
        List<SqlFragment> conditions = new ArrayList<>(List.of(SqlFragment.of(
                "f.status IN ('HIDDEN', 'AUTHOR_EDITED')")));
        for (int index = 0; index < trashable.size(); index++) {
            conditions.add(SqlFragment.format("""
                    NOT (f.target_type = %s AND EXISTS (SELECT 1 FROM %s t WHERE t.id = f.target_id \
                    AND t.deleted_at IS NOT NULL))""", SqlFragment.parameter("trashType" + index),
                    SqlFragment.identifier(trashable.get(index)
                            .table())));
        }
        return SqlFragment.join(" AND ", conditions);
    }

    /** 처음 숨긴 때가 범위 안인 숨긴 행(매개변수 {@code :hiddenAfter}, {@code :hiddenUntil}). */
    private static SqlFragment hiddenSinceCondition(List<ContentType<?>> trashable) {
        return SqlFragment.format("%s AND f.handled_at > :hiddenAfter AND f.handled_at <= :hiddenUntil",
                hiddenNotTrashed(trashable));
    }

    private static Map<String, Object> sinceParams(HiddenSince since) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("hiddenAfter", Timestamp.from(since.after()));
        params.put("hiddenUntil", Timestamp.from(since.until()));
        for (int index = 0; index < since.trashable()
                .size(); index++) {
            params.put("trashType" + index, since.trashable()
                    .get(index)
                    .type());
        }
        return params;
    }

    /** 작성자가 고쳐 다시 확인을 기다리는 행의 수. */
    public int countAuthorEdited() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.exposure_finding WHERE status = 'AUTHOR_EDITED'")
                .query(Integer.class)
                .single();
    }

    private static List<Map<String, Object>> summary(List<ExposureFinding> findings) {
        List<Map<String, Object>> summary = new ArrayList<>();
        for (ExposureFinding finding : findings) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("field", finding.field());
            item.put("kind", finding.kind()
                    .name());
            item.put("grade", finding.grade()
                    .name());
            item.put("count", finding.count());
            item.put("list", finding.list());
            summary.add(item);
        }
        return summary;
    }

    private static @Nullable List<ExposureFinding> parseRecheck(@Nullable String json) {
        if (json == null) {
            return null;
        }
        List<ExposureFinding> findings = new ArrayList<>();
        if (Json.read(json) instanceof List<?> items) {
            for (Object item : items) {
                if (item instanceof Map<?, ?> map && map.get("field") instanceof String field
                        && map.get("kind") instanceof String kind && map.get("grade") instanceof String grade
                        && map.get("count") instanceof Number count) {
                    findings.add(new ExposureFinding(field, ExposureKind.valueOf(kind), ExposureGrade.valueOf(grade),
                            count.intValue(), Boolean.TRUE.equals(map.get("list"))));
                }
            }
        }
        return List.copyOf(findings);
    }

    /** 이번 점검 회차에서 보지 못한 행(지워졌거나 공개에서 내려간 글). 가린 행과 작성자가 고친 가린 행은 남긴다. */
    public int deleteUnseen(String type, Instant before) {
        return jdbcClient.sql("""
                DELETE FROM kasl.exposure_finding
                 WHERE target_type = :type AND status NOT IN ('HIDDEN', 'AUTHOR_EDITED') AND checked_at < :before
                """)
                .param("type", type)
                .param("before", Timestamp.from(before))
                .update();
    }

    /** 그 종류의 가린 행(가림, 작성자가 고친 가림)을 행 번호 순서로 {@code limit}개까지 읽는다. */
    public List<Row> hiddenRows(String type, long afterId, int limit) {
        return jdbcClient.sql("SELECT " + FINDING_COLUMNS + """
                 FROM kasl.exposure_finding f
                 WHERE f.target_type = :type AND f.status IN ('HIDDEN', 'AUTHOR_EDITED') AND f.id > :after
                 ORDER BY f.id
                 LIMIT :limit
                """)
                .param("type", type)
                .param("after", afterId)
                .param("limit", limit)
                .query(ExposureRepository::mapRow)
                .list();
    }

    /** 가린 행을 지운다. 그 사이 가린 행이 아니게 됐으면 지우지 않는다. */
    public int deleteHidden(long id) {
        return jdbcClient
                .sql("DELETE FROM kasl.exposure_finding WHERE id = :id AND status IN ('HIDDEN', 'AUTHOR_EDITED')")
                .param("id", id)
                .update();
    }

    /** 관리자가 지우는 글의 가린 행을 지운다. 버전이 다르거나 가린 행이 아니면 0. */
    public int deleteHidden(long id, long version) {
        return jdbcClient.sql("""
                DELETE FROM kasl.exposure_finding
                 WHERE id = :id AND version = :version AND status IN ('HIDDEN', 'AUTHOR_EDITED')
                """)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 가린 행을 처리 전으로 돌리고 처리 기록을 비운다(대상이 다른 경로로 다시 보일 때). 본 시각을 지금으로 두므로, 공개되지 않은 상태면 다음 점검 회차가 끝날 때 지워진다. 그 사이 가린 행이 아니게
     * 됐으면 바꾸지 않는다.
     */
    public int reopenHidden(long id, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.exposure_finding
                   SET checked_at = :now, version = version + 1%s
                 WHERE id = :id AND status IN ('HIDDEN', 'AUTHOR_EDITED')
                """.formatted(REOPEN))
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 처리하지 않은 "확실" 행의 수. */
    public int countOpenCertain() {
        return jdbcClient
                .sql("SELECT count(*) FROM kasl.exposure_finding WHERE status = 'OPEN' AND top_grade = 'CERTAIN'")
                .query(Integer.class)
                .single();
    }

    /**
     * 필터에 맞는 행의 수.
     *
     * @param hiddenSince
     *            주면 처음 숨긴 때가 범위 안인 숨긴 행만
     */
    public long count(@Nullable String status, @Nullable String grade, @Nullable String kind,
            @Nullable HiddenSince hiddenSince) {
        SqlFragment filters = filters(status, grade, kind, hiddenSince);
        return jdbcClient
                .sql("SELECT count(*) FROM kasl.exposure_finding f WHERE %s".formatted(filters.sql()))
                .params(hiddenSince == null ? Map.of() : sinceParams(hiddenSince))
                .param("status", status)
                .param("grade", grade)
                .param("kind", kind)
                .query(Long.class)
                .single();
    }

    /** 필터에 맞는 행(처리 전이 먼저, 확실이 먼저, 최근 것이 먼저). 숨긴 때로 거르면 먼저 숨긴 것(기한이 이른 것)이 먼저다. */
    public List<Row> list(@Nullable String status, @Nullable String grade, @Nullable String kind,
            @Nullable HiddenSince hiddenSince, PageRequestParams page) {
        SqlFragment filters = filters(status, grade, kind, hiddenSince);
        return jdbcClient
                .sql("""
                        SELECT %s FROM kasl.exposure_finding f
                         WHERE %s
                         ORDER BY %s
                         LIMIT :limit OFFSET :offset
                        """.formatted(FINDING_COLUMNS, filters.sql(), hiddenSince == null ? BY_STATUS : BY_DEADLINE))
                .params(hiddenSince == null ? Map.of() : sinceParams(hiddenSince))
                .param("status", status)
                .param("grade", grade)
                .param("kind", kind)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(ExposureRepository::mapRow)
                .list();
    }

    /** 행들의 종류별 요약. */
    public Map<Long, List<ExposureFinding>> items(List<Long> ids) {
        Map<Long, List<ExposureFinding>> items = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return items;
        }
        List<Map.Entry<Long, ExposureFinding>> rows = jdbcClient.sql("""
                SELECT finding_id, field, kind, grade, item_count, listed FROM kasl.exposure_finding_item
                 WHERE finding_id IN (:ids)
                 ORDER BY finding_id, field, kind, grade
                """)
                .param("ids", ids)
                .query((result, rowNumber) -> Map.entry(result.getLong(1), new ExposureFinding(
                        String.valueOf(result.getString(2)), ExposureKind.valueOf(result.getString(3)),
                        ExposureGrade.valueOf(result.getString(4)), result.getInt(5), result.getBoolean(6))))
                .list();
        for (Map.Entry<Long, ExposureFinding> row : rows) {
            items.computeIfAbsent(row.getKey(), key -> new ArrayList<>())
                    .add(row.getValue());
        }
        return items;
    }

    private static SqlFragment filters(@Nullable String status, @Nullable String grade, @Nullable String kind,
            @Nullable HiddenSince hiddenSince) {
        List<SqlFragment> conditions = new ArrayList<>(List.of(SqlFragment.of("TRUE")));
        if (hiddenSince != null) {
            conditions.add(hiddenSinceCondition(hiddenSince.trashable()));
        }
        if (status != null) {
            conditions.add(SqlFragment.of("f.status = :status"));
        }
        if (grade != null) {
            conditions.add(SqlFragment.of("f.top_grade = :grade"));
        }
        if (kind != null) {
            conditions.add(SqlFragment.of(
                    "EXISTS (SELECT 1 FROM kasl.exposure_finding_item i WHERE i.finding_id = f.id AND i.kind = :kind)"));
        }
        return SqlFragment.join(" AND ", conditions);
    }

    private void insertItems(long id, List<ExposureFinding> findings) {
        for (ExposureFinding finding : findings) {
            jdbcClient.sql("""
                    INSERT INTO kasl.exposure_finding_item (finding_id, field, kind, grade, item_count, listed)
                    VALUES (:id, :field, :kind, :grade, :count, :listed)
                    ON CONFLICT (finding_id, field, kind, grade)
                    DO UPDATE SET item_count = kasl.exposure_finding_item.item_count + EXCLUDED.item_count
                    """)
                    .param("id", id)
                    .param("field", finding.field())
                    .param("kind", finding.kind()
                            .name())
                    .param("grade", finding.grade()
                            .name())
                    .param("count", finding.count())
                    .param("listed", finding.list())
                    .update();
        }
    }

    private static ExposureGrade topGrade(List<ExposureFinding> findings) {
        for (ExposureFinding finding : findings) {
            if (finding.grade() == ExposureGrade.CERTAIN) {
                return ExposureGrade.CERTAIN;
            }
        }
        return ExposureGrade.SUSPECT;
    }

    private static boolean listed(List<ExposureFinding> findings) {
        for (ExposureFinding finding : findings) {
            if (finding.list()) {
                return true;
            }
        }
        return false;
    }

    private static Row mapRow(ResultSet result, int rowNumber) throws SQLException {
        Timestamp handledAt = result.getTimestamp(13);
        Timestamp authorEditedAt = result.getTimestamp(17);
        return new Row(result.getLong(1), String.valueOf(result.getString(2)), result.getLong(3), result.getString(
                4), ExposureGrade.valueOf(result.getString(5)), result.getBoolean(6),
                String.valueOf(result.getString(7)), String.valueOf(result.getString(8)),
                String.valueOf(result.getString(9)), result.getTimestamp(10)
                        .toInstant(),
                result.getTimestamp(11)
                        .toInstant(),
                result.getString(12), handledAt == null ? null : handledAt.toInstant(), result.getString(14),
                result.getLong(15), result.getString(16), authorEditedAt == null ? null : authorEditedAt.toInstant(),
                parseRecheck(result.getString(18)));
    }

    // ---- 허용 값 ----

    /** 허용 값을 잠근 글들. */
    public List<String> allowedSealed() {
        return jdbcClient.sql("SELECT value_sealed FROM kasl.exposure_allow_value")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 허용 값을 더하는 동안 다른 추가를 기다리게 한다: 같은 값이 있는지를 풀어서 비교하므로 UNIQUE가 막아 주지 못한다. */
    public void lockAllowed() {
        jdbcClient.sql("LOCK TABLE kasl.exposure_allow_value IN SHARE ROW EXCLUSIVE MODE")
                .update();
    }

    public List<AllowedRow> allowed() {
        return jdbcClient.sql("SELECT id, display, description, created_at FROM kasl.exposure_allow_value ORDER BY id")
                .query((result, rowNumber) -> new AllowedRow(result.getLong(1), String.valueOf(result.getString(2)),
                        String.valueOf(result.getString(3)), result.getTimestamp(4)
                                .toInstant()))
                .list();
    }

    /** 허용 값을 더한다(잠근 값과 가린 형태). */
    public long addAllowed(String sealed, String display, String description, long by, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.exposure_allow_value (value_sealed, display, description, created_by, created_at)
                VALUES (:sealed, :display, :description, :by, :now)
                RETURNING id
                """)
                .param("sealed", sealed)
                .param("display", display)
                .param("description", description)
                .param("by", by)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    public Optional<AllowedRow> removeAllowed(long id) {
        return jdbcClient.sql(
                "DELETE FROM kasl.exposure_allow_value WHERE id = :id RETURNING id, display, description, created_at")
                .param("id", id)
                .query((result, rowNumber) -> new AllowedRow(result.getLong(1), String.valueOf(result.getString(2)),
                        String.valueOf(result.getString(3)), result.getTimestamp(4)
                                .toInstant()))
                .optional();
    }

    // ---- 점검 커서 ----

    public Optional<Cursor> cursor(String type) {
        return jdbcClient.sql("""
                SELECT last_id, rules_version, pass_started_at, last_pass_finished_at
                  FROM kasl.exposure_scan_cursor WHERE target_type = :type
                """)
                .param("type", type)
                .query((result, rowNumber) -> {
                    Timestamp finished = result.getTimestamp(4);
                    return new Cursor(result.getLong(1), result.getInt(2), result.getTimestamp(3)
                            .toInstant(), finished == null ? null : finished.toInstant());
                })
                .optional();
    }

    public void saveCursor(String type, Cursor cursor) {
        jdbcClient
                .sql("""
                        INSERT INTO kasl.exposure_scan_cursor (target_type, last_id, rules_version, pass_started_at,
                                                               last_pass_finished_at)
                        VALUES (:type, :lastId, :rules, :started, :finished)
                        ON CONFLICT (target_type) DO UPDATE
                           SET last_id = EXCLUDED.last_id, rules_version = EXCLUDED.rules_version,
                               pass_started_at = EXCLUDED.pass_started_at, last_pass_finished_at = EXCLUDED.last_pass_finished_at,
                               failed_at = NULL
                        """)
                .param("type", type)
                .param("lastId", cursor.lastId())
                .param("rules", cursor.rulesVersion())
                .param("started", Timestamp.from(cursor.passStartedAt()))
                .param("finished", cursor.lastPassFinishedAt() == null
                        ? null
                        : Timestamp.from(cursor.lastPassFinishedAt()))
                .update();
    }

    /** 그 종류의 점검이 실패했다고 적는다. 다음 실행이 오류 없이 커서를 저장하면({@link #saveCursor}) 지워진다. 커서는 그대로 둔다. */
    public void markFailed(String type, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.exposure_scan_cursor (target_type, last_id, rules_version, pass_started_at, failed_at)
                VALUES (:type, 0, 0, :now, :now)
                ON CONFLICT (target_type) DO UPDATE SET failed_at = EXCLUDED.failed_at
                """)
                .param("type", type)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 마지막 점검이 실패한 종류의 수. */
    public int countFailed() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.exposure_scan_cursor WHERE failed_at IS NOT NULL")
                .query(Integer.class)
                .single();
    }

    /** 종류마다 점검 회차를 마지막으로 끝낸 시각 가운데 가장 이른 것. 끝낸 적이 없는 종류가 있거나 종류가 없으면 빈 값. */
    public Optional<Instant> lastFullScan() {
        List<Timestamp> found = jdbcClient
                .sql("SELECT last_pass_finished_at FROM kasl.exposure_scan_cursor ORDER BY last_pass_finished_at NULLS FIRST LIMIT 1")
                .query((result, rowNumber) -> result.getTimestamp(1))
                .list();
        if (found.isEmpty() || found.get(0) == null) {
            return Optional.empty();
        }
        return Optional.of(found.get(0)
                .toInstant());
    }

    // ---- 콘텐츠 종류의 표 ----

    /**
     * 공개된 콘텐츠 글(공개 상태가 있으면 공개, 휴지통이 있으면 휴지통 밖)을 id 순서로 읽는다.
     */
    public List<ContentRow> scanContent(ContentType<?> type, long afterId, int limit) {
        StringBuilder columns = new StringBuilder("id, ").append(type.titleColumn());
        for (String column : type.htmlColumns()) {
            columns.append(", ")
                    .append(column);
        }
        String published = type.publishable() ? "AND status = 'PUBLISHED'" : "";
        String notTrashed = type.trashable() ? "AND deleted_at IS NULL" : "";
        return jdbcClient
                .sql("""
                        SELECT %s FROM %s
                         WHERE id > :after %s %s
                         ORDER BY id
                         LIMIT :limit
                        """.formatted(columns, type.table(), published, notTrashed))
                .param("after", afterId)
                .param("limit", limit)
                .query((result, rowNumber) -> {
                    Map<String, String> html = new LinkedHashMap<>();
                    int index = 3;
                    for (String column : type.htmlColumns()) {
                        String value = result.getString(index++);
                        html.put(column, value == null ? "" : value);
                    }
                    String title = result.getString(2);
                    return new ContentRow(result.getLong(1), title == null ? "" : title, html);
                })
                .list();
    }

    /**
     * 콘텐츠 글의 지금 상태: 없으면 {@code GONE}, 휴지통에 있거나 숨김이면 {@code HIDDEN}, 그 밖은 {@code VISIBLE}.
     */
    public TargetState contentState(ContentType<?> type, long id) {
        String status = type.publishable() ? "status = 'HIDDEN'" : "false";
        String trashed = type.trashable() ? "deleted_at IS NOT NULL" : "false";
        return jdbcClient.sql("SELECT (%s) OR (%s) FROM %s WHERE id = :id".formatted(status, trashed, type.table()))
                .param("id", id)
                .query(Boolean.class)
                .optional()
                .map(hidden -> hidden ? TargetState.HIDDEN : TargetState.VISIBLE)
                .orElse(TargetState.GONE);
    }

    /** 콘텐츠 글 하나(상태와 관계없이). 없거나 휴지통이면 빈 값. */
    public Optional<ContentRow> content(ContentType<?> type, long id) {
        StringBuilder columns = new StringBuilder("id, ").append(type.titleColumn());
        for (String column : type.htmlColumns()) {
            columns.append(", ")
                    .append(column);
        }
        String notTrashed = type.trashable() ? "AND deleted_at IS NULL" : "";
        return jdbcClient.sql("SELECT %s FROM %s WHERE id = :id %s".formatted(columns, type.table(), notTrashed))
                .param("id", id)
                .query((result, rowNumber) -> {
                    Map<String, String> html = new LinkedHashMap<>();
                    int index = 3;
                    for (String column : type.htmlColumns()) {
                        String value = result.getString(index++);
                        html.put(column, value == null ? "" : value);
                    }
                    String title = result.getString(2);
                    return new ContentRow(result.getLong(1), title == null ? "" : title, html);
                })
                .optional();
    }
}
