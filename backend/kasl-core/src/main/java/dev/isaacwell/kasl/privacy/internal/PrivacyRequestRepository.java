package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.privacy.OnlinePrivacyRequests;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.privacy.PrivacyRequest;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Channel;
import dev.isaacwell.kasl.privacy.PrivacyRequest.ContactChannel;
import dev.isaacwell.kasl.privacy.PrivacyRequest.ContentEntry;
import dev.isaacwell.kasl.privacy.PrivacyRequest.ContentResult;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Kind;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Outcome;
import dev.isaacwell.kasl.privacy.PrivacyRequest.RefusalBasis;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Relation;
import dev.isaacwell.kasl.privacy.PrivacyRequest.RepresentativeProof;
import dev.isaacwell.kasl.privacy.PrivacyRequest.UnverifiedReason;
import dev.isaacwell.kasl.privacy.PrivacyRequest.UnverifiedRecord;
import dev.isaacwell.kasl.privacy.PrivacyRequest.VerificationRequest;
import dev.isaacwell.kasl.privacy.PrivacyRequest.WithdrawnChoice;
import dev.isaacwell.kasl.privacy.PrivacyRequest.WithdrawnRecord;
import dev.isaacwell.kasl.privacy.PrivacyRequests.RecipientCheck;
import dev.isaacwell.kasl.privacy.PrivacyRequests.RecipientCheckRecord;
import dev.isaacwell.kasl.privacy.PrivacyRequests.UnlistedCheck;
import dev.isaacwell.kasl.privacy.PrivacyRequests.UnlistedCheckRecord;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 정보주체 요구의 저장소 ({@code kasl.privacy_request}). 입력 검사와 감사 기록은 {@code PrivacyRequests}가 한다.
 */
public class PrivacyRequestRepository {

