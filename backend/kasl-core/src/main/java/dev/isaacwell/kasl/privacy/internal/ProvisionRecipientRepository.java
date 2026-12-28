package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.privacy.BasisArticle;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import dev.isaacwell.kasl.privacy.ProvisionRecipient;
import dev.isaacwell.kasl.privacy.ProvisionRecipient.ConsentSource;
import dev.isaacwell.kasl.privacy.ProvisionRecipient.Delivery;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 제공받는 자 목록의 저장소 ({@code kasl.privacy_recipient}). 입력 검사와 감사 기록은 {@code ProvisionRecipients}가 한다.
 */
public class ProvisionRecipientRepository {

    private static final String COLUMNS = """
            r.id, r.revision, r.name, r.contact, r.purpose, r.items, r.recipient_retention, r.basis_article,
            r.basis_item, r.legal_basis_note, r.basis_judgement::text AS basis_judgement, r.basis_reason,
            r.consent_source, r.consent_outside_note, r.refusal_disadvantage, r.subject_type, r.delivery,
            r.delivery_reason, r.overseas, r.access_visibility, r.hidden_basis, r.started_on, r.ended_on, r.end_reason,
            (SELECT count(*) FROM kasl.privacy_provision p WHERE p.recipient_id = r.id) AS round_count,
            r.created_by_name, r.created_at, r.updated_by_name, r.updated_at, r.version
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public ProvisionRecipientRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 칸에 남길 이름({@link RecorderNames}). */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    /** 한 항목. */
    public Optional<ProvisionRecipient> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.privacy_recipient r WHERE r.id = :id")
                .param("id", id)
                .query(ProvisionRecipientRepository::map)
                .optional();
    }

    /** 목록: 쓰는 중인 것 먼저, 그 안에서 최근에 적은 것부터. */
    public List<ProvisionRecipient> list() {
        return jdbcClient.sql("SELECT " + COLUMNS
                + " FROM kasl.privacy_recipient r ORDER BY r.ended_on DESC NULLS FIRST, r.id DESC")
                .query(ProvisionRecipientRepository::map)
                .list();
    }

    /**
     * 적는다. 첫 버전(1)과 그 시작 시각을 함께 남긴다.
     *
     * @return id
     */
    public long insert(RecipientValues values, String createdByName, Instant now) {
        long id = jdbcClient.sql("""
                INSERT INTO kasl.privacy_recipient (revision, name, contact, purpose, items, recipient_retention,
                        basis_article, basis_item, legal_basis_note, basis_judgement, basis_reason, consent_source,
                        consent_outside_note, refusal_disadvantage, subject_type, delivery, delivery_reason, overseas,
                        access_visibility, hidden_basis, started_on, created_by_name, created_at)
                VALUES (1, :name, :contact, :purpose, :items, :retention, :article, :item, :note,
                        CAST(:judgement AS jsonb), :reason, :consentSource, :outsideNote, :disadvantage, :subjectType,
                        :delivery, :deliveryReason, :overseas, :visibility, :hiddenBasis, :startedOn, :byName, :now)
                RETURNING id
                """)
                .paramSource(params(values).addValue("byName", createdByName)
                        .addValue("now", Timestamp.from(now)))
                .query(Long.class)
                .single();
        insertRevision(id, 1, now);
        return id;
    }

    /**
     * 고친다. 조문·동의를 받는 곳·대상 종류는 바꾸지 않는다(검사가 막는다).
     *
     * @param revision
     *            새 버전(오르지 않았으면 그대로)
     * @return 고친 행 수(버전이 맞지 않으면 0)
     */
    public int update(long id, long version, int revision, RecipientValues values, String updatedByName,
            Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_recipient
                   SET revision = :revision, name = :name, contact = :contact, purpose = :purpose, items = :items,
                       recipient_retention = :retention, basis_item = :item, legal_basis_note = :note,
                       basis_judgement = CAST(:judgement AS jsonb), basis_reason = :reason,
                       consent_outside_note = :outsideNote, refusal_disadvantage = :disadvantage,
                       delivery = :delivery, delivery_reason = :deliveryReason, overseas = :overseas,
                       access_visibility = :visibility, hidden_basis = :hiddenBasis, started_on = :startedOn,
                       updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND ended_on IS NULL
                """)
                .paramSource(params(values).addValue("revision", revision)
                        .addValue("byName", updatedByName)
                        .addValue("now", Timestamp.from(now))
                        .addValue("id", id)
                        .addValue("version", version))
                .update();
    }

    /** 새 버전이 시작된 때를 남긴다. */
    public void insertRevision(long id, int revision, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.privacy_recipient_revision (recipient_id, revision, effective_at)
                VALUES (:id, :revision, :now)
                """)
                .param("id", id)
                .param("revision", revision)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 끝낸다.
     *
     * @return 고친 행 수(버전이 맞지 않거나 이미 끝났으면 0)
     */
    public int end(long id, long version, LocalDate endedOn, String reason, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_recipient
                   SET ended_on = :endedOn, end_reason = :reason, updated_by_name = :byName, updated_at = :now,
                       version = version + 1
                 WHERE id = :id AND version = :version AND ended_on IS NULL
                """)
                .param("endedOn", endedOn)
                .param("reason", reason)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 그 시각에 쓰던 버전. 그 전에 적은 버전이 없으면 첫 버전. */
    public int revisionAt(long id, Instant at) {
        return jdbcClient.sql("""
                SELECT coalesce(max(revision), 1) FROM kasl.privacy_recipient_revision
                 WHERE recipient_id = :id AND effective_at < :at
                """)
                .param("id", id)
                .param("at", Timestamp.from(at))
                .query(Integer.class)
                .single();
    }

    /**
     * 끝난 날이 그 날보다 앞서고 이어진 대장의 회차가 없는 항목을 지운다. 버전의 기록도 함께 지워진다.
     *
     * @return 지운 수
     */
    public int deleteEndedBefore(LocalDate cutoff) {
        return jdbcClient.sql("""
                DELETE FROM kasl.privacy_recipient r
                 WHERE r.ended_on < :cutoff
                   AND NOT EXISTS (SELECT 1 FROM kasl.privacy_provision p WHERE p.recipient_id = r.id)
                """)
                .param("cutoff", cutoff)
                .update();
    }

    private static MapSqlParameterSource params(RecipientValues values) {
        MapSqlParameterSource source = new MapSqlParameterSource();
        ConsentSource consent = values.consentSource();
        source.addValue("name", values.name());
        source.addValue("contact", values.contact(), Types.VARCHAR);
        source.addValue("purpose", values.purpose());
        source.addValue("items", values.items());
        source.addValue("retention", values.recipientRetention(), Types.VARCHAR);
        source.addValue("article", values.basisArticle()
                .name());
        source.addValue("item", values.basisItem(), Types.INTEGER);
        source.addValue("note", values.legalBasisNote(), Types.VARCHAR);
        source.addValue("judgement", values.basisJudgement()
                .isEmpty() ? null : Json.write(values.basisJudgement()), Types.VARCHAR);
        source.addValue("reason", values.basisReason());
        source.addValue("consentSource", consent == null ? null : consent.name(), Types.VARCHAR);
        source.addValue("outsideNote", values.consentOutsideNote(), Types.VARCHAR);
        source.addValue("disadvantage", values.refusalDisadvantage(), Types.VARCHAR);
        source.addValue("subjectType", values.subjectType(), Types.VARCHAR);
        source.addValue("delivery", values.delivery()
                .name());
        source.addValue("deliveryReason", values.deliveryReason());
        source.addValue("overseas", values.overseas());
        source.addValue("visibility", values.visibility()
                .name());
        source.addValue("hiddenBasis", values.hiddenBasis(), Types.VARCHAR);
        source.addValue("startedOn", values.startedOn(), Types.DATE);
        return source;
    }

    /** 판단 글(JSON 객체)을 칸 이름 → 글로 읽는다. */
    static Map<String, String> judgement(@Nullable String json) {
        Map<String, String> values = new LinkedHashMap<>();
        if (json != null) {
            Json.readObject(json)
                    .forEach((key, value) -> values.put(key, String.valueOf(value)));
        }
        return values;
    }

    private static ProvisionRecipient map(ResultSet result, int row) throws SQLException {
        int item = result.getInt("basis_item");
        Integer basisItem = result.wasNull() ? null : item;
        String consent = result.getString("consent_source");
        return new ProvisionRecipient(result.getLong("id"), result.getInt("revision"), result.getString("name"),
                result.getString("contact"), result.getString("purpose"), result.getString("items"),
                result.getString("recipient_retention"), BasisArticle.valueOf(result.getString("basis_article")),
                basisItem, result.getString("legal_basis_note"), judgement(result.getString("basis_judgement")),
                result.getString("basis_reason"), consent == null ? null : ConsentSource.valueOf(consent),
                result.getString("consent_outside_note"), result.getString("refusal_disadvantage"),
                result.getString("subject_type"), Delivery.valueOf(result.getString("delivery")),
                result.getString("delivery_reason"), result.getBoolean("overseas"),
                Visibility.valueOf(result.getString("access_visibility")), result.getString("hidden_basis"),
                result.getObject("started_on", LocalDate.class), PrivacyRows.date(result, "ended_on"),
                result.getString("end_reason"), result.getInt("round_count"), result.getString("created_by_name"),
                result.getTimestamp("created_at")
                        .toInstant(),
                result.getString("updated_by_name"), PrivacyRows.instant(result, "updated_at"),
                result.getLong("version"));
    }

    /**
     * 검사를 마친 값. 칸은 {@link ProvisionRecipient}와 같다.
     *
     * @param name
     *            제공받는 자
     * @param contact
     *            연락처
     * @param purpose
     *            목적
     * @param items
     *            항목
     * @param recipientRetention
     *            보유·이용 기간
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     * @param legalBasisNote
     *            근거 조문(다른 법률)
     * @param basisJudgement
     *            판단 글
     * @param basisReason
     *            근거를 고른 사유
     * @param consentSource
     *            동의를 받는 곳
     * @param consentOutsideNote
     *            동의서가 있는 곳
     * @param refusalDisadvantage
     *            거부에 따른 불이익
     * @param subjectType
     *            대상 종류
     * @param delivery
     *            제공 방식
     * @param deliveryReason
     *            제공 방식의 사유
     * @param overseas
     *            국외 제공
     * @param visibility
     *            본인 열람에서 보일지
     * @param hiddenBasis
     *            숨기는 근거
     * @param startedOn
     *            시작일
     */
    public record RecipientValues(String name, @Nullable String contact, String purpose, String items,
            @Nullable String recipientRetention, BasisArticle basisArticle, @Nullable Integer basisItem,
            @Nullable String legalBasisNote, Map<String, String> basisJudgement, String basisReason,
            @Nullable ConsentSource consentSource, @Nullable String consentOutsideNote,
            @Nullable String refusalDisadvantage, @Nullable String subjectType, Delivery delivery,
            String deliveryReason, boolean overseas, Visibility visibility, @Nullable String hiddenBasis,
            LocalDate startedOn) {
    }
}
