package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.LocaleCount;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts.RecipientRule;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.NoticePeople;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.PrivacyInputs;
import dev.isaacwell.kasl.security.Sealer;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 비회원 댓글 메일 통지 경로 ({@code comment-mail}, 개인정보 보호법 제34조). 비회원이 댓글에 남긴 통지용 이메일(선택, 암호문)로 유출 통지를 보낸다. 고른 기간에 쓴 지우지 않은 비회원
 * 댓글이 대상이고, 같은 주소의 댓글은 한 통으로 묶는다. 이메일을 남기지 않은 댓글은 "연락처를 모르는 사람"으로 세어 홈페이지 게시를 안내한다(시행령 제39조 ③). 받은 댓글은
 * {@code kasl.comment_incident_recipient}와 감사 로그 {@code comment.breach-notice.send}에 남는다.
 */
public class CommentIncidentChannel implements IncidentNoticeChannel {

    /** 경로 이름. */
    public static final String KEY = "comment-mail";

    /** 보내기 API의 주소 끝. */
    public static final String PATH = "comment-notices";

    private static final String AUDIENCE = "kasl.comment.privacy-channel.audience";

    private static final String OUTBOX_KIND = "privacy.incident-notice.comment";

    private final JdbcClient jdbcClient;

    private final PrivacyIncidents incidents;

    private final IncidentNoticeDrafts drafts;

    private final Sealer sealer;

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
     * @param sealer
     *            통지용 이메일의 암호화
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param messages
     *            대상 이름의 문구
     */
    public CommentIncidentChannel(JdbcClient jdbcClient, PrivacyIncidents incidents, IncidentNoticeDrafts drafts,
            Sealer sealer, AuditLog auditLog, TransactionTemplate transaction, MessageSource messages) {
        this.jdbcClient = jdbcClient;
        this.incidents = incidents;
        this.drafts = drafts;
        this.sealer = sealer;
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
        return "kasl.comment.privacy-channel.comment-mail";
    }

    @Override
    public PrivacyIncident.Group group() {
        return PrivacyIncident.Group.GUEST_COMMENTERS;
    }

    @Override
    public String path() {
        return PATH;
    }

    /** 지운 댓글로는 보내지 않으므로({@link #select}) 지우지 않은 댓글이 하나라도 남은 사람만 센다. */
    @Override
    public int awaitingResult(List<Long> possibilityNotices, List<Long> resultNotices) {
        Set<String> waiting = addresses(received(possibilityNotices).values()
                .stream()
                .filter(comment -> !comment.deleted())
                .toList());
        waiting.removeAll(receivedAddresses(resultNotices));
        return waiting.size();
    }

    @Override
    public List<NoticeRecipient> recipients(long noticeId) {
        List<NoticeRecipient> recipients = new ArrayList<>();
        for (GuestComment comment : received(List.of(noticeId)).values()) {
            address(comment).ifPresent(address -> recipients.add(new NoticeRecipient(CommentFeature.TYPE, comment.id(),
                    address)));
        }
        return recipients;
    }

    /**
     * 그 기간으로 고르면 몇 통이 가는지 미리 본다. 주소는 내지 않는다.
     */
    public CommentNoticePreview preview(long incidentId, CommentNoticeTargetRequest target) {
        Selection selection = select(incidentId, target);
        return new CommentNoticePreview(selection.comments(), selection.addresses()
                .size(), selection.unknown(), ComplianceDefaults.PERSONAL_DATA_BREACH_POSTING_MIN.toString(),
                drafts
                        .channelPreview(incidentId, KEY, group(), selection.locales(), selection.excluded(), selection
                                .alreadyNoticed(), selection.withoutPrevious()));
    }

