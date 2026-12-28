package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.LocaleCount;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.RecipientRule;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.NoticePeople;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.PrivacyInputs;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 메일 통지 경로 ({@code member-mail}, 개인정보 보호법 제34조). 최고관리자가 코어의 유출 사고를 열고, 이 경로로 대상 회원을 골라 통지를 보낸다. 메일은 코어의 발송 대기에 들어가
 * 다시 시도된다. 받은 회원은 {@code kasl.member_incident_recipient}와 감사 로그의 정보주체 참조로 남는다(회원이 탈퇴해도 "그 회원에게 알렸다"를 확인할 수 있다).
 */
public class MemberIncidentChannel implements IncidentNoticeChannel {

    /** 경로 이름. */
    public static final String KEY = "member-mail";

    /** 보내기 API의 주소 끝. */
    public static final String PATH = "member-notices";

    private static final int MAX_MEMBER_IDS = 1000;

    private final JdbcClient jdbcClient;

    private final PrivacyIncidents incidents;

    private final IncidentNoticeDrafts drafts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final MessageSource messages;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param incidents
     *            유출 사고
     * @param drafts
     *            통지문
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param messages
     *            대상 이름의 문구
     */
    public MemberIncidentChannel(JdbcClient jdbcClient, PrivacyIncidents incidents, IncidentNoticeDrafts drafts,
            AuditLog auditLog, TransactionTemplate transaction, MessageSource messages) {
        this.jdbcClient = jdbcClient;
        this.incidents = incidents;
        this.drafts = drafts;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.messages = messages;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String labelKey() {
        return "kasl.member.privacy-channel.member-mail";
    }

    @Override
    public PrivacyIncident.Group group() {
        return PrivacyIncident.Group.MEMBERS;
    }

    @Override
    public String path() {
        return PATH;
    }

    /** 받은 회원의 행은 탈퇴하면 함께 지워지므로, 남은 행이 지금 알릴 수 있는 회원이다. */
    @Override
    public int awaitingResult(List<Long> possibilityNotices, List<Long> resultNotices) {
        // 결과 통지가 없으면 빈 목록 대신 아무 통지도 가리키지 않는 값으로 비교한다
        return jdbcClient.sql("""
                SELECT count(DISTINCT r.member_id)
                  FROM kasl.member_incident_recipient r
                 WHERE r.notice_id IN (:possibility)
                   AND NOT EXISTS (SELECT 1 FROM kasl.member_incident_recipient told
                                    WHERE told.member_id = r.member_id AND told.notice_id IN (:result))
                """)
                .param("possibility", possibilityNotices)
                .param("result", resultNotices.isEmpty() ? List.of(0L) : resultNotices)
                .query(Integer.class)
                .single();
    }

    @Override
    public List<NoticeRecipient> recipients(long noticeId) {
        return jdbcClient.sql("""
                SELECT m.id, m.email
                  FROM kasl.member_incident_recipient r
                  JOIN kasl.member m ON m.id = r.member_id
                 WHERE r.notice_id = :notice
                 ORDER BY m.id
                """)
                .param("notice", noticeId)
                .query((result, row) -> new NoticeRecipient(MemberFeature.MEMBER_TYPE, result.getLong(1),
                        result.getString(
                                2)))
                .list();
    }

    /**
     * 그 기준으로 고르면 몇 명에게 가는지 미리 본다. 주소는 내지 않는다.
     */
    public MemberNoticePreview preview(long incidentId, MemberNoticeTargetRequest target) {
        RecipientRule rule = drafts.recipientRule(incidentId, KEY, target.previousNoticeOnly());
        List<Recipient> chosen = select(target, rule);
        // 대상 = 받는 사람 + 문장이 어긋나 제외한 사람 + 같은 통지를 이미 받은 사람 + 앞선 통지를 받지 않아 제외한 사람. 여러 기준에 걸리면 앞의 기준으로 센다
        List<Recipient> allowed = rule.onlyNotices() == null ? chosen : select(target, rule.withoutNarrowing());
        int excluded = rule.excludedNotices()
                .isEmpty()
                        ? 0
                        : select(target, RecipientRule.NONE).size() - allowed.size();
        List<Recipient> recipients = withoutAlreadyNoticed(incidentId, chosen);
        int left = withoutAlreadyNoticed(incidentId, allowed).size();
        return new MemberNoticePreview(recipients.size(),
                ComplianceDefaults.PERSONAL_DATA_BREACH_POSTING_MIN.toString(), drafts.channelPreview(incidentId, KEY,
                        group(), locales(recipients), excluded, allowed.size() - left, left - recipients.size()));
    }

    /** 유출되지 않음 통지를 이미 받은 회원을 뺀다. */
    private List<Recipient> withoutAlreadyNoticed(long incidentId, List<Recipient> recipients) {
        Map<Long, String> people = new HashMap<>();
        recipients.forEach(recipient -> people.put(recipient.id(), recipient.email()));
        Set<Long> already = drafts.alreadyNoticed(incidentId, KEY, people, this::received);
        return recipients.stream()
                .filter(recipient -> !already.contains(recipient.id()))
                .toList();
    }

    /** 받는 회원마다 가입할 때의 언어. */
    private static List<@Nullable String> locales(List<Recipient> recipients) {
        List<@Nullable String> locales = new ArrayList<>();
        for (Recipient recipient : recipients) {
            locales.add(recipient.locale());
        }
        return locales;
    }

    /**
     * 통지를 보낸다: 대상 회원마다 메일을 발송 대기에 넣고, 통지를 사고에 적고, 받은 회원을 남긴다. 감사 로그 {@code member.breach-notice.send}에 받은 회원의 참조를 100명씩
     * 남긴다.
     *
     * @throws InvalidInputException
     *             통지문이 없거나 법정 항목이 빠졌을 때, 대상이 한 명도 없거나 항목이 맞지 않을 때(400)
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않는 사고이거나, 확인한 글이나 받는 사람의 수가 지금 보낼 것과 다를 때(409)
     */
    public PrivacyIncident send(long incidentId, MemberNoticeRequest request) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        MemberNoticeTargetRequest target = PrivacyInputs.require(request.target(), "target");
        String scope = PrivacyInputs.require(target.scope(), "target.scope")
                .name();
        transaction.executeWithoutResult(status -> {
            List<Recipient> recipients = withoutAlreadyNoticed(incidentId,
                    select(target, drafts.recipientRule(incidentId,
                            KEY, target.previousNoticeOnly())));
            if (recipients.isEmpty()) {
                throw InvalidInputException.of("target", "kasl.privacy.error.no-recipient");
            }
            IncidentNoticeDrafts.Sending sending = drafts.forSend(incidentId, group(), request.draftVersion(), request
                    .previewHash(), request.expectedCounts(), locales(recipients));
            long noticeId = incidents.recordChannelNotice(incidentId,
                    new PrivacyIncidents.ChannelNotice(sending.record(), KEY, audience(scope),
                            recipients.size(), 0, NoticePeople.count(incident, KEY, sending.record()
                                    .breachWording(),
                                    recipients.stream()
                                            .map(Recipient::id)
                                            .toList(),
                                    this::received),
                            sending.mailBatchId()),
                    request.version());
            List<String> subjects = new ArrayList<>();
            for (Recipient recipient : recipients) {
                jdbcClient.sql("""
                        INSERT INTO kasl.member_incident_recipient (notice_id, member_id)
                        VALUES (:noticeId, :memberId)
                        """)
                        .param("noticeId", noticeId)
                        .param("memberId", recipient.id())
                        .update();
                sending.enqueue("privacy.incident-notice.member", recipient.email(), recipient.locale());
                subjects.add(MemberFeature.subjectRef(recipient.id()));
                if (subjects.size() == PrivacyFeature.SUBJECTS_PER_RECORD) {
                    record(incidentId, noticeId, sending.record()
                            .kind(), scope, recipients.size(), subjects);
                    subjects.clear();
                }
            }
            if (!subjects.isEmpty()) {
                record(incidentId, noticeId, sending.record()
                        .kind(), scope, recipients.size(), subjects);
            }
        });
        return incidents.find(incidentId)
                .orElseThrow();
    }

