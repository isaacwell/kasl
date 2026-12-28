package dev.isaacwell.kasl.privacy.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.LanguageChoice;
import dev.isaacwell.kasl.privacy.IncidentNoticeDraft.DraftText;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** 유출 사고의 통지문({@code kasl.privacy_incident_notice_draft})의 저장소. 검사와 감사 기록은 {@code IncidentNoticeDrafts}가 한다. */
public class IncidentNoticeDraftRepository {

    /** 저장 형식이 사이트의 웹 응답 설정에 따라 달라지지 않게 고정한 변환기. */
    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final String SELECT = """
            SELECT kind, purpose, incident_kind, answers::text, texts::text, languages::text, posting_built_from, basis_notice_id,
                   version, created_at, updated_at, updated_by_name
              FROM kasl.privacy_incident_notice_draft
             WHERE incident_id = :incident
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public IncidentNoticeDraftRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 답을 저장하는 형식. */
    static String writeAnswers(IncidentNoticeAnswers answers) {
        return JSON.writeValueAsString(answers);
    }

    private static IncidentNoticeAnswers readAnswers(String json) {
        return JSON.readValue(json, IncidentNoticeAnswers.class);
    }

    /** 처리자 칸에 남길 이름. */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    /** 사고의 통지문. */
    public Optional<IncidentNoticeDraft> find(long incidentId) {
        return jdbcClient.sql(SELECT)
                .param("incident", incidentId)
                .query((result, row) -> map(result))
                .optional();
    }

    /** 통지문을 읽고 트랜잭션이 끝날 때까지 다른 요청이 고치지 못하게 잠근다. */
    public Optional<IncidentNoticeDraft> lock(long incidentId) {
        return jdbcClient.sql(SELECT + " FOR UPDATE")
                .param("incident", incidentId)
                .query((result, row) -> map(result))
                .optional();
    }

    /**
     * 통지문을 처음 넣는다.
     *
     * @return 넣은 행 수. 다른 요청이 먼저 넣었으면 0
     */
    public int insert(long incidentId, IncidentNoticeDraft draft, @Nullable Long updatedBy) {
        return write(
                """
                        INSERT INTO kasl.privacy_incident_notice_draft (incident_id, kind, purpose, incident_kind, answers, texts,
                                languages, posting_built_from, basis_notice_id, version, created_at, updated_at, updated_by,
                                updated_by_name)
                        VALUES (:incident, :kind, :purpose, :incidentKind, CAST(:answers AS jsonb), CAST(:texts AS jsonb),
                                CAST(:languages AS jsonb), :postingBuiltFrom, :basis, :version, :createdAt, :updatedAt,
                                :updatedBy, :updatedByName)
                        ON CONFLICT (incident_id) DO NOTHING
                        """,
                incidentId, draft, updatedBy);
    }

    /** 잠근 통지문을 고친다. */
    public void update(long incidentId, IncidentNoticeDraft draft, @Nullable Long updatedBy) {
        write("""
                UPDATE kasl.privacy_incident_notice_draft
                   SET kind = :kind, purpose = :purpose, incident_kind = :incidentKind,
                       answers = CAST(:answers AS jsonb),
                       texts = CAST(:texts AS jsonb), languages = CAST(:languages AS jsonb),
                       posting_built_from = :postingBuiltFrom, basis_notice_id = :basis, version = :version,
                       created_at = :createdAt, updated_at = :updatedAt, updated_by = :updatedBy,
                       updated_by_name = :updatedByName
                 WHERE incident_id = :incident
                """, incidentId, draft, updatedBy);
    }

    private int write(@CompileTimeConstant String sql, long incidentId, IncidentNoticeDraft draft,
            @Nullable Long updatedBy) {
        NoticePurpose purpose = draft.purpose();
        return jdbcClient.sql(sql)
                .param("incident", incidentId)
                .param("kind", draft.kind()
                        .name())
                .param("purpose", purpose == null ? null : purpose.name(), Types.VARCHAR)
                .param("incidentKind", draft.incidentKind()
                        .name())
                .param("answers", writeAnswers(draft.answers()))
                .param("texts", JSON.writeValueAsString(draft.texts()))
                .param("languages", JSON.writeValueAsString(draft.languages()))
                .param("postingBuiltFrom", draft.postingBuiltFrom(), Types.VARCHAR)
                .param("basis", draft.basisNoticeId(), Types.BIGINT)
                .param("version", draft.version())
                .param("createdAt", Timestamp.from(draft.createdAt()))
                .param("updatedAt", Timestamp.from(draft.updatedAt()))
                .param("updatedBy", updatedBy, Types.BIGINT)
                .param("updatedByName", draft.updatedByName())
                .update();
    }

    /** 이메일 통지로 보낸 메일의 묶음. 직접 알림과 게시에는 없다. */
    public Optional<Long> findMailBatch(long noticeId) {
        return jdbcClient.sql("""
                SELECT mail_batch_id FROM kasl.privacy_incident_notice
                 WHERE id = :id AND mail_batch_id IS NOT NULL
                """)
                .param("id", noticeId)
                .query(Long.class)
                .optional();
    }

    /** 통지 기록에 남긴 답의 사본. 다른 글로 알린 통지에는 없다. */
    public Optional<IncidentNoticeAnswers> noticeAnswers(long noticeId) {
        return jdbcClient.sql("""
                SELECT answers::text FROM kasl.privacy_incident_notice WHERE id = :id AND answers IS NOT NULL
                """)
                .param("id", noticeId)
                .query(String.class)
                .optional()
                .map(IncidentNoticeDraftRepository::readAnswers);
    }

    private static IncidentNoticeDraft map(ResultSet result) throws SQLException {
        String purpose = result.getString("purpose");
        Map<String, Map<String, DraftText>> texts = JSON.readValue(result.getString("texts"), new TypeReference<>() {
        });
        Map<String, LanguageChoice> languages = JSON.readValue(result.getString("languages"),
                new TypeReference<>() {
                });
        return new IncidentNoticeDraft(NoticeKind.valueOf(result.getString("kind")), purpose == null
                ? null
                : NoticePurpose.valueOf(purpose), IncidentKind.valueOf(result.getString("incident_kind")),
                readAnswers(result.getString("answers")), texts, languages,
                result
                        .getString("posting_built_from"),
                PrivacyRows.id(result, "basis_notice_id"), result.getLong("version"), result.getTimestamp("created_at")
                        .toInstant(),
                result.getTimestamp("updated_at")
                        .toInstant(),
                result.getString("updated_by_name"));
    }
}