    /**
     * 통지를 보낸다: 주소마다 메일 한 통을 발송 대기에 넣고, 통지를 사고에 적고, 받은 댓글을 남긴다.
     *
     * @throws InvalidInputException
     *             통지문이 없거나 법정 항목이 빠졌을 때, 대상이 없거나 너무 많거나 항목이 맞지 않을 때(400)
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않는 사고이거나, 확인한 글이나 받는 사람의 수가 지금 보낼 것과 다를 때(409)
     */
    public PrivacyIncident send(long incidentId, CommentNoticeRequest request) {
        PrivacyIncident incident = incidents.requireOpen(incidentId);
        CommentNoticeTargetRequest target = PrivacyInputs.require(request.target(), "target");
        transaction.executeWithoutResult(status -> {
            Selection selection = select(incidentId, target);
            if (selection.addresses()
                    .isEmpty()) {
                throw InvalidInputException.of("target", "kasl.privacy.error.no-recipient");
            }
            IncidentNoticeDrafts.Sending sending = drafts.forSend(incidentId, group(), request.draftVersion(), request
                    .previewHash(), request.expectedCounts(), selection.locales());
            long noticeId = incidents.recordChannelNotice(incidentId,
                    new PrivacyIncidents.ChannelNotice(sending.record(), KEY,
                            messages.getMessage(AUDIENCE, null, AUDIENCE, KaslLocales.ADMIN_LOCALE),
                            selection.addresses()
                                    .size(),
                            selection.unknown(), NoticePeople.count(incident, KEY, sending.record()
                                    .breachWording(),
                                    selection.addresses()
                                            .keySet(),
                                    this::receivedAddresses),
                            sending.mailBatchId()),
                    request.version());
            List<String> subjects = new ArrayList<>();
            for (Recipient recipient : selection.addresses()
                    .values()) {
                sending.enqueue(OUTBOX_KIND, recipient.address(), null);
                for (Long commentId : recipient.commentIds()) {
                    jdbcClient.sql("""
                            INSERT INTO kasl.comment_incident_recipient (notice_id, comment_id)
                            VALUES (:notice, :comment)
                            """)
                            .param("notice", noticeId)
                            .param("comment", commentId)
                            .update();
                    subjects.add(CommentFeature.TYPE + ":" + commentId);
                    if (subjects.size() == PrivacyFeature.SUBJECTS_PER_RECORD) {
                        record(incidentId, noticeId, selection, subjects);
                        subjects.clear();
                    }
                }
            }
            if (!subjects.isEmpty()) {
                record(incidentId, noticeId, selection, subjects);
            }
        });
        return incidents.find(incidentId)
                .orElseThrow();
    }

    private void record(long incidentId, long noticeId, Selection selection, List<String> subjects) {
        auditLog.record(AuditEntry.builder(CommentAuditAction.BREACH_NOTICE_SEND)
                .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                .subjectRef(String.join(",", subjects))
                .detail("notice_id", noticeId)
                .detail("comments", selection.comments())
                .detail("addresses", selection.addresses()
                        .size())
                .detail("unknown_contacts", selection.unknown())
                .build());
    }

    /** 이 통지를 받은 댓글과 그 이메일(암호문). */
    private Map<Long, GuestComment> received(List<Long> noticeIds) {
        Map<Long, GuestComment> received = new LinkedHashMap<>();
        if (!noticeIds.isEmpty()) {
            jdbcClient.sql("""
                    SELECT DISTINCT c.id, c.guest_email, c.status = 'DELETED' FROM kasl.comment_incident_recipient r
                      JOIN kasl.comment c ON c.id = r.comment_id
                     WHERE r.notice_id IN (:notices)
                    """)
                    .param("notices", noticeIds)
                    .query((result, row) -> new GuestComment(result.getLong(1), result.getString(2), result
                            .getBoolean(3)))
                    .list()
                    .forEach(comment -> received.put(comment.id(), comment));
        }
        return received;
    }

    /** 이 통지를 받은 사람의 주소(소문자). */
    private Set<String> receivedAddresses(List<Long> noticeIds) {
        return addresses(received(noticeIds).values());
    }

    private Set<String> addresses(Collection<GuestComment> comments) {
        Set<String> addresses = new HashSet<>();
        for (GuestComment comment : comments) {
            address(comment).ifPresent(address -> addresses.add(address.toLowerCase(Locale.ROOT)));
        }
        return addresses;
    }

    /** 댓글에 남긴 이메일. 남기지 않았거나 풀 수 없으면 빈 값. */
    private Optional<String> address(GuestComment comment) {
        String sealed = comment.sealedEmail();
        return sealed == null
                ? Optional.empty()
                : sealer.open(Comments.emailContext(comment.id()), sealed)
                        .map(String::strip)
                        .filter(address -> !address.isEmpty());
    }

