package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.privacy.ProvisionSeriesEntry;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.privacy.DataSubjects;
import dev.isaacwell.kasl.privacy.PrivacyProvision;
import dev.isaacwell.kasl.privacy.BasisArticle;
import dev.isaacwell.kasl.privacy.PrivacyProvision.ProvisionStatus;
import dev.isaacwell.kasl.privacy.PrivacyProvision.RequestType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.ScopeMethod;
import dev.isaacwell.kasl.privacy.PrivacyProvision.UseType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 제공 기록·대장의 저장소 ({@code kasl.privacy_provision}). 입력 검사와 감사 기록은 {@code ProvisionLedger}가 한다.
 */
public class ProvisionLedgerRepository {

    private static final String COLUMNS = """
            id, hold_id, requested_on, requester, use_type, status, request_type,
            recipient_org, recipient_contact, purpose, basis_article, basis_item, legal_basis_note,
            basis_judgement::text AS basis_judgement, items, provided_on, period_note, form, limitation_request,
            series_of, recipient_id, recipient_revision, access_visibility,
            hidden_basis, choice_reason, created_by_name, created_at, updated_by_name, updated_at, version
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public ProvisionLedgerRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 칸에 남길 이름({@link RecorderNames}). */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    // ---- 조회 ----

    /** 대장의 한 행. */
    public Optional<PrivacyProvision> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.privacy_provision WHERE id = :id")
                .param("id", id)
                .query(ProvisionLedgerRepository::map)
                .optional()
                .map(found -> withScopes(List.of(found)).get(0));
    }

    /** 대장(최근에 적은 것부터). */
    public List<PrivacyProvision> list(long offset, int limit) {
        return withScopes(jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_provision
                 ORDER BY created_at DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query(ProvisionLedgerRepository::map)
                .list());
    }

    /** 대장의 전체 수. */
    public long count() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.privacy_provision")
                .query(Long.class)
                .single();
    }

    /** 적은 시각이 {@code from} 이상 {@code to} 미만인 행(적은 순서). */
    public List<PrivacyProvision> createdBetween(Instant from, Instant to) {
        return withScopes(jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_provision
                 WHERE created_at >= :from AND created_at < :to
                 ORDER BY created_at, id
                """.formatted(COLUMNS))
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(ProvisionLedgerRepository::map)
                .list());
    }

    /** 그 보류들에 이어진 행(제공한 날 순서). 목록이 비어 있으면 부르지 않는다. */
    public List<PrivacyProvision> ofHolds(List<Long> holdIds) {
        return withScopes(jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_provision
                 WHERE hold_id IN (:ids)
                 ORDER BY provided_on, id
                """.formatted(COLUMNS))
                .param("ids", holdIds)
                .query(ProvisionLedgerRepository::map)
                .list());
    }

    /** 그 정보주체가 대상인 행(최근 것부터 50개). */
    public List<PrivacyProvision> ofSubject(String subjectType, long subjectId) {
        return withScopes(jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_provision p
                 WHERE EXISTS (SELECT 1 FROM kasl.privacy_provision_scope c
                                 JOIN kasl.privacy_provision_subject s ON s.scope_id = c.id
                                WHERE c.provision_id = p.id AND s.subject_type = :type AND s.subject_id = :id)
                 ORDER BY created_at DESC, id DESC
                 LIMIT 50
                """.formatted(COLUMNS))
                .param("type", subjectType)
                .param("id", subjectId)
                .query(ProvisionLedgerRepository::map)
                .list());
    }

    /**
     * 그 기록들 가운데 하나라도 대상인 행 가운데 본인 열람에서 보이기로 고른 것(제공한 날 순서). 숨김 행은 읽지 않는다.
     *
     * @param refs
     *            종류와 id의 쌍
     */
    public List<PrivacyProvision> shownProvisionsOf(List<DataSubjects.Ref> refs) {
        if (refs.isEmpty()) {
            return List.of();
        }
        List<String> types = refs.stream()
                .map(DataSubjects.Ref::type)
                .toList();
        List<Long> ids = refs.stream()
                .map(DataSubjects.Ref::id)
                .toList();
        return withScopes(jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_provision p
                 WHERE p.status = 'PROVIDED' AND p.access_visibility = 'SHOWN'
                   AND EXISTS (SELECT 1 FROM kasl.privacy_provision_scope c
                                 JOIN kasl.privacy_provision_subject s ON s.scope_id = c.id
                                 JOIN unnest(CAST(:types AS text[]), CAST(:ids AS bigint[])) AS r(t, i)
                                   ON s.subject_type = r.t AND s.subject_id = r.i
                                WHERE c.provision_id = p.id)
                 ORDER BY provided_on, id
                """.formatted(COLUMNS))
                .param("types", types.toArray(String[]::new))
                .param("ids", ids.toArray(Long[]::new))
                .query(ProvisionLedgerRepository::map)
                .list());
    }

    /** 사이트 기록 밖의 사람 구역이 있고 본인 열람에서 보이기로 고른 행(제공한 날 순서). 열람 요구 처리에서 원본 명단을 확인한다. */
    public List<PrivacyProvision> shownUnlisted() {
        return withScopes(jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_provision p
                 WHERE p.status = 'PROVIDED' AND p.access_visibility = 'SHOWN'
                   AND EXISTS (SELECT 1 FROM kasl.privacy_provision_scope c
                                WHERE c.provision_id = p.id AND c.method = 'UNLISTED')
                 ORDER BY provided_on, id
                """.formatted(COLUMNS))
                .query(ProvisionLedgerRepository::map)
                .list());
    }

    /** 같은 정기 제공의 회차들(제공한 날 순서). */
    public List<ProvisionSeriesEntry> series(long root) {
        return jdbcClient.sql("""
                SELECT id, provided_on, created_at FROM kasl.privacy_provision
                 WHERE id = :root OR series_of = :root
                 ORDER BY coalesce(provided_on, (created_at AT TIME ZONE 'Asia/Seoul')::date), id
                """)
                .param("root", root)
                .query((result, row) -> new ProvisionSeriesEntry(result.getLong("id"), PrivacyRows.date(result,
                        "provided_on")))
                .list();
    }

    /** 그 행의 회차 묶음의 첫 회차 id(그 행이 첫 회차이면 자신). 없는 행이면 빈 값. */
    public Optional<Long> seriesRoot(long id) {
        return jdbcClient.sql("SELECT coalesce(series_of, id) FROM kasl.privacy_provision WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .optional();
    }

    // ---- 대상 구역 ----

    /** 행들에 대상 구역을 붙인다. */
    public List<PrivacyProvision> withScopes(List<PrivacyProvision> rows) {
        if (rows.isEmpty()) {
            return rows;
        }
        List<Long> ids = rows.stream()
                .map(PrivacyProvision::id)
                .toList();
        Map<Long, List<Long>> picked = new HashMap<>();
        Map<Long, String> pickedTypes = new HashMap<>();
        jdbcClient.sql("""
                SELECT s.scope_id, s.subject_type, s.subject_id
                  FROM kasl.privacy_provision_subject s
                  JOIN kasl.privacy_provision_scope c ON c.id = s.scope_id
                 WHERE c.provision_id IN (:ids) AND c.method = 'PICKED'
                 ORDER BY s.scope_id, s.subject_id
                """)
                .param("ids", ids)
                .query((result, row) -> {
                    long scope = result.getLong(1);
                    pickedTypes.put(scope, result.getString(2));
                    picked.computeIfAbsent(scope, key -> new ArrayList<>())
                            .add(result.getLong(3));
                    return scope;
                })
                .list();
        Map<Long, List<PrivacyProvision.Scope>> scopes = new HashMap<>();
        jdbcClient.sql("""
                SELECT c.id, c.provision_id, c.method, c.subject_type, c.condition::text AS condition,
                       c.condition_summary, c.as_of, c.description, c.source_location, c.count_at_record,
                       (SELECT count(*) FROM kasl.privacy_provision_subject s WHERE s.scope_id = c.id) AS count_now
                  FROM kasl.privacy_provision_scope c
                 WHERE c.provision_id IN (:ids)
                 ORDER BY c.provision_id, c.position, c.id
                """)
                .param("ids", ids)
                .query((result, row) -> {
                    long scopeId = result.getLong("id");
                    String condition = result.getString("condition");
                    Map<String, String> values = new LinkedHashMap<>();
                    if (condition != null) {
                        Json.readObject(condition)
                                .forEach((key, value) -> values.put(key, String.valueOf(value)));
                    }
                    int countValue = result.getInt("count_at_record");
                    Integer count = result.wasNull() ? null : countValue;
                    String type = result.getString("subject_type");
                    List<String> refs = picked.getOrDefault(scopeId, List.of())
                            .stream()
                            .map(id -> pickedTypes.get(scopeId) + ":" + id)
                            .toList();
                    PrivacyProvision.Scope scope = new PrivacyProvision.Scope(scopeId, ScopeMethod.valueOf(result
                            .getString("method")), type, values, result.getString("condition_summary"),
                            PrivacyRows.date(result, "as_of"), result.getString("description"), result.getString(
                                    "source_location"),
                            count, result.getInt("count_now"), refs);
                    scopes.computeIfAbsent(result.getLong("provision_id"), key -> new ArrayList<>())
                            .add(scope);
                    return scope;
                })
                .list();
        return rows.stream()
                .map(found -> found.withScopes(scopes.getOrDefault(found.id(), List.of())))
                .toList();
    }

    /**
     * 구역을 더한다.
     *
     * @return 구역 id
     */
    public long insertScope(long provisionId, int position, ScopeValues scope) {
        return jdbcClient.sql("""
                INSERT INTO kasl.privacy_provision_scope (provision_id, position, method, subject_type, condition,
                        condition_summary, as_of, description, source_location, count_at_record)
                VALUES (:provision, :position, :method, :type, CAST(:condition AS jsonb), :summary, :asOf,
                        :description, :source, :count)
                RETURNING id
                """)
                .paramSource(scopeParams(scope).addValue("provision", provisionId)
                        .addValue("position", position))
                .query(Long.class)
                .single();
    }

    /** 사이트 기록 밖의 사람 구역의 글과 대략의 인원, 구역의 순서를 고친다. */
    public void updateScope(long scopeId, int position, ScopeValues scope) {
        jdbcClient.sql("""
                UPDATE kasl.privacy_provision_scope
                   SET position = :position, description = :description, source_location = :source,
                       count_at_record = CASE WHEN method = 'GROUP' THEN count_at_record ELSE :count END
                 WHERE id = :id
                """)
                .paramSource(scopeParams(scope).addValue("id", scopeId)
                        .addValue("position", position))
                .update();
    }

    /** 묶음의 조건·기준일·인원을 바꾼다(명단 다시 만들기). */
    public void rebuildGroup(long scopeId, ScopeValues scope) {
        jdbcClient.sql("""
                UPDATE kasl.privacy_provision_scope
                   SET condition = CAST(:condition AS jsonb), condition_summary = :summary, as_of = :asOf,
                       count_at_record = :count
                 WHERE id = :id
                """)
                .paramSource(scopeParams(scope).addValue("id", scopeId))
                .update();
        jdbcClient.sql("DELETE FROM kasl.privacy_provision_subject WHERE scope_id = :id")
                .param("id", scopeId)
                .update();
    }

    /** 구역을 지운다(명단도 함께). */
    public void deleteScope(long scopeId) {
        jdbcClient.sql("DELETE FROM kasl.privacy_provision_scope WHERE id = :id")
                .param("id", scopeId)
                .update();
    }

    /** 구역에 이어진 id(고른 사람의 지금 명단). */
    public List<Long> subjectIds(long scopeId) {
        return jdbcClient.sql("SELECT subject_id FROM kasl.privacy_provision_subject WHERE scope_id = :id ORDER BY 1")
                .param("id", scopeId)
                .query((result, row) -> result.getLong(1))
                .list();
    }

    /** 명단에 더한다(이미 있는 것은 건너뛴다). */
    public void addSubjects(long scopeId, String type, List<Long> ids) {
        if (ids.isEmpty()) {
            return;
        }
        jdbcClient.sql("""
                INSERT INTO kasl.privacy_provision_subject (scope_id, subject_type, subject_id)
                SELECT :scope, :type, unnest(CAST(:ids AS bigint[]))
                ON CONFLICT DO NOTHING
                """)
                .param("scope", scopeId)
                .param("type", type)
                .param("ids", ids.toArray(Long[]::new))
                .update();
    }

    /** 명단에서 뺀다. */
    public void removeSubjects(long scopeId, List<Long> ids) {
        if (ids.isEmpty()) {
            return;
        }
        jdbcClient.sql("""
                DELETE FROM kasl.privacy_provision_subject
                 WHERE scope_id = :scope AND subject_id = ANY(CAST(:ids AS bigint[]))
                """)
                .param("scope", scopeId)
                .param("ids", ids.toArray(Long[]::new))
                .update();
    }

    /** 고른 사람 구역의 등록 때 인원을 지금 명단의 수로 맞춘다(고친 뒤). */
    public void resetPickedCount(long scopeId) {
        jdbcClient.sql("""
                UPDATE kasl.privacy_provision_scope
                   SET count_at_record = (SELECT count(*) FROM kasl.privacy_provision_subject WHERE scope_id = :id)
                 WHERE id = :id
                """)
                .param("id", scopeId)
                .update();
    }

    // ---- 파기된 원천의 연결 정리 ----

    /** 정리할 연결 표: 제공 대장의 명단과 정보주체 요구의 기록. */
    private static final List<String> LINK_TABLES = List.of("kasl.privacy_provision_subject",
            "kasl.privacy_request_subject");

    /** 그 종류로 이어진 id를 {@code after}보다 큰 것부터 {@code limit}개(두 연결 표를 합쳐 겹치지 않게). */
    public List<Long> linkedIds(String type, long after, int limit) {
        return jdbcClient
                .sql("""
                        SELECT subject_id FROM (
                            SELECT subject_id FROM kasl.privacy_provision_subject WHERE subject_type = :type AND subject_id > :after
                            UNION
                            SELECT subject_id FROM kasl.privacy_request_subject WHERE subject_type = :type AND subject_id > :after
                        ) linked ORDER BY subject_id LIMIT :limit
                        """)
                .param("type", type)
                .param("after", after)
                .param("limit", limit)
                .query((result, row) -> result.getLong(1))
                .list();
    }

    /**
     * 그 종류의 그 id들로 이어진 연결을 지운다.
     *
     * @return 지운 연결의 수(두 표를 합친 것)
     */
    public int deleteLinks(String type, List<Long> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        int deleted = 0;
        for (String table : LINK_TABLES) {
            deleted += jdbcClient.sql("DELETE FROM " + table
                    + " WHERE subject_type = :type AND subject_id = ANY(CAST(:ids AS bigint[]))")
                    .param("type", type)
                    .param("ids", ids.toArray(Long[]::new))
                    .update();
        }
        return deleted;
    }

    // ---- 적기 ----

    /** 대장에 적는다. 없는 보류를 가리키면 {@code DataIntegrityViolationException}이 난다. */
    public long insert(ProvisionValues values, @Nullable Long holdId, @Nullable Long seriesOf, @Nullable Long createdBy,
            String createdByName, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.privacy_provision (hold_id, requested_on, requester, use_type, status, request_type,
                        recipient_org, recipient_contact, purpose, basis_article, basis_item,
                        legal_basis_note, basis_judgement, items, provided_on, period_note, form, limitation_request,
                        series_of, recipient_id, recipient_revision, access_visibility, hidden_basis, choice_reason,
                        closed_at, created_by, created_by_name, created_at)
                VALUES (:holdId, :requestedOn, :requester, :useType, :status, :requestType, :recipient,
                        :recipientContact, :purpose, :basis, :basisItem, :basisNote, CAST(:judgement AS jsonb), :items,
                        :providedOn, :periodNote, :form, :limitation, :seriesOf, :recipientId, :recipientRevision,
                        :visibility, :hiddenBasis,
                        :choiceReason, :now, :by, :byName, :now)
                RETURNING id
                """)
                .paramSource(params(values).addValue("holdId", holdId, Types.BIGINT)
                        .addValue("seriesOf", seriesOf, Types.BIGINT)
                        .addValue("by", createdBy, Types.BIGINT)
                        .addValue("byName", createdByName)
                        .addValue("now", Timestamp.from(now)))
                .query(Long.class)
                .single();
    }

    /**
     * 대장의 행을 고친다. 보류와의 연결은 바꾸지 않는다.
     *
     * @return 고친 행 수(버전이 맞지 않으면 0)
     */
    public int update(long id, long version, ProvisionValues values, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_provision
                   SET requested_on = :requestedOn, requester = :requester, use_type = :useType, status = :status,
                       request_type = :requestType, recipient_org = :recipient,
                       recipient_contact = :recipientContact, purpose = :purpose, basis_article = :basis,
                       basis_item = :basisItem, legal_basis_note = :basisNote,
                       basis_judgement = CAST(:judgement AS jsonb), items = :items, provided_on = :providedOn,
                       period_note = :periodNote, form = :form, limitation_request = :limitation,
                       access_visibility = :visibility, hidden_basis = :hiddenBasis, choice_reason = :choiceReason,
                       updated_by_name = :byName, updated_at = :now,
                       version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .paramSource(params(values).addValue("byName", updatedByName)
                        .addValue("now", Timestamp.from(now))
                        .addValue("id", id)
                        .addValue("version", version))
                .update();
    }

    /**
     * 버전만 올린다(명단 다시 만들기처럼 행의 칸은 그대로인 고치기).
     *
     * @return 고친 행 수(버전이 맞지 않으면 0)
     */
    public int touch(long id, long version, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_provision
                   SET updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    // ---- 파기 ----

    /** 기준일(제공한 날, 주지 않았으면 적은 날의 한국 날짜)이 그 날보다 앞선 행(id 순서). */
    public List<HoldLinkedRow> closedBefore(LocalDate cutoff) {
        return jdbcClient.sql("""
                SELECT id, hold_id FROM kasl.privacy_provision
                 WHERE coalesce(provided_on, (created_at AT TIME ZONE 'Asia/Seoul')::date) < :cutoff ORDER BY id
                """)
                .param("cutoff", cutoff)
                .query((result, row) -> new HoldLinkedRow(result.getLong(1), PrivacyRows.id(result, "hold_id")))
                .list();
    }

    /**
     * 행을 지운다. 목록이 비어 있으면 부르지 않는다.
     *
     * @return 지운 수
     */
    public long delete(List<Long> ids) {
        return jdbcClient.sql("DELETE FROM kasl.privacy_provision WHERE id IN (:ids)")
                .param("ids", ids)
                .update();
    }

    // ---- 도우미 ----

    private static MapSqlParameterSource params(ProvisionValues values) {
        MapSqlParameterSource source = new MapSqlParameterSource();
        RequestType requestType = values.requestType();
        Visibility visibility = values.visibility();
        source.addValue("requestedOn", values.requestedOn(), Types.DATE);
        source.addValue("requester", values.requester(), Types.VARCHAR);
        source.addValue("useType", values.useType()
                .name());
        source.addValue("status", values.status()
                .name());
        source.addValue("requestType", requestType == null ? null : requestType.name(), Types.VARCHAR);
        source.addValue("recipient", values.recipientOrg());
        source.addValue("recipientContact", values.recipientContact(), Types.VARCHAR);
        source.addValue("purpose", values.purpose());
        source.addValue("basis", values.basisArticle() == null
                ? null
                : values.basisArticle()
                        .name(),
                Types.VARCHAR);
        source.addValue("basisItem", values.basisItem(), Types.INTEGER);
        source.addValue("judgement", values.basisJudgement()
                .isEmpty() ? null : Json.write(values.basisJudgement()), Types.VARCHAR);
        source.addValue("recipientId", values.recipientId(), Types.BIGINT);
        source.addValue("recipientRevision", values.recipientRevision(), Types.INTEGER);
        source.addValue("basisNote", values.legalBasisNote(), Types.VARCHAR);
        source.addValue("items", values.items());
        source.addValue("providedOn", values.providedOn(), Types.DATE);
        source.addValue("periodNote", values.periodNote(), Types.VARCHAR);
        source.addValue("form", values.form(), Types.VARCHAR);
        source.addValue("limitation", values.limitationRequest(), Types.VARCHAR);
        source.addValue("visibility", visibility == null ? null : visibility.name(), Types.VARCHAR);
        source.addValue("hiddenBasis", values.hiddenBasis(), Types.VARCHAR);
        source.addValue("choiceReason", values.choiceReason(), Types.VARCHAR);
        return source;
    }

    private static MapSqlParameterSource scopeParams(ScopeValues scope) {
        MapSqlParameterSource source = new MapSqlParameterSource();
        source.addValue("method", scope.method()
                .name());
        source.addValue("type", scope.subjectType(), Types.VARCHAR);
        source.addValue("condition", scope.method() == ScopeMethod.GROUP ? Json.write(scope.condition()) : null,
                Types.VARCHAR);
        source.addValue("summary", scope.conditionSummary(), Types.VARCHAR);
        source.addValue("asOf", scope.asOf(), Types.DATE);
        source.addValue("description", scope.description(), Types.VARCHAR);
        source.addValue("source", scope.sourceLocation(), Types.VARCHAR);
        source.addValue("count", scope.count(), Types.INTEGER);
        return source;
    }

    private static PrivacyProvision map(ResultSet result, int row) throws SQLException {
        String requestType = result.getString("request_type");
        String visibility = result.getString("access_visibility");
        String basisArticle = result.getString("basis_article");
        return new PrivacyProvision(result.getLong("id"), PrivacyRows.id(result, "hold_id"), PrivacyRows.date(
                result, "requested_on"), result.getString("requester"),
                UseType.valueOf(result.getString(
                        "use_type")),
                ProvisionStatus.valueOf(result.getString("status")), requestType == null
                        ? null
                        : RequestType.valueOf(requestType),
                result.getString(
                        "recipient_org"),
                result.getString("recipient_contact"), result.getString(
                        "purpose"),
                basisArticle == null ? null : BasisArticle.valueOf(basisArticle), integer(result, "basis_item"),
                result.getString("legal_basis_note"), ProvisionRecipientRepository.judgement(result.getString(
                        "basis_judgement")),
                result.getString("items"), PrivacyRows.date(result, "provided_on"),
                result.getString("period_note"), result.getString("form"), result.getString(
                        "limitation_request"),
                List.of(), PrivacyRows.id(result, "series_of"), PrivacyRows.id(result, "recipient_id"), integer(result,
                        "recipient_revision"),
                visibility == null
                        ? null
                        : Visibility.valueOf(visibility),
                result.getString("hidden_basis"), result
                        .getString("choice_reason"),
                result.getString("created_by_name"), result.getTimestamp(
                        "created_at")
                        .toInstant(),
                result.getString("updated_by_name"), PrivacyRows.instant(result,
                        "updated_at"),
                result.getLong("version"));
    }

    private static @Nullable Integer integer(ResultSet result, String column) throws SQLException {
        int value = result.getInt(column);
        return result.wasNull() ? null : value;
    }

    /**
     * 이용·제공 내역 통지의 점검 표: 그 기간(제공한 날)에 제3자에게 제공한 행을 근거·수사기관 요청인지·받은 곳으로 묶은 수.
     */
    public List<NoticeRow> noticeRows(LocalDate from, LocalDate to) {
        return jdbcClient.sql("""
                SELECT basis_article, basis_item, request_type IS NOT NULL AS request, recipient_org, count(*) AS rows
                  FROM kasl.privacy_provision
                 WHERE status = 'PROVIDED' AND use_type = 'THIRD_PARTY' AND provided_on BETWEEN :from AND :to
                 GROUP BY basis_article, basis_item, request_type IS NOT NULL, recipient_org
                 ORDER BY basis_article, basis_item, request, recipient_org
                """)
                .param("from", from)
                .param("to", to)
                .query((result, row) -> new NoticeRow(BasisArticle.valueOf(result.getString(1)), integer(result,
                        "basis_item"), result.getBoolean(3), result.getString(4), result.getInt(5)))
                .list();
    }

    /**
     * 점검 표의 묶음 하나.
     *
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     * @param request
     *            수사기관 요청인지(영장·임의제출)
     * @param recipientOrg
     *            받은 곳
     * @param count
     *            행 수
     */
    public record NoticeRow(BasisArticle basisArticle, @Nullable Integer basisItem, boolean request,
            String recipientOrg, int count) {
    }

    /**
     * 적기·고치기에서 검사를 마친 값. 칸은 {@code ProvisionLedger.ProvisionForm}과 같고, 목록 항목의 회차이면 그 항목과 버전이 있다.
     */
    public record ProvisionValues(@Nullable LocalDate requestedOn, @Nullable String requester, UseType useType,
            ProvisionStatus status, @Nullable RequestType requestType, String recipientOrg,
            @Nullable String recipientContact, String purpose, @Nullable BasisArticle basisArticle,
            @Nullable Integer basisItem,
            @Nullable String legalBasisNote, Map<String, String> basisJudgement, String items,
            @Nullable LocalDate providedOn, @Nullable String periodNote, @Nullable String form,
            @Nullable String limitationRequest, @Nullable Visibility visibility, @Nullable String hiddenBasis,
            @Nullable String choiceReason, @Nullable Long recipientId, @Nullable Integer recipientRevision) {
    }

    /**
     * 검사를 마친 대상 구역의 값.
     *
     * @param method
     *            고르는 방법
     * @param subjectType
     *            종류(기록 밖의 사람은 {@code null})
     * @param condition
     *            묶음의 조건
     * @param conditionSummary
     *            묶음의 요약
     * @param asOf
     *            묶음의 기준일
     * @param description
     *            기록 밖의 사람: 누구인지
     * @param sourceLocation
     *            기록 밖의 사람: 원본 명단이 있는 곳
     * @param count
     *            등록 때 인원(기록 밖의 사람은 대략의 인원)
     */
    public record ScopeValues(ScopeMethod method, @Nullable String subjectType, Map<String, String> condition,
            @Nullable String conditionSummary, @Nullable LocalDate asOf, @Nullable String description,
            @Nullable String sourceLocation, @Nullable Integer count) {
    }
}