    private static final String COLUMNS = """
            id, received_on, channel, kinds, requester_relation, request_detail,
            identity_check, representative_proof, representative_proof_note, subject_ref, requester_name,
            requester_contact, hold_id, due_on, deferred_reason,
            deferred_notified_on, outcome, refusal_basis, refusal_note, objection_method, action_note, notified_on,
            notice_method, closed_at, created_by_name, created_at, updated_by_name, updated_at, version,
            unverified_reason, verification_requests::text AS verification_requests,
            EXISTS (SELECT 1 FROM kasl.privacy_request_withdrawn w WHERE w.request_id = privacy_request.id)
            AS withdrawn,
            (SELECT w.choice FROM kasl.privacy_request_withdrawn w WHERE w.request_id = privacy_request.id)
            AS withdrawn_choice,
            (SELECT w.reason FROM kasl.privacy_request_withdrawn w WHERE w.request_id = privacy_request.id)
            AS withdrawn_reason
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public PrivacyRequestRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 칸에 남길 이름({@link RecorderNames}). */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    // ---- 조회 ----

    /** 요구 하나. 탈퇴 회원 글의 요구이면 지정한 글까지 읽는다(목록은 읽지 않는다). */
    public Optional<PrivacyRequest> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.privacy_request WHERE id = :id")
                .param("id", id)
                .query(PrivacyRequestRepository::map)
                .optional()
                .map(this::withContents);
    }

    private PrivacyRequest withContents(PrivacyRequest request) {
        WithdrawnRecord withdrawn = request.withdrawn();
        if (withdrawn == null) {
            return request;
        }
        List<ContentEntry> contents = jdbcClient.sql("""
                SELECT content_type, content_id, result FROM kasl.privacy_request_content
                 WHERE request_id = :id ORDER BY id
                """)
                .param("id", request.id())
                .query((result, row) -> new ContentEntry(result.getString(1), result.getLong(2), ContentResult.valueOf(
                        result.getString(3))))
                .list();
        return new PrivacyRequest(request.id(), request.receivedOn(), request.channel(), request.kinds(), request
                .relation(), request.requestDetail(), request.identityCheck(), request.representativeProof(),
                request.representativeProofNote(), request.subjectRef(), request.requesterName(),
                request.requesterContact(), request.holdId(), request.dueOn(), request.deferredReason(), request
                        .deferredNotifiedOn(),
                request.outcome(), request.refusalBasis(), request.refusalNote(), request.objectionMethod(), request
                        .actionNote(),
                request.notifiedOn(), request.noticeMethod(), request.closedAt(), request.createdByName(), request
                        .createdAt(),
                request.updatedByName(), request.updatedAt(), request.version(), new WithdrawnRecord(withdrawn
                        .choice(), withdrawn.reason(), contents),
                request.unverified());
    }

    /** 목록(받은 날 최근 것부터). {@code open}이 참이면 열린 것만, 거짓이면 종결한 것만, {@code null}이면 모두. */
    public List<PrivacyRequest> list(@Nullable Boolean open, long offset, int limit) {
        SqlFragment where = where(open);
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_request
                %s
                 ORDER BY received_on DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS, where.sql()))
                .param("limit", limit)
                .param("offset", offset)
                .query(PrivacyRequestRepository::map)
                .list();
    }

    /** 그때부터 받아 적은 요구의 수(대시보드의 "이번 주"). */
    public long countCreatedSince(Instant since) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.privacy_request WHERE created_at >= :since")
                .param("since", Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    /** 목록의 전체 수. */
    public long count(@Nullable Boolean open) {
        SqlFragment where = where(open);
        return jdbcClient.sql("SELECT count(*) FROM kasl.privacy_request" + where.sql())
                .query(Long.class)
                .single();
    }

    private static SqlFragment where(@Nullable Boolean open) {
        if (open == null) {
            return SqlFragment.empty();
        }
        return open ? SqlFragment.of(" WHERE closed_at IS NULL") : SqlFragment.of(" WHERE closed_at IS NOT NULL");
    }

    /** 그 정보주체의 요구(최근 것부터 50개). */
    public List<PrivacyRequest> ofSubject(String subjectRef) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM kasl.privacy_request
                         WHERE subject_ref = :ref
                            OR EXISTS (SELECT 1 FROM kasl.privacy_request_subject s
                                        WHERE s.request_id = privacy_request.id AND s.subject_type || ':' || s.subject_id = :ref)
                         ORDER BY received_on DESC, id DESC
                         LIMIT 50
                        """
                        .formatted(COLUMNS))
                .param("ref", subjectRef)
                .query(PrivacyRequestRepository::map)
                .list();
    }

    /** 그 보류들에 이어진 요구(받은 날 순서). 목록이 비어 있으면 부르지 않는다. */
    public List<PrivacyRequest> ofHolds(List<Long> holdIds) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_request
                 WHERE hold_id IN (:ids)
                 ORDER BY received_on, id
                """.formatted(COLUMNS))
                .param("ids", holdIds)
                .query(PrivacyRequestRepository::map)
                .list();
    }

    /** 그 회원들의 요구: 요구의 정보주체가 그 회원이거나 그 회원의 기록을 이었다. 목록이 비어 있으면 부르지 않는다. */
    public List<PrivacyRequest> ofMembers(Collection<Long> memberIds, String memberType) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_request
                 WHERE subject_ref IN (:refs)
                    OR EXISTS (SELECT 1 FROM kasl.privacy_request_subject s
                                WHERE s.request_id = privacy_request.id AND s.subject_type = :type
                                  AND s.subject_id IN (:ids))
                 ORDER BY received_on, id
                """.formatted(COLUMNS))
                .param("refs", memberIds.stream()
                        .map(id -> memberType + ":" + id)
                        .toList())
                .param("type", memberType)
                .param("ids", List.copyOf(memberIds))
                .query(PrivacyRequestRepository::map)
                .list();
    }

    // ---- 적기 ----

    /** 요구를 적는다. */
    public long insert(RequestValues values, LocalDate dueOn, @Nullable Long holdId, @Nullable Long createdBy,
            String createdByName, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.privacy_request (received_on, channel, kinds, requester_relation, request_detail,
                        identity_check, representative_proof, representative_proof_note, subject_ref,
                        requester_name, requester_contact, requester_key, hold_id, due_on, action_note, created_by,
                        created_by_name, created_at)
                VALUES (:receivedOn, :channel, CAST(:kinds AS text[]), :relation, :detail, :identity, :proof,
                        :proofNote, :subject, :name, :contact, :key, :holdId, :dueOn, :action, :by, :byName, :now)
                RETURNING id
                """)
                .param("receivedOn", values.receivedOn())
                .param("channel", values.channel()
                        .name())
                .param("kinds", arrayLiteral(values.kinds()))
                .param("relation", values.relation()
                        .name())
                .param("detail", values.detail())
                .param("identity", values.identityCheck(), Types.VARCHAR)
                .param("proof", values.representativeProof() == null
                        ? null
                        : values.representativeProof()
                                .name(),
                        Types.VARCHAR)
                .param("proofNote", values.representativeProofNote(), Types.VARCHAR)
                .param("subject", values.subjectRef(), Types.VARCHAR)
                .param("name", values.name(), Types.VARCHAR)
                .param("contact", values.contact(), Types.VARCHAR)
                .param("key", values.requesterKey(), Types.VARCHAR)
                .param("holdId", holdId, Types.BIGINT)
                .param("dueOn", dueOn)
                .param("action", values.actionNote(), Types.VARCHAR)
                .param("by", createdBy, Types.BIGINT)
                .param("byName", createdByName)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /**
     * 종결 전의 요구를 고친다.
     *
     * @return 고친 행 수(버전이 맞지 않거나 종결했으면 0)
     */
    public int update(long id, long version, RequestValues values, LocalDate dueOn, String updatedByName,
            Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_request
                   SET received_on = :receivedOn, channel = :channel, kinds = CAST(:kinds AS text[]),
                       requester_relation = :relation, request_detail = :detail, identity_check = :identity,
                       representative_proof = :proof, representative_proof_note = :proofNote,
                       subject_ref = :subject, requester_name = :name,
                       requester_contact = :contact, requester_key = coalesce(:key, requester_key), due_on = :dueOn,
                       action_note = :action, updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND closed_at IS NULL
                """)
                .param("receivedOn", values.receivedOn())
                .param("channel", values.channel()
                        .name())
                .param("kinds", arrayLiteral(values.kinds()))
                .param("relation", values.relation()
                        .name())
                .param("detail", values.detail())
                .param("identity", values.identityCheck(), Types.VARCHAR)
                .param("proof", values.representativeProof() == null
                        ? null
                        : values.representativeProof()
                                .name(),
                        Types.VARCHAR)
                .param("proofNote", values.representativeProofNote(), Types.VARCHAR)
                .param("subject", values.subjectRef(), Types.VARCHAR)
                .param("name", values.name(), Types.VARCHAR)
                .param("contact", values.contact(), Types.VARCHAR)
                .param("key", values.requesterKey(), Types.VARCHAR)
                .param("dueOn", dueOn)
                .param("action", values.actionNote(), Types.VARCHAR)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 열람 연기를 적는다.
     *
     * @return 고친 행 수
     */
    public int defer(long id, long version, String reason, LocalDate notifiedOn, String objectionMethod,
            String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_request
                   SET deferred_reason = :reason, deferred_notified_on = :notifiedOn, objection_method = :objection,
                       updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND closed_at IS NULL
                """)
                .param("reason", reason)
                .param("notifiedOn", notifiedOn)
                .param("objection", objectionMethod)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 결정을 적는다. 다시 정하면서 비운 처리 메모는 비운 대로 적는다. 본인 확인 방법은 결과가 "거둬들임"일 때만 비어 있을 수 있다.
     *
     * @return 고친 행 수
     */
    public int decide(long id, long version, @Nullable String identityCheck, @Nullable RepresentativeProof proof,
            @Nullable String proofNote, Outcome outcome, @Nullable RefusalBasis refusalBasis,
            @Nullable String refusalNote, @Nullable String objectionMethod,
            @Nullable String actionNote, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_request
                   SET identity_check = :identity, representative_proof = :proof,
                       representative_proof_note = :proofNote, outcome = :outcome, refusal_basis = :basis,
                       refusal_note = :note, objection_method = :objection,
                       action_note = :action, updated_by_name = :byName, updated_at = :now,
                       version = version + 1
                 WHERE id = :id AND version = :version AND closed_at IS NULL
                """)
                .param("identity", identityCheck, Types.VARCHAR)
                .param("proof", proof == null ? null : proof.name(), Types.VARCHAR)
                .param("proofNote", proofNote, Types.VARCHAR)
                .param("outcome", outcome.name())
                .param("basis", refusalBasis == null ? null : refusalBasis.name(), Types.VARCHAR)
                .param("note", refusalNote, Types.VARCHAR)
                .param("objection", objectionMethod, Types.VARCHAR)
                .param("action", actionNote, Types.VARCHAR)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 결과를 알린 날과 방법을 적어 종결한다.
     *
     * @return 고친 행 수
     */
    public int close(long id, long version, LocalDate notifiedOn, String method, String updatedByName,
            Instant now) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.privacy_request
                           SET notified_on = :notifiedOn, notice_method = :method, closed_at = :now,
                               requester_name = NULL, requester_contact = NULL, updated_by_name = :byName, updated_at = :now, version = version + 1
                         WHERE id = :id AND version = :version AND closed_at IS NULL
                        """)
                .param("notifiedOn", notifiedOn)
                .param("method", method)
                .param("now", Timestamp.from(now))
                .param("byName", updatedByName)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 본인(대리인) 확인이 되지 않아 처리하지 못한 것으로 정하고, 결과를 알린 날과 방법을 적어 한 번에 종결한다. 결과를 정하지 않은 열린 요구만 고친다. 이름·연락처 원문을 비운다.
     *
     * @return 고친 행 수
     */
    public int closeUnverified(long id, long version, UnverifiedRecord record, String objectionMethod,
            String closingNote, LocalDate notifiedOn, String noticeMethod, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_request
                   SET outcome = 'UNVERIFIED', unverified_reason = :reason,
                       verification_requests = CAST(:requests AS jsonb), refusal_basis = NULL, refusal_note = NULL,
                       objection_method = :objection, action_note = :note, notified_on = :notifiedOn,
                       notice_method = :method, closed_at = :now, requester_name = NULL, requester_contact = NULL,
                       updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND closed_at IS NULL AND outcome IS NULL
                """)
                .param("reason", record.reason()
                        .name())
                .param("requests", verificationJson(record.requests()))
                .param("objection", objectionMethod)
                .param("note", closingNote)
                .param("notifiedOn", notifiedOn)
                .param("method", noticeMethod)
                .param("now", Timestamp.from(now))
                .param("byName", updatedByName)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 보류 화면의 열람 요구로 있던 요구를 고친다(답한 날을 비우면 다시 연다). */
    public void updateForHold(long id, long holdId, LocalDate receivedOn, LocalDate dueOn, Channel channel,
            @Nullable String note, @Nullable LocalDate answeredOn, @Nullable String noticeMethod,
            @Nullable Instant closedAt, String updatedByName, Instant now) {
        jdbcClient
                .sql("""
                        UPDATE kasl.privacy_request
                           SET hold_id = :holdId, received_on = :receivedOn, due_on = :dueOn, channel = :channel,
                               request_detail = :note, notified_on = :answeredOn, notice_method = :method, closed_at = :closedAt,
                               updated_by_name = :byName, updated_at = :now, version = version + 1
                         WHERE id = :id
                        """)
                .param("holdId", holdId)
                .param("receivedOn", receivedOn)
                .param("dueOn", dueOn)
                .param("channel", channel.name())
                .param("note", note, Types.VARCHAR)
                .param("answeredOn", answeredOn, Types.DATE)
                .param("method", noticeMethod, Types.VARCHAR)
                .param("closedAt", PrivacyRows.timestamp(closedAt), Types.TIMESTAMP)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 보류 화면의 열람 요구로 새 요구(본인의 열람)를 적는다. */
    public long insertForHold(long holdId, @Nullable String subjectRef, LocalDate receivedOn, LocalDate dueOn,
            Channel channel, @Nullable String note, @Nullable LocalDate answeredOn, @Nullable String noticeMethod,
            @Nullable Instant closedAt, @Nullable Long createdBy, String createdByName, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.privacy_request (received_on, channel, kinds, requester_relation, request_detail,
                        subject_ref, hold_id, due_on, notified_on, notice_method, closed_at, created_by,
                        created_by_name, created_at)
                VALUES (:receivedOn, :channel, ARRAY['ACCESS']::text[], 'SELF', :note, :subject, :holdId, :dueOn,
                        :answeredOn, :method, :closedAt, :by, :byName, :now)
                RETURNING id
                """)
                .param("receivedOn", receivedOn)
                .param("channel", channel.name())
                .param("note", note, Types.VARCHAR)
                .param("subject", subjectRef, Types.VARCHAR)
                .param("holdId", holdId)
                .param("dueOn", dueOn)
                .param("answeredOn", answeredOn, Types.DATE)
                .param("method", noticeMethod, Types.VARCHAR)
                .param("closedAt", PrivacyRows.timestamp(closedAt), Types.TIMESTAMP)
                .param("by", createdBy, Types.BIGINT)
                .param("byName", createdByName)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    // ---- 정보주체 기록과 원본 명단 확인 ----

    /** 요구의 정보주체 기록(참조, 종류와 id 순서). */
    public List<String> subjectRefs(long requestId) {
        return jdbcClient.sql("""
                SELECT subject_type || ':' || subject_id FROM kasl.privacy_request_subject
                 WHERE request_id = :id ORDER BY subject_type, subject_id
                """)
                .param("id", requestId)
                .query((result, row) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 요구의 정보주체 기록을 바꾼다. */
    public void replaceSubjects(long requestId, List<String> refs) {
        jdbcClient.sql("DELETE FROM kasl.privacy_request_subject WHERE request_id = :id")
                .param("id", requestId)
                .update();
        for (String ref : refs) {
            int colon = ref.lastIndexOf(':');
            jdbcClient.sql("""
                    INSERT INTO kasl.privacy_request_subject (request_id, subject_type, subject_id)
                    VALUES (:id, :type, :subject) ON CONFLICT DO NOTHING
                    """)
                    .param("id", requestId)
                    .param("type", ref.substring(0, colon))
                    .param("subject", Long.parseLong(ref.substring(colon + 1)))
                    .update();
        }
    }

    /** 결정 때 적은 원본 명단 확인 결과(대장 행 순서). */
    public List<UnlistedCheckRecord> unlistedChecks(long requestId) {
        return jdbcClient.sql("""
                SELECT provision_id, recipient_org, included, checked_at, checked_by_name
                  FROM kasl.privacy_request_unlisted_check WHERE request_id = :id ORDER BY provision_id
                """)
                .param("id", requestId)
                .query((result, row) -> new UnlistedCheckRecord(result.getLong(1), String.valueOf(result.getString(2)),
                        result.getBoolean(3), result.getTimestamp(4)
                                .toInstant(),
                        String.valueOf(result.getString(5))))
                .list();
    }

    /** 원본 명단 확인 결과를 바꾼다(결정을 다시 적으면 새 결과로). */
    public void replaceUnlistedChecks(long requestId, List<UnlistedCheck> checks, String checkedByName,
            Instant now) {
        jdbcClient.sql("DELETE FROM kasl.privacy_request_unlisted_check WHERE request_id = :id")
                .param("id", requestId)
                .update();
        for (UnlistedCheck check : checks) {
            jdbcClient.sql("""
                    INSERT INTO kasl.privacy_request_unlisted_check (request_id, provision_id, recipient_org, included,
                            checked_at, checked_by_name)
                    VALUES (:id, :provision, :recipient, :included, :now, :by)
                    """)
                    .param("id", requestId)
                    .param("provision", check.provisionId())
                    .param("recipient", String.valueOf(check.recipientOrg()))
                    .param("included", Boolean.TRUE.equals(check.included()))
                    .param("now", Timestamp.from(now))
                    .param("by", checkedByName)
                    .update();
        }
    }

    /** 결정 때 적은 계속 제공 목록 항목의 원본 확인 결과(목록 항목 순서). */
    public List<RecipientCheckRecord> recipientChecks(long requestId) {
        return jdbcClient.sql("""
                SELECT recipient_id, recipient_name, included, checked_at, checked_by_name
                  FROM kasl.privacy_request_recipient_check WHERE request_id = :id ORDER BY recipient_id
                """)
                .param("id", requestId)
                .query((result, row) -> new RecipientCheckRecord(result.getLong(1), String.valueOf(result.getString(
                        2)), result.getBoolean(3), result.getTimestamp(4)
                                .toInstant(),
                        String.valueOf(result.getString(5))))
                .list();
    }

    /** 계속 제공 목록 항목의 원본 확인 결과를 바꾼다. */
    public void replaceRecipientChecks(long requestId, List<RecipientCheck> checks, String checkedByName,
            Instant now) {
        jdbcClient.sql("DELETE FROM kasl.privacy_request_recipient_check WHERE request_id = :id")
                .param("id", requestId)
                .update();
        for (RecipientCheck check : checks) {
            jdbcClient.sql("""
                    INSERT INTO kasl.privacy_request_recipient_check (request_id, recipient_id, recipient_name,
                            included, checked_at, checked_by_name)
                    VALUES (:id, :recipient, :name, :included, :now, :by)
                    """)
                    .param("id", requestId)
                    .param("recipient", check.recipientId())
                    .param("name", String.valueOf(check.recipientName()))
                    .param("included", Boolean.TRUE.equals(check.included()))
                    .param("now", Timestamp.from(now))
                    .param("by", checkedByName)
                    .update();
        }
    }

    // ---- 탈퇴 회원이 남긴 글 ----

    /**
     * 요구를 탈퇴 회원 글의 요구로 표시하거나 표시를 거둔다(결정 전에만 부른다).
     */
    public void markWithdrawn(long id, boolean withdrawn) {
        if (withdrawn) {
            jdbcClient
                    .sql("INSERT INTO kasl.privacy_request_withdrawn (request_id) VALUES (:id) ON CONFLICT DO NOTHING")
                    .param("id", id)
                    .update();
        } else {
            jdbcClient.sql("DELETE FROM kasl.privacy_request_withdrawn WHERE request_id = :id AND choice IS NULL")
                    .param("id", id)
                    .update();
        }
    }

    /** 관리자가 고른 처리와 까닭을 적는다. */
    public void decideWithdrawn(long id, WithdrawnChoice choice, String reason, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.privacy_request_withdrawn SET choice = :choice, reason = :reason, decided_at = :now
                 WHERE request_id = :id AND choice IS NULL
                """)
                .param("choice", choice.name())
                .param("reason", reason)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 지정한 글 하나와 그 결과를 적는다. */
    public void insertContent(long id, String type, long contentId, ContentResult result) {
        jdbcClient.sql("""
                INSERT INTO kasl.privacy_request_content (request_id, content_type, content_id, result)
                VALUES (:id, :type, :contentId, :result)
                """)
                .param("id", id)
                .param("type", type)
                .param("contentId", contentId)
                .param("result", result.name())
                .update();
    }

    // ---- 점검 알림 ----

    /**
     * 열린 요구의 기한 요약.
     *
     * @param today
     *            오늘
     * @param soon
     *            "다가왔다"의 끝 날
     * @param longOpenBefore
     *            이 날보다 앞서 받았으면 오래 열린 것
     */
    public DueCounts dueCounts(LocalDate today, LocalDate soon, LocalDate longOpenBefore) {
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE due_on < :today AND deferred_reason IS NULL),
                       count(*) FILTER (WHERE due_on >= :today AND due_on <= :soon AND deferred_reason IS NULL),
                       min(due_on) FILTER (WHERE due_on <= :soon AND deferred_reason IS NULL),
                       count(*) FILTER (WHERE received_on < :longOpen)
                  FROM kasl.privacy_request WHERE closed_at IS NULL
                """)
                .param("today", today)
                .param("soon", soon)
                .param("longOpen", longOpenBefore)
                .query((result, row) -> new DueCounts(result.getInt(2), result.getInt(1), result.getObject(3,
                        LocalDate.class), result.getInt(4)))
                .single();
    }

    /** 기한이 다가왔거나 지난 열린 요구(연기한 것은 뺀다). 지금 보류가 묶는지는 저장된 값으로 셀 수 없어 행을 읽는다. */
    public List<PrivacyRequest> dueRows(LocalDate soon) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_request
                 WHERE closed_at IS NULL AND deferred_reason IS NULL AND due_on <= :soon
                 ORDER BY id
                """.formatted(COLUMNS))
                .param("soon", soon)
                .query(PrivacyRequestRepository::map)
                .list();
    }

    /**
     * 열린 요구의 기한마다의 수.
     *
     * @param soon
     *            기한이 다가온 수
     * @param overdue
     *            기한이 지난 수
     * @param earliest
     *            가장 이른 기한
     * @param longOpen
     *            오래 열린 수
     */
    public record DueCounts(int soon, int overdue, @Nullable LocalDate earliest, int longOpen) {
    }

    /** 요구마다 이어진 회원(요구 id → 회원 id). 요구의 회원은 많아야 하나다. 목록이 비어 있으면 부르지 않는다. */
    public Map<Long, Long> linkedMembers(Collection<Long> requestIds, String memberType) {
        Map<Long, Long> members = new HashMap<>();
        jdbcClient.sql("""
                SELECT request_id, subject_id FROM kasl.privacy_request_subject
                 WHERE request_id IN (:ids) AND subject_type = :type
                """)
                .param("ids", List.copyOf(requestIds))
                .param("type", memberType)
                .query(result -> {
                    members.put(result.getLong(1), result.getLong(2));
                });
        return members;
    }

    /**
     * 홈페이지로 받고 본인 확인·결정 전인 열린 요구의 수와 가장 이른 기한.
     */
    public OnlinePrivacyRequests onlineNew() {
        return jdbcClient.sql("""
                SELECT count(*), min(due_on) FROM kasl.privacy_request
                 WHERE channel = 'ONLINE' AND identity_check IS NULL AND outcome IS NULL AND closed_at IS NULL
                """)
                .query((result, row) -> new OnlinePrivacyRequests(result.getInt(1),
                        result.getObject(2, LocalDate.class)))
                .single();
    }

    /** 홈페이지로 받고 본인 확인·결정 전인 열린 요구 가운데 가장 늦게 받은 것의 시각. 없으면 {@code null}. */
    public @Nullable Instant latestOnlineNew() {
        return jdbcClient.sql("""
                SELECT max(created_at) FROM kasl.privacy_request
                 WHERE channel = 'ONLINE' AND identity_check IS NULL AND outcome IS NULL AND closed_at IS NULL
                """)
                .query((result, row) -> Optional.ofNullable(result.getTimestamp(1))
                        .map(Timestamp::toInstant))
                .single()
                .orElse(null);
    }

    // ---- 파기 ----

    /** 종결 시각이 그 시각보다 앞선 요구(id 순서). */
    public List<HoldLinkedRow> closedBefore(Instant cutoff) {
        return jdbcClient.sql("SELECT id, hold_id FROM kasl.privacy_request WHERE closed_at < :cutoff ORDER BY id")
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, row) -> new HoldLinkedRow(result.getLong(1), PrivacyRows.id(result, "hold_id")))
                .list();
    }

    /**
     * 요구를 지운다. 목록이 비어 있으면 부르지 않는다.
     *
     * @return 지운 수
     */
    public long delete(List<Long> ids) {
        return jdbcClient.sql("DELETE FROM kasl.privacy_request WHERE id IN (:ids)")
                .param("ids", ids)
                .update();
    }

    /**
     * "요구가 아님"으로 지운다. 종결 전이고 버전이 맞을 때만.
     *
     * @return 지운 수(0이면 버전이 맞지 않거나 이미 없다)
     */
    public int deleteDismissed(long id, long version) {
        return jdbcClient.sql("""
                DELETE FROM kasl.privacy_request
                 WHERE id = :id AND version = :version AND closed_at IS NULL AND channel = 'ONLINE'
                """)
                .param("id", id)
                .param("version", version)
                .update();
    }

    // ---- 도우미 ----

    private static String arrayLiteral(List<? extends Enum<?>> values) {
        return "{" + String.join(",", values.stream()
                .map(Enum::name)
                .toList()) + "}";
    }

    private static PrivacyRequest map(ResultSet result, int row) throws SQLException {
        Array kindsArray = result.getArray("kinds");
        List<Kind> kinds = new ArrayList<>();
        for (Object kind : Arrays.asList((Object[]) kindsArray.getArray())) {
            kinds.add(Kind.valueOf(String.valueOf(kind)));
        }
        String outcome = result.getString("outcome");
        String basis = result.getString("refusal_basis");
        String proof = result.getString("representative_proof");
        return new PrivacyRequest(result.getLong("id"), result.getObject("received_on", LocalDate.class), Channel
                .valueOf(result.getString("channel")), kinds,
                Relation.valueOf(result.getString(
                        "requester_relation")),
                result.getString("request_detail"), result.getString(
                        "identity_check"),
                proof == null
                        ? null
                        : RepresentativeProof.valueOf(proof),
                result.getString("representative_proof_note"),
                result.getString("subject_ref"), result.getString(
                        "requester_name"),
                result.getString("requester_contact"), PrivacyRows.id(
                        result, "hold_id"),
                result.getObject("due_on", LocalDate.class), result
                        .getString("deferred_reason"),
                PrivacyRows.date(result,
                        "deferred_notified_on"),
                outcome == null
                        ? null
                        : Outcome.valueOf(outcome),
                basis == null
                        ? null
                        : RefusalBasis.valueOf(basis),
                result.getString("refusal_note"), result.getString("objection_method"), result.getString(
                        "action_note"),
                PrivacyRows.date(result, "notified_on"), result.getString("notice_method"),
                PrivacyRows.instant(result, "closed_at"), result.getString("created_by_name"), result.getTimestamp(
                        "created_at")
                        .toInstant(),
                result.getString("updated_by_name"), PrivacyRows.instant(result,
                        "updated_at"),
                result.getLong("version"), withdrawn(result), unverified(result));
    }

    private static @Nullable UnverifiedRecord unverified(ResultSet result) throws SQLException {
        String reason = result.getString("unverified_reason");
        String requests = result.getString("verification_requests");
        if (reason == null || requests == null) {
            return null;
        }
        List<VerificationRequest> items = new ArrayList<>();
        if (Json.read(requests) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    items.add(new VerificationRequest(LocalDate.parse(String.valueOf(map.get("requestedOn"))),
                            ContactChannel.valueOf(String.valueOf(map.get("channel"))), String.valueOf(map.get(
                                    "method"))));
                }
            }
        }
        return new UnverifiedRecord(UnverifiedReason.valueOf(reason), items);
    }

    private static String verificationJson(List<VerificationRequest> requests) {
        List<Map<String, String>> items = new ArrayList<>();
        for (VerificationRequest request : requests) {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("requestedOn", request.requestedOn()
                    .toString());
            item.put("channel", request.channel()
                    .name());
            item.put("method", request.method());
            items.add(item);
        }
        return Json.write(items);
    }

    private static @Nullable WithdrawnRecord withdrawn(ResultSet result) throws SQLException {
        if (!result.getBoolean("withdrawn")) {
            return null;
        }
        String choice = result.getString("withdrawn_choice");
        return new WithdrawnRecord(choice == null ? null : WithdrawnChoice.valueOf(choice), result.getString(
                "withdrawn_reason"), List.of());
    }

    /**
     * 접수·고치기에서 검사를 마친 값.
     *
     * @param receivedOn
     *            받은 날
     * @param channel
     *            받은 경로
     * @param kinds
     *            요구 종류(겹치지 않음)
     * @param relation
     *            요구한 사람
     * @param detail
     *            무엇을 요구했는지
     * @param identityCheck
     *            본인·대리인을 확인한 방법
     * @param representativeProof
     *            대리권을 확인한 서류의 종류
     * @param representativeProofNote
     *            그 서류가 "그 밖"이면 그 방법
     * @param subjectRef
     *            정보주체의 참조(회원이면)
     * @param name
     *            결과를 알릴 이름
     * @param contact
     *            결과를 알릴 연락처
     * @param requesterKey
     *            요구한 사람의 키 있는 해시
     * @param actionNote
     *            한 조치
     */
    public record RequestValues(LocalDate receivedOn, Channel channel, List<Kind> kinds, Relation relation,
            String detail, @Nullable String identityCheck, @Nullable RepresentativeProof representativeProof,
            @Nullable String representativeProofNote, @Nullable String subjectRef, @Nullable String name,
            @Nullable String contact, @Nullable String requesterKey, @Nullable String actionNote) {
    }
}