    private Selection select(long incidentId, CommentNoticeTargetRequest target) {
        Instant from = target.from();
        Instant until = target.until();
        if (from == null || until == null || !from.isBefore(until)) {
            throw InvalidInputException.of("target.from", "kasl.privacy.error.form-period");
        }
        List<GuestComment> found = jdbcClient.sql("""
                SELECT id, guest_email FROM kasl.comment
                 WHERE author_kind = 'GUEST' AND status <> 'DELETED' AND created_at >= :from AND created_at < :until
                 ORDER BY id LIMIT :limit
                """)
                .param("from", Timestamp.from(from))
                .param("until", Timestamp.from(until))
                .param("limit", PrivacyFeature.MAIL_CHANNEL_MAX + 1)
                .query((result, row) -> new GuestComment(result.getLong(1), result.getString(2), false))
                .list();
        if (found.size() > PrivacyFeature.MAIL_CHANNEL_MAX) {
            throw InvalidInputException.of("target", "kasl.privacy.error.too-many", PrivacyFeature.MAIL_CHANNEL_MAX);
        }
        RecipientRule rule = drafts.recipientRule(incidentId, KEY, target.previousNoticeOnly());
        List<Long> onlyNotices = rule.onlyNotices();
        // 같은 사람이 쓴 다른 댓글이 있을 수 있으므로 주소로 비교한다
        Set<String> only = onlyNotices == null ? null : receivedAddresses(onlyNotices);
        Set<String> withoutPrevious = new HashSet<>();
        int comments = 0;
        int unknown = 0;
        Map<String, Recipient> addresses = new LinkedHashMap<>();
        for (GuestComment comment : found) {
            Optional<String> opened = address(comment);
            if (only != null && opened.isEmpty()) {
                continue;
            }
            if (opened.isEmpty()) {
                comments++;
                unknown++;
                continue;
            }
            String address = opened.get();
            String key = address.toLowerCase(Locale.ROOT);
            if (only != null && !only.contains(key)) {
                withoutPrevious.add(key);
                continue;
            }
            comments++;
            addresses.computeIfAbsent(key, ignored -> new Recipient(address, new ArrayList<>()))
                    .commentIds()
                    .add(comment.id());
        }
        Set<String> excluded = receivedAddresses(rule.excludedNotices());
        excluded.removeAll(receivedAddresses(rule.keptNotices()));
        int before = addresses.size() + withoutPrevious.size();
        addresses.keySet()
                .removeAll(excluded);
        withoutPrevious.removeAll(excluded);
        int left = addresses.size() + withoutPrevious.size();
        Set<String> already = alreadyNoticed(incidentId, addresses.keySet(), withoutPrevious);
        addresses.keySet()
                .removeAll(already);
        withoutPrevious.removeAll(already);
        return new Selection(comments, unknown, addresses, before - left, already.size(), withoutPrevious.size());
    }

    /** 유출되지 않음 통지를 이미 받아 다시 보내지 않을 주소. */
    private Set<String> alreadyNoticed(long incidentId, Set<String> chosen, Set<String> withoutPrevious) {
        Map<String, String> people = new HashMap<>();
        chosen.forEach(address -> people.put(address, address));
        withoutPrevious.forEach(address -> people.put(address, address));
        return drafts.alreadyNoticed(incidentId, KEY, people, this::receivedAddresses);
    }

    private record GuestComment(long id, @Nullable String sealedEmail, boolean deleted) {

        @Override
        public String toString() {
            return "GuestComment[id=" + id + "]";
        }
    }

    private record Recipient(String address, List<Long> commentIds) {

        @Override
        public String toString() {
            return "Recipient[comments=" + commentIds.size() + "]";
        }
    }

    private record Selection(int comments, int unknown, Map<String, Recipient> addresses, int excluded,
            int alreadyNoticed, int withoutPrevious) {

        /** 받는 주소마다 언어. 댓글에는 언어를 남기지 않으므로 모두 모른다(기본 언어로 보낸다). */
        List<@Nullable String> locales() {
            List<@Nullable String> locales = new ArrayList<>();
            for (int index = 0; index < addresses.size(); index++) {
                locales.add(null);
            }
            return locales;
        }
    }

    /**
     * 통지의 대상: 이 기간에 쓴 비회원 댓글.
     *
     * @param from
     *            이 시각부터
     * @param until
     *            이 시각 전까지
     * @param previousNoticeOnly
     *            이 통지문이 잇는 앞선 통지를 이 경로의 이메일로 받은 사람에게만 보낼지. 비우면 좁히지 않는다
     */
    public record CommentNoticeTargetRequest(@Nullable Instant from, @Nullable Instant until,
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
    public record CommentNoticeRequest(@Nullable CommentNoticeTargetRequest target, @Nullable Long draftVersion,
            @Nullable String previewHash, @Nullable List<LocaleCount> expectedCounts, long version) {
    }

    /**
     * 미리 보기.
     *
     * @param commentCount
     *            기간 안의 비회원 댓글 수
     * @param mailCount
     *            보낼 주소 수(같은 주소는 한 통)
     * @param unknownContactCount
     *            이메일을 남기지 않은 댓글 수(홈페이지 게시로 알린다)
     * @param postingMinimum
     *            홈페이지에 게시할 최소 기간(ISO-8601)
     * @param notice
     *            나갈 메일. 통지문이 없으면 {@code null}
     */
    public record CommentNoticePreview(int commentCount, int mailCount, int unknownContactCount,
            String postingMinimum, IncidentNoticeDrafts.@Nullable ChannelPreview notice) {
    }
}
