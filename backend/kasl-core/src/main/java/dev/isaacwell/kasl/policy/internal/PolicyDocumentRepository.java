package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.policy.PolicyApproval;
import dev.isaacwell.kasl.policy.PolicyDocument;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyStatus;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 문서 테이블({@code kasl.policy_document})의 접근. 설정 요약이 jsonb라 JPA 대신 SQL로 다룬다.
 */
public class PolicyDocumentRepository {

    private static final String COLUMNS = """
            id, kind, version, status, effective_from, effective_to, body_html,
            html_sanitizer_version, generated_from::text AS generated_from, major_change, reconsent_required,
            change_reason, approved_by_name, approved_by_title, approved_at, approval_ref, created_by, created_at, updated_by,
            updated_at, lock_version
            """;

    private static final String FACTS = "facts";

    /** 템플릿으로 만든 항목마다의 요약값. */
    private static final String SECTIONS = "sections";

    private static final String ENFORCED = "enforced";

    /** 시행 기록의 이름: 시행할 때의 개인정보처리자 이름. */
    public static final String ENFORCED_PROCESSOR_NAME = "processorName";

    /** 시행 기록의 이름: 시행할 때 시스템이 확인한 것과 관리자가 확인한 것. */
    public static final String REVIEW = "review";

    /** 시행 기록의 이름: 처리방침에 고정한 국외 이전 목록. */
    public static final String OVERSEAS = "overseas";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public PolicyDocumentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 초안을 넣는다. 버전 번호는 그 종류의 가장 큰 번호 다음이다. */
    public long insertDraft(PolicyKind kind, String bodyHtml, int sanitizerVersion, Map<String, String> facts,
            @Nullable Map<String, String> sections, long createdBy, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.policy_document (kind, version, status, body_html, html_sanitizer_version,
                        generated_from, major_change, reconsent_required, created_by, created_at, updated_by,
                        updated_at, lock_version)
                VALUES (:kind,
                        (SELECT coalesce(max(version), 0) + 1 FROM kasl.policy_document WHERE kind = :kind),
                        'DRAFT', :bodyHtml, :sanitizerVersion, CAST(:generatedFrom AS jsonb), false, false,
                        :createdBy, :now, :createdBy, :now, 0)
                RETURNING id
                """)
                .param("kind", kind.name())
                .param("bodyHtml", bodyHtml)
                .param("sanitizerVersion", sanitizerVersion)
                .param("generatedFrom", Json.write(generatedFrom(facts, sections)))
                .param("createdBy", createdBy)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    public Optional<PolicyDocument> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.policy_document WHERE id = :id")
                .param("id", id)
                .query(PolicyDocumentRepository::map)
                .optional();
    }

    public Optional<PolicyDocument> find(PolicyKind kind, int version) {
        return jdbcClient
                .sql("SELECT " + COLUMNS + " FROM kasl.policy_document WHERE kind = :kind AND version = :version")
                .param("kind", kind.name())
                .param("version", version)
                .query(PolicyDocumentRepository::map)
                .optional();
    }

    /** 그 상태의 버전(최근 버전부터). 시행 중인 버전과 진행 중인 버전은 종류마다 많아야 하나다. */
    public List<PolicyDocument> findByStatus(PolicyKind kind, PolicyStatus status) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.policy_document
                 WHERE kind = :kind AND status = :status
                 ORDER BY version DESC
                """.formatted(COLUMNS))
                .param("kind", kind.name())
                .param("status", status.name())
                .query(PolicyDocumentRepository::map)
                .list();
    }

    /** 종류와 상관없이 시행하거나 시행을 예약한 버전이 하나라도 있는지(사이트가 문서로 운영을 시작했는지). */
    public boolean anyInEffectOrScheduled() {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM kasl.policy_document WHERE status <> 'DRAFT')")
                .query(Boolean.class)
                .single();
    }

    /** 이 버전보다 앞서 시행된 버전 가운데 가장 가까운 것. */
    public Optional<PolicyDocument> findPrevious(PolicyKind kind, int version) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                 FROM kasl.policy_document
                WHERE kind = :kind AND version < :version AND status IN ('CURRENT', 'ARCHIVED')
                ORDER BY version DESC LIMIT 1
                """)
                .param("kind", kind.name())
                .param("version", version)
                .query(PolicyDocumentRepository::map)
                .optional();
    }

    /** 시행 시각이 된 시행 예정 버전(시행 시각 순). 시행을 마칠 때까지 다른 변경(예약 취소)이 끼어들지 않게 행을 잠근다. */
    public List<PolicyDocument> findDue(Instant now) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                 FROM kasl.policy_document
                WHERE status = 'SCHEDULED' AND effective_from <= :now
                ORDER BY effective_from, id
                  FOR UPDATE
                """)
                .param("now", Timestamp.from(now))
                .query(PolicyDocumentRepository::map)
                .list();
    }

    public List<PolicyDocument> list(PolicyKind kind, long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.policy_document
                 WHERE kind = :kind
                 ORDER BY version DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS))
                .param("kind", kind.name())
                .param("limit", limit)
                .param("offset", offset)
                .query(PolicyDocumentRepository::map)
                .list();
    }

    public long count(PolicyKind kind) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.policy_document WHERE kind = :kind")
                .param("kind", kind.name())
                .query(Long.class)
                .single();
    }

    /** 시행한(시행 중이거나 이전) 버전 가운데 다시 동의가 필요하다고 표시한 가장 뒤의 버전 번호. */
    public Optional<Integer> latestReconsentVersion(PolicyKind kind) {
        return jdbcClient.sql("""
                SELECT version FROM kasl.policy_document
                 WHERE kind = :kind AND reconsent_required AND status IN ('CURRENT', 'ARCHIVED')
                 ORDER BY version DESC
                 LIMIT 1
                """)
                .param("kind", kind.name())
                .query(Integer.class)
                .optional();
    }

    /** 시행할 때 받은 답을 초안에 적는다: 중대한 변경(이용약관은 불리한 변경)인지와 다시 동의를 받아야 하는지, 방문자에게 알리는 바꾸는 이유. 시행하는 트랜잭션 안에서 부른다. */
    public void markChange(long id, boolean major, boolean reconsent, @Nullable String reason) {
        jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET major_change = :major, reconsent_required = :reconsent, change_reason = :reason
                 WHERE id = :id AND status = 'DRAFT'
                """)
                .param("major", major)
                .param("reconsent", reconsent)
                .param("reason", reason, Types.VARCHAR)
                .param("id", id)
                .update();
    }

    /** 초안의 본문을 바꾼다. 초안이 아니거나 버전이 다르면 0을 돌려준다. */
    public int updateDraft(long id, long lockVersion, String bodyHtml, int sanitizerVersion, long updatedBy,
            Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET body_html = :bodyHtml, html_sanitizer_version = :sanitizerVersion,
                       updated_by = :updatedBy, updated_at = :now, lock_version = lock_version + 1
                 WHERE id = :id AND status = 'DRAFT' AND lock_version = :lockVersion
                """)
                .param("bodyHtml", bodyHtml)
                .param("sanitizerVersion", sanitizerVersion)
                .param("updatedBy", updatedBy)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("lockVersion", lockVersion)
                .update();
    }

    /**
     * 초안의 항목을 다시 만든 본문과 항목마다의 요약값을 적는다. 요약값은 설정 요약과 같은 열({@code generated_from})의 {@code sections}에 둔다. 초안이 아니거나 버전이
     * 다르면 0을 돌려준다.
     */
    public int updateSection(long id, long lockVersion, String bodyHtml, int sanitizerVersion,
            Map<String, String> sections, long updatedBy, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET body_html = :bodyHtml, html_sanitizer_version = :sanitizerVersion,
                       generated_from = jsonb_set(generated_from, '{sections}', CAST(:sections AS jsonb)),
                       updated_by = :updatedBy, updated_at = :now, lock_version = lock_version + 1
                 WHERE id = :id AND status = 'DRAFT' AND lock_version = :lockVersion
                """)
                .param("bodyHtml", bodyHtml)
                .param("sanitizerVersion", sanitizerVersion)
                .param("sections", Json.write(sections))
                .param("updatedBy", updatedBy)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("lockVersion", lockVersion)
                .update();
    }

    /**
     * 초안의 본문 전체를 지금의 사실로 만든 본문으로 바꾼다. 항목마다의 요약값과 설정 요약을 함께 새로 적는다.
     *
     * @return 바꾼 행 수. 0이면 초안이 아니거나 그 사이에 다른 사람이 먼저 고쳤다
     */
    public int updateComposed(long id, long lockVersion, String bodyHtml, int sanitizerVersion,
            Map<String, String> sections, Map<String, String> facts, long updatedBy, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET body_html = :bodyHtml, html_sanitizer_version = :sanitizerVersion,
                       generated_from = jsonb_set(jsonb_set(generated_from, '{sections}', CAST(:sections AS jsonb)),
                                                  '{facts}', CAST(:facts AS jsonb)),
                       updated_by = :updatedBy, updated_at = :now, lock_version = lock_version + 1
                 WHERE id = :id AND status = 'DRAFT' AND lock_version = :lockVersion
                """)
                .param("bodyHtml", bodyHtml)
                .param("sanitizerVersion", sanitizerVersion)
                .param("sections", Json.write(sections))
                .param("facts", Json.write(facts))
                .param("updatedBy", updatedBy)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("lockVersion", lockVersion)
                .update();
    }

    /**
     * 템플릿으로 만들거나 다시 만든 항목마다의 요약값(제목 → 요약값). 직전 버전을 복사한 초안처럼 적어 둔 것이 없으면 빈 값이다.
     */
    public Optional<Map<String, String>> generatedSections(long id) {
        return jdbcClient.sql("SELECT generated_from::text FROM kasl.policy_document WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .flatMap(json -> {
                    if (!(Json.readObject(json)
                            .get(SECTIONS) instanceof Map<?, ?> map)) {
                        return Optional.empty();
                    }
                    Map<String, String> sections = new LinkedHashMap<>();
                    for (Map.Entry<?, ?> entry : map.entrySet()) {
                        sections.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
                    }
                    return Optional.of(sections);
                });
    }

    private static Map<String, Object> generatedFrom(Map<String, String> facts,
            @Nullable Map<String, String> sections) {
        Map<String, Object> generated = new LinkedHashMap<>();
        generated.put(FACTS, facts);
        if (sections != null) {
            generated.put(SECTIONS, sections);
        }
        return generated;
    }

    /**
     * 초안을 시행 예정이나 시행 중으로 바꾸고 승인 기록을 적는다. 시행할 때의 처리자 이름을 버전의 사실에 다시 적는다(제목이 시행할 때의 이름이 되게). 시행 기록은
     * {@code generated_from}의 {@code enforced}에 남긴다(도우미의 답의 값은 국외 이전만 남긴다: 처리방침에 공개하는 업체의 정보이고, 공개 폼이 이 값으로 안내한다). 초안이
     * 아니거나 버전이 다르면 0을 돌려준다.
     *
     * @param enforced
     *            시행 기록({@code wording}: 법 문구 개정 버전, {@code questions}: 질문 이름 → 그 답의 질문 버전,
     *            {@link #ENFORCED_PROCESSOR_NAME}: 그때의 처리자 이름, {@link #REVIEW}: 확인한 것, {@link #OVERSEAS}: 처리방침의 국외 이전
     *            목록)
     */
    public int enforceDraft(long id, long lockVersion, PolicyStatus status, Instant effectiveFrom,
            @Nullable PolicyApproval approval, @Nullable String processorName, Map<String, Object> enforced,
            @Nullable Map<String, String> facts, long updatedBy, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET status = :status, effective_from = :effectiveFrom, approved_by_name = :approvedByName,
                       approved_by_title = :approvedByTitle, approved_at = :approvedAt,
                       approval_ref = :approvalRef, updated_by = :updatedBy, updated_at = :now,
                       generated_from = jsonb_set(
                           CASE WHEN CAST(:processorName AS text) IS NULL
                                THEN generated_from || CAST(:facts AS jsonb)
                                ELSE jsonb_set(generated_from || CAST(:facts AS jsonb),
                                               '{facts,legal.processor-name}',
                                               to_jsonb(CAST(:processorName AS text))) END,
                           '{enforced}', CAST(:enforced AS jsonb)),
                       lock_version = lock_version + 1
                 WHERE id = :id AND status = 'DRAFT' AND lock_version = :lockVersion
                """)
                .param("status", status.name())
                .param("effectiveFrom", Timestamp.from(effectiveFrom))
                .param("approvedByName", approval == null ? null : approval.name(), Types.VARCHAR)
                .param("approvedByTitle", approval == null ? null : approval.title(), Types.VARCHAR)
                .param("approvedAt", approval == null ? null : Date.valueOf(approval.approvedOn()), Types.DATE)
                .param("approvalRef", approval == null ? null : approval.reference(), Types.VARCHAR)
                .param("processorName", processorName, Types.VARCHAR)
                .param("facts", facts == null ? "{}" : Json.write(Map.of(FACTS, facts)))
                .param("enforced", Json.write(enforced))
                .param("updatedBy", updatedBy)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("lockVersion", lockVersion)
                .update();
    }

    /** 시행할 때 고정한 국외 이전 목록(처리방침만). 그 기록이 없으면 빈 값이다. */
    public Optional<List<?>> enforcedOverseas(long id) {
        return jdbcClient
                .sql("SELECT (generated_from -> 'enforced')::text FROM kasl.policy_document WHERE id = :id")
                .param("id", id)
                .query((rs, row) -> Optional.ofNullable(rs.getString(1)))
                .optional()
                .flatMap(json -> json)
                .map(Json::readObject)
                .flatMap(enforced -> enforced.get(OVERSEAS) instanceof List<?> list
                        ? Optional.of(list)
                        : Optional.empty());
    }

    /**
     * 시행 기록({@link #enforceDraft}의 {@code enforced}). 시행하지 않았으면 빈 값이다. 시행 예약을 취소한 초안에는 취소한 기록이 남아 있으므로 초안에는 부르지 않는다.
     */
    public Map<String, Object> enforced(long id) {
        return jdbcClient.sql("SELECT generated_from::text FROM kasl.policy_document WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .map(json -> {
                    Map<String, Object> enforced = new LinkedHashMap<>();
                    if (Json.readObject(json)
                            .get(ENFORCED) instanceof Map<?, ?> map) {
                        map.forEach((name, value) -> enforced.put(String.valueOf(name), value));
                    }
                    return enforced;
                })
                .orElse(Map.of());
    }

    /** 그 종류의 시행 중인 버전을 이전 버전으로 돌린다. */
    public int archiveCurrent(PolicyKind kind, Instant effectiveTo, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET status = 'ARCHIVED', effective_to = :effectiveTo, updated_at = :now,
                       lock_version = lock_version + 1
                 WHERE kind = :kind AND status = 'CURRENT'
                """)
                .param("effectiveTo", Timestamp.from(effectiveTo))
                .param("now", Timestamp.from(now))
                .param("kind", kind.name())
                .update();
    }

    /** 시행 예정 버전을 시행 중으로 바꾼다. 시행 예정이 아니면 0을 돌려준다. */
    public int activateScheduled(long id, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET status = 'CURRENT', updated_at = :now, lock_version = lock_version + 1
                 WHERE id = :id AND status = 'SCHEDULED'
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /**
     * 시행 예정 버전을 초안으로 되돌린다(시행일과 승인 기록을 지운다). 시행 예정이 아니면 0을 돌려준다. 중대한 변경과 다시 동의의 표시는 시행할 때의 답이므로 함께 지운다: 다시 시행할 때 다시 묻는다.
     */
    public int revertScheduled(long id, long updatedBy, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document
                   SET status = 'DRAFT', effective_from = NULL, approved_by_name = NULL, approved_by_title = NULL,
                       approved_at = NULL, approval_ref = NULL, updated_by = :updatedBy, updated_at = :now,
                       major_change = false, reconsent_required = false, change_reason = NULL,
                       lock_version = lock_version + 1
                 WHERE id = :id AND status = 'SCHEDULED'
                """)
                .param("updatedBy", updatedBy)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 아동용 안내의 버전 하나가 맞춰 본 처리방침의 버전 번호를 적는다. 아동용 안내를 시행하거나 예약할 때 부른다. */
    public int markPrivacyChecked(long id, @Nullable Integer privacyVersion) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document SET privacy_checked_version = :privacyVersion
                 WHERE id = :id AND kind = 'CHILD_PRIVACY'
                """)
                .param("privacyVersion", privacyVersion, Types.INTEGER)
                .param("id", id)
                .update();
    }

    /** 시행 중이거나 시행 예정인 아동용 안내가 그 처리방침의 버전에 맞춰 확인됐다고 적는다. 관리자가 "확인함"을 누를 때 부른다. */
    public int markChildPrivacyChecked(int privacyVersion) {
        return jdbcClient.sql("""
                UPDATE kasl.policy_document SET privacy_checked_version = :privacyVersion
                 WHERE kind = 'CHILD_PRIVACY' AND status IN ('SCHEDULED', 'CURRENT')
                """)
                .param("privacyVersion", privacyVersion)
                .update();
    }

    /** 아동용 안내의 버전이 맞춰 본 처리방침의 버전 번호. 적힌 것이 없으면 빈 값. */
    public Optional<Integer> privacyCheckedVersion(long id) {
        return jdbcClient.sql("""
                SELECT privacy_checked_version FROM kasl.policy_document
                 WHERE id = :id AND privacy_checked_version IS NOT NULL
                """)
                .param("id", id)
                .query(Integer.class)
                .optional();
    }

    /** 초안을 지운다. 초안이 아니면 0을 돌려준다. */
    public int deleteDraft(long id) {
        return jdbcClient.sql("DELETE FROM kasl.policy_document WHERE id = :id AND status = 'DRAFT'")
                .param("id", id)
                .update();
    }

    /** 그 관리자가 마지막으로 연 내부 관리계획의 버전 번호. 연 적이 없으면 빈 값. */
    public Optional<Integer> internalPlanReadVersion(long adminId) {
        return jdbcClient.sql("SELECT version FROM kasl.internal_plan_read WHERE admin_user_id = :adminId")
                .param("adminId", adminId)
                .query(Integer.class)
                .optional();
    }

    /** 그 관리자가 내부 관리계획의 그 버전을 열었다고 적는다. 이미 더 큰 버전을 적었으면 그대로 둔다. */
    public void markInternalPlanRead(long adminId, int version, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.internal_plan_read (admin_user_id, version, read_at)
                VALUES (:adminId, :version, :now)
                ON CONFLICT (admin_user_id) DO UPDATE SET version = excluded.version, read_at = excluded.read_at
                 WHERE kasl.internal_plan_read.version < excluded.version
                """)
                .param("adminId", adminId)
                .param("version", version)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static PolicyDocument map(ResultSet result, int rowNumber) throws SQLException {
        Map<String, String> facts = new LinkedHashMap<>();
        Object stored = Json.readObject(String.valueOf(result.getString("generated_from")))
                .get(FACTS);
        if (stored instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                facts.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
        }
        String approvedByName = result.getString("approved_by_name");
        Date approvedAt = result.getDate("approved_at");
        PolicyApproval approval = approvedByName == null || approvedAt == null
                ? null
                : new PolicyApproval(approvedByName, result.getString("approved_by_title"), approvedAt.toLocalDate(),
                        result.getString("approval_ref"));
        return new PolicyDocument(result.getLong("id"), PolicyKind.valueOf(result.getString("kind")),
                result.getInt("version"), PolicyStatus.valueOf(result.getString("status")),
                instant(result.getTimestamp("effective_from")), instant(result.getTimestamp("effective_to")),
                String.valueOf(result.getString("body_html")), result.getInt("html_sanitizer_version"), facts,
                result.getBoolean("major_change"), result.getBoolean("reconsent_required"),
                result.getString("change_reason"), approval,
                longOrNull(result, "created_by"), result.getTimestamp("created_at")
                        .toInstant(),
                longOrNull(result, "updated_by"), result.getTimestamp("updated_at")
                        .toInstant(),
                result.getLong("lock_version"));
    }

    /** 쓰는 중인 관리자 계정의 수. */
    public int activeAdminCount() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.admin_user WHERE status = 'ACTIVE'")
                .query(Integer.class)
                .single();
    }

    private static @Nullable Long longOrNull(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    private static @Nullable Instant instant(@Nullable Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