    /** 통지 표에 보일 대상의 이름(관리자 화면의 언어). 고른 방법의 코드는 감사 로그에만 남긴다. */
    private String audience(String scope) {
        String key = "kasl.member.privacy-channel.audience." + scope;
        return Objects.requireNonNullElse(messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE), key);
    }

    private void record(long incidentId, long noticeId, PrivacyIncident.NoticeKind kind, String scope,
            int total, List<String> subjects) {
        auditLog.record(AuditEntry.builder(MemberAuditAction.BREACH_NOTICE_SEND)
                .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                .subjectRef(String.join(",", subjects))
                .detail("notice_id", noticeId)
                .detail("kind", kind.name())
                .detail("scope", scope)
                .detail("recipients", total)
                .build());
    }

    /** 이 통지 가운데 하나라도 받은 회원. */
    private Set<Long> received(List<Long> noticeIds) {
        return noticeIds.isEmpty()
                ? Set.of()
                : Set.copyOf(jdbcClient.sql("""
                        SELECT DISTINCT member_id FROM kasl.member_incident_recipient WHERE notice_id IN (:notices)
                        """)
                        .param("notices", noticeIds)
                        .query((result, row) -> result.getLong(1))
                        .list());
    }

    private List<Recipient> select(MemberNoticeTargetRequest target, RecipientRule rule) {
        MemberNoticeScope scope = target.scope();
        if (scope == null) {
            throw InvalidInputException.of("target.scope", "kasl.member.error.breach-target");
        }
        List<String> conditions = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();
        switch (scope) {
            case ALL -> {
            }
            case FILTER -> {
                List<MemberStatus> statuses = target.statuses();
                if (statuses != null && !statuses.isEmpty()) {
                    conditions.add("status IN (:statuses)");
                    params.put("statuses", statuses.stream()
                            .map(Enum::name)
                            .toList());
                }
                Instant from = target.signedUpFrom();
                if (from != null) {
                    conditions.add("created_at >= :from");
                    params.put("from", Timestamp.from(from));
                }
                Instant to = target.signedUpTo();
                if (to != null) {
                    conditions.add("created_at < :to");
                    params.put("to", Timestamp.from(to));
                }
                if (conditions.isEmpty()) {
                    throw InvalidInputException.of("target", "kasl.member.error.breach-target");
                }
            }
            case MEMBERS -> {
                List<Long> ids = target.memberIds();
                if (ids == null || ids.isEmpty() || ids.size() > MAX_MEMBER_IDS) {
                    throw InvalidInputException.of("target.memberIds", "kasl.member.error.breach-target");
                }
                conditions.add("id IN (:ids)");
                params.put("ids", ids);
            }
        }
        List<Long> only = rule.onlyNotices();
        if (only != null) {
            if (only.isEmpty()) {
                return List.of();
            }
            conditions.add("id IN (SELECT member_id FROM kasl.member_incident_recipient WHERE notice_id IN (:only))");
            params.put("only", only);
        }
        if (!rule.excludedNotices()
                .isEmpty()) {
            conditions.add(
                    "id NOT IN (SELECT member_id FROM kasl.member_incident_recipient WHERE notice_id IN (:excluded))"
                            + (rule.keptNotices()
                                    .isEmpty()
                                            ? ""
                                            : " OR id IN (SELECT member_id FROM kasl.member_incident_recipient WHERE notice_id IN (:kept))"));
            params.put("excluded", rule.excludedNotices());
            if (!rule.keptNotices()
                    .isEmpty()) {
                params.put("kept", rule.keptNotices());
            }
        }
        String where = conditions.isEmpty()
                ? ""
                : " WHERE " + conditions.stream()
                        .map(condition -> "(" + condition + ")")
                        .collect(Collectors.joining(" AND "));
        StatementSpec spec = jdbcClient
                .sql("""
                        SELECT id, email, locale
                          FROM kasl.member
                        %s
                         ORDER BY id
                        """.formatted(where));
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            spec = spec.param(entry.getKey(), entry.getValue());
        }
        return spec.query((result, rowNumber) -> new Recipient(result.getLong(1), String.valueOf(result.getString(2)),
                result.getString(3)))
                .list();
    }

    private record Recipient(long id, String email, @Nullable String locale) {

        @Override
        public String toString() {
            return "Recipient[id=" + id + "]";
        }
    }

    /**
     * 대상을 고르는 방법.
     */
    public enum MemberNoticeScope {

        /** 모든 회원(정지된 회원과 승인을 기다리는 가입 신청 포함). */
        ALL,

        /** 상태와 가입 신청 시각으로 거른다. 조건이 하나는 있어야 한다. */
        FILTER,

        /** 회원 id를 직접 고른다(최대 1,000명). */
        MEMBERS
    }

    /**
     * 통지의 대상.
     *
     * @param scope
     *            고르는 방법
     * @param statuses
     *            {@code FILTER}: 이 상태의 회원만
     * @param signedUpFrom
     *            {@code FILTER}: 이 시각부터 가입 신청한 회원
     * @param signedUpTo
     *            {@code FILTER}: 이 시각 전에 가입 신청한 회원
     * @param memberIds
     *            {@code MEMBERS}: 회원 id 목록
     * @param previousNoticeOnly
     *            이 통지문이 잇는 앞선 통지를 이 경로의 이메일로 받은 사람에게만 보낼지. 비우면 좁히지 않는다
     */
    public record MemberNoticeTargetRequest(@Nullable MemberNoticeScope scope, @Nullable List<MemberStatus> statuses,
            @Nullable Instant signedUpFrom, @Nullable Instant signedUpTo, @Nullable List<Long> memberIds,
            @Nullable Boolean previousNoticeOnly) {
    }

    /**
     * 보내기 요청.
     *
     * @param target
     *            대상
     * @param draftVersion
     *            미리보기로 확인한 통지문의 버전
     * @param previewHash
     *            미리보기로 확인한 메일의 해시. 지금 보낼 글과 다르면 보내지 않는다
     * @param expectedCounts
     *            미리보기로 확인한, 언어마다 받는 사람 수. 지금 보낼 수와 다르면 보내지 않는다
     * @param version
     *            화면이 읽은 사고의 버전
     */
    public record MemberNoticeRequest(@Nullable MemberNoticeTargetRequest target, @Nullable Long draftVersion,
            @Nullable String previewHash, @Nullable List<LocaleCount> expectedCounts, long version) {
    }

    /**
     * 미리 보기.
     *
     * @param recipientCount
     *            보낼 회원 수
     * @param postingMinimum
     *            연락처를 모르는 사람이 있을 때 홈페이지에 게시할 최소 기간(ISO-8601)
     * @param notice
     *            나갈 메일. 통지문이 없으면 {@code null}
     */
    public record MemberNoticePreview(int recipientCount, String postingMinimum,
            IncidentNoticeDrafts.@Nullable ChannelPreview notice) {
    }
}
