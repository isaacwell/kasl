package dev.isaacwell.kasl.privacy;

import com.fasterxml.jackson.annotation.JsonIgnore;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 유출 사고 하나 (개인정보 보호법 제34조, 시행령 제39~40조). 열은 {@code kasl.privacy_incident}의 설명을 따른다.
 *
 * @param id
 *            id
 * @param title
 *            사고 이름
 * @param kind
 *            유출·유출 가능성
 * @param knownAt
 *            안 때
 * @param breachConfirmedAt
 *            유출 가능성으로 적은 사고에서 유출을 확인한 때. 처음부터 유출이면 {@code null}
 * @param knownHow
 *            알게 된 경위
 * @param occurredNote
 *            유출 시점과 경위
 * @param affectedGroups
 *            유출된 무리
 * @param subjectEstimate
 *            정보주체 수(알면)
 * @param sensitiveOrUnique
 *            민감정보·고유식별정보가 들어 있는지
 * @param externalIntrusion
 *            외부 불법 접근에 의한 것인지
 * @param reportStatus
 *            보호위원회 신고
 * @param reportedAt
 *            신고한 때
 * @param reportNote
 *            접수번호·메모, 신고하지 않는 까닭
 * @param intrusionReportStatus
 *            침해사고 신고
 * @param intrusionReportedAt
 *            침해사고 신고한 때
 * @param intrusionReportNote
 *            침해사고 신고의 메모·까닭
 * @param intrusionIncidentId
 *            연결한 침해사고 기록의 id. 있으면 침해사고 신고 값은 비어 있다
 * @param mitigation
 *            피해 최소화 조치
 * @param lateReason
 *            기한을 넘긴 까닭
 * @param status
 *            열림·종결
 * @param closedAt
 *            종결 시각
 * @param createdByName
 *            연 관리자
 * @param createdAt
 *            연 시각
 * @param updatedByName
 *            고친 관리자
 * @param updatedAt
 *            고친 시각
 * @param version
 *            버전
 * @param notices
 *            통지(보낸 순서)
 * @param noticeDeadline
 *            정보주체 통지의 기한(안 때 + {@link ComplianceDefaults#PERSONAL_DATA_BREACH_NOTICE_DEADLINE}, 시행령 제39조 ①)
 * @param breachNoticeDeadline
 *            유출 가능성을 알린 사고에서 유출을 확인했을 때, 유출 통지의 기한(확인한 때 +
 *            {@link ComplianceDefaults#PERSONAL_DATA_BREACH_NOTICE_DEADLINE}). 유출 가능성을 알린 적이 없으면
 *            {@code noticeDeadline}만 있고 {@code null}이다
 * @param reportDeadline
 *            보호위원회 신고의 기한(유출을 안 때 + {@link ComplianceDefaults#PERSONAL_DATA_BREACH_REPORT_DEADLINE}, 시행령 제40조 ①). 유출을 안
 *            때는 {@code breachConfirmedAt}이 있으면 그때, 없으면 {@code knownAt}이다. 유출 가능성만 있는 동안에는 신고 의무가 없어 {@code null}이다
 * @param intrusionReportDeadline
 *            침해사고 신고의 기한(알게 된 때 + {@link ComplianceDefaults#INCIDENT_REPORT_DEADLINE}, 정보통신망법 제48조의3 ①). 침해사고 기록과 연결했으면
 *            신고를 그 기록에서만 관리하므로 {@code null}이다
 * @param reportRequired
 *            지금 값으로 보호위원회 신고 대상인지({@link PrivacyIncidents#reportRequired(PrivacyIncident)}). 화면이 기준을 따로 셈하지 않게 낸다
 * @param tally
 *            통지한 사람 수와, 유출 가능성을 알린 뒤 결과를 알리지 않은 사람 수
 * @param untoldFailedMails
 *            끝내 전송하지 못했는데 받을 사람에게 다른 방법으로 알린 기록이 없는 이메일 통지의 수({@link #untoldFailedMails(List, IncidentStatus, Map)})
 */
@ModuleApi
public record PrivacyIncident(long id, String title, IncidentKind kind, Instant knownAt,
        @Nullable Instant breachConfirmedAt, String knownHow,
        @Nullable String occurredNote, List<Group> affectedGroups, @Nullable Integer subjectEstimate,
        Answer sensitiveOrUnique, Answer externalIntrusion, ReportStatus reportStatus, @Nullable Instant reportedAt,
        @Nullable String reportNote, @Nullable IntrusionReportStatus intrusionReportStatus,
        @Nullable Instant intrusionReportedAt, @Nullable String intrusionReportNote,
        @Nullable Long intrusionIncidentId, @Nullable String mitigation,
        @Nullable String lateReason, IncidentStatus status, @Nullable Instant closedAt, String createdByName,
        Instant createdAt, @Nullable String updatedByName, @Nullable Instant updatedAt, long version,
        List<Notice> notices, Instant noticeDeadline, @Nullable Instant breachNoticeDeadline,
        @Nullable Instant reportDeadline,
        @Nullable Instant intrusionReportDeadline,
        boolean reportRequired, NoticeTally tally, int untoldFailedMails) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public PrivacyIncident {
        affectedGroups = List.copyOf(affectedGroups);
        notices = List.copyOf(notices);
    }

    /**
     * 보호위원회 신고의 기한. 개인정보가 유출된 것을 안 때부터 센다(시행령 제40조 ①): 유출 가능성으로 적었다가 유출을 확인했으면 확인한 때부터다. 유출 가능성만 있는 동안에는
     * {@code null}이다.
     */
    public static @Nullable Instant reportDeadlineOf(IncidentKind kind, Instant knownAt,
            @Nullable Instant confirmedAt) {
        if (kind != IncidentKind.BREACH) {
            return null;
        }
        return (confirmedAt == null ? knownAt : confirmedAt).plus(
                ComplianceDefaults.PERSONAL_DATA_BREACH_REPORT_DEADLINE);
    }

    /**
     * 보호위원회에 신고해야 하는데 하지 않았는지. "신고 대상 아님"으로 적은 뒤에 통지나 사실이 더해져 신고 대상이 되었으면 "아직 안 함"과 같다. 유출 가능성만 있는 동안에는 신고 의무가 없다.
     */
    boolean reportMissing() {
        return kind == IncidentKind.BREACH
                && (reportStatus == ReportStatus.PENDING || (reportStatus == ReportStatus.NOT_REQUIRED
                        && reportRequired));
    }

    /** 침해사고 신고를 선택해야 하는지(외부 불법 접근이 예·모름). 침해사고 기록과 연결했으면 그 기록에서 관리한다. */
    public boolean intrusionReportExpected() {
        return externalIntrusion != Answer.NO && intrusionIncidentId == null;
    }

    /** 메일 통지에서 연락처를 몰라 보내지 못한 수의 합. 여러 번 보냈으면 같은 사람이 거듭 들어 있으므로 있는지만 볼 때 쓴다. */
    public int unknownContactCount() {
        return notices.stream()
                .map(Notice::unknownContactCount)
                .filter(count -> count != null)
                .mapToInt(Integer::intValue)
                .sum();
    }

    /** 직접 알림이나 홈페이지 게시의 기록이 있는지. 어느 무리에게 닿았는지는 관리자가 적은 글뿐이라 셈할 수 없다. */
    public boolean noticedOutsideMail() {
        return notices.stream()
                .anyMatch(notice -> "MANUAL".equals(notice.channel()) || "POSTING".equals(notice.channel()));
    }

    /** 첫 통지(게시 포함) 시각. 없으면 {@code null}. 한 통도 전송되지 못한 이메일 통지는 알린 것이 아니므로 넣지 않는다. */
    public @Nullable Instant firstNoticeAt() {
        return notices.stream()
                .filter(notice -> !notice.undelivered())
                .map(Notice::sentAt)
                .min(Instant::compareTo)
                .orElse(null);
    }

    /** 유출 통지를 처음 한 시각. 없으면 {@code null}. 한 통도 전송되지 못한 이메일 통지는 넣지 않는다. */
    public @Nullable Instant firstBreachNoticeAt() {
        return notices.stream()
                .filter(notice -> notice.kind() == NoticeKind.BREACH && !notice.undelivered())
                .map(Notice::sentAt)
                .min(Instant::compareTo)
                .orElse(null);
    }

    /** 아직 전송 중인 이메일 통지의 수. */
    int pendingMailCount() {
        return notices.stream()
                .map(Notice::mail)
                .filter(mail -> mail != null)
                .mapToInt(MailDelivery::pending)
                .sum();
    }

    /** 끝내 전송되지 못한 이메일 통지의 수. */
    public int failedMailCount() {
        return notices.stream()
                .map(Notice::mail)
                .filter(mail -> mail != null)
                .mapToInt(MailDelivery::failed)
                .sum();
    }

    /**
     * 끝내 전송하지 못했는데 받을 사람에게 다른 방법으로 알린 기록이 없는 이메일의 수. 받지 못한 정보주체에게는 아직 알린 것이 아니다(제34조 ①·②).
     *
     * <p>
     * 종결할 때 다른 방법으로 알렸다고 확인한 수와, 같은 대상에게 같은 통지를 다시 보낸 이메일은 뺀다. 열린 사고는 그 뒤에 적은 직접 알림(적은 사람 수가 부족하면 빼지 않는다)이나 홈페이지 게시가
     * 있어도 뺀다. 종결한 사고에서는 직접 알림과 게시를 보지 않는다: 전송 중인 채 종결한 이메일이 나중에 실패했으면 그 기록은 실패하기 전의 것이다.
     *
     * <p>
     * 대상이 정해진 통지문으로 직접 알린 기록은 그 대상의 이메일에만 쓴다. 폼 제출자에게 알린 것으로 회원에게 보낸 이메일의 실패를 채우지 않는다. 대상을 가릴 수 없는 통지문(모두에게 쓰는 것, 다른
     * 글)으로 알린 사람은 어느 대상인지 모르므로, 대상마다 부족한 수를 합한 것과 비교해 한 번만 쓴다. 한 대상에게 보낸 여러 통지에서는 같은 사람이 거듭 실패했을 수 있어, 그 대상의 가장 많이 부족한
     * 것 하나만 센다.
     *
     * @param channelGroups
     *            이메일 통지의 경로 → 그 경로가 알리는 대상
     */
    static int untoldFailedMails(List<Notice> notices, IncidentStatus status, Map<String, Group> channelGroups) {
        List<Notice> failed = notices.stream()
                .filter(notice -> notice.unconfirmedFailures() > 0)
                .filter(notice -> notices.stream()
                        .noneMatch(later -> later.resends(notice)))
                .toList();
        if (status == IncidentStatus.CLOSED) {
            return failed.stream()
                    .mapToInt(Notice::unconfirmedFailures)
                    .sum();
        }
        List<Shortfall> shortfalls = failed.stream()
                .map(mail -> shortfall(notices, mail, channelGroups))
                .filter(shortfall -> shortfall.people() > 0)
                .toList();
        return shortfalls.stream()
                .filter(shortfall -> !shortfall.coveredWith(shortfalls))
                .map(Shortfall::mail)
                .mapToInt(Notice::unconfirmedFailures)
                .sum();
    }

    /** 그 이메일 통지를 보낸 뒤의 직접 알림과 게시로 채우고 남은 수. 게시하거나 사람 수를 적지 않은 직접 알림은 그 통지문의 대상 모두에게 알린 것으로 본다. */
    private static Shortfall shortfall(List<Notice> notices, Notice mail, Map<String, Group> channelGroups) {
        // 알린 때는 관리자가 분까지 적는다
        Instant from = mail.sentAt()
                .truncatedTo(ChronoUnit.MINUTES);
        Group known = channelGroups.get(mail.channel());
        // 경로를 내는 모듈을 뺐으면 대상을 모른다: 대상이 정해진 직접 알림으로는 채우지 않는다
        String group = known == null ? mail.channel() : known.name();
        int told = 0;
        int shared = 0;
        for (Notice notice : notices) {
            if (notice.sentAt()
                    .isBefore(from)) {
                continue;
            }
            if ("POSTING".equals(notice.channel())) {
                return new Shortfall(mail, from, group, 0, 0);
            }
            if (!"MANUAL".equals(notice.channel())) {
                continue;
            }
            boolean toAnyone = IncidentNoticeDraft.ALL.equals(notice.variant())
                    || IncidentNoticeDraft.OTHER_TEXT.equals(notice.variant());
            if (!toAnyone && !group.equals(notice.variant())) {
                continue;
            }
            Integer count = notice.recipientCount();
            if (count == null) {
                return new Shortfall(mail, from, group, 0, 0);
            }
            if (toAnyone) {
                shared += count;
            } else {
                told += count;
            }
        }
        return new Shortfall(mail, from, group, Math.max(0, mail.unconfirmedFailures() - told), shared);
    }

    /**
     * 그 대상에게 직접 알린 기록으로 채우고 남은 이메일 통지의 실패.
     *
     * @param mail
     *            이메일 통지
     * @param from
     *            그 통지를 보낸 때(분까지). 이때부터의 직접 알림만 센다
     * @param group
     *            알릴 대상
     * @param people
     *            아직 채우지 못한 수
     * @param shared
     *            그 뒤에 대상을 가릴 수 없는 통지문으로 직접 알린 사람 수
     */
    private record Shortfall(Notice mail, Instant from, String group, int people, int shared) {

        /**
         * 대상을 가릴 수 없는 직접 알림이 이 부족과, 같은 기록을 나누어 써야 하는 다른 대상의 부족을 함께 채우는지. 다른 대상의 부족은 그 통지를 보낸 뒤의 직접 알림으로 채울 수 있는 만큼만 센다:
         * 앞서 알린 사람은 나중에 실패한 이메일의 받는 사람일 수 없다.
         */
        boolean coveredWith(List<Shortfall> all) {
            Map<String, Integer> others = new HashMap<>();
            for (Shortfall other : all) {
                if (!other.group.equals(group) && !other.from.isBefore(from)) {
                    others.merge(other.group, Math.min(other.people, other.shared), Math::max);
                }
            }
            return shared >= people + others.values()
                    .stream()
                    .mapToInt(Integer::intValue)
                    .sum();
        }
    }

    /** 사고의 종류. */
    public enum IncidentKind {

        /** 유출(제34조 ①). */
        BREACH,

        /** 유출 가능성(제34조 ②, 시행령 제39조의2). */
        POSSIBILITY
    }

    /** 유출된 무리. */
    public enum Group {

        /** 회원. */
        MEMBERS,

        /** 폼 제출자. */
        FORM_SUBMITTERS,

        /** 비회원 댓글 작성자. */
        GUEST_COMMENTERS,

        /** 신고한 사람. */
        REPORTERS,

        /** 관리자. */
        ADMINS,

        /** 그 밖의 사람. */
        OTHER
    }

    /** 예·아니요·모름. 모름은 예로 다룬다. 기본값이 없다. */
    public enum Answer {

        /** 예. */
        YES,

        /** 아니요. */
        NO,

        /** 모름(예로 다룬다). */
        UNKNOWN
    }

    /** 보호위원회(또는 한국인터넷진흥원) 신고 (제34조 ④, 시행령 제40조). */
    public enum ReportStatus {

        /** 신고함. 신고한 때가 꼭 있다. */
        REPORTED,

        /** 아직 안 함. 유출이면 72시간 안에 신고한다. 유출 가능성만 있는 동안에는 신고 의무가 없어 그대로 종결할 수 있다. */
        PENDING,

        /** 신고 대상이 아니다(시행령 제40조 ① 1~3호에 들지 않음). 까닭이 꼭 있다. */
        NOT_REQUIRED,

        /** 위험이 현저히 낮아졌다(시행령 제40조 ① 단서). 한 조치가 꼭 있다. */
        MITIGATED
    }

    /** 침해사고 신고 (정보통신망법 제48조의3 ①). */
    public enum IntrusionReportStatus {

        /** 신고함. */
        REPORTED,

        /** 아직 안 함. 24시간 안에 신고한다. */
        PENDING,

        /** 다른 법률의 신고로 갈음했다(같은 항 후단). 무엇으로 갈음했는지 꼭 적는다. */
        COVERED,

        /** 해당 없음. 까닭이 꼭 있다. */
        NOT_APPLICABLE
    }

    /** 사고의 상태. */
    public enum IncidentStatus {

        /** 열림. */
        OPEN,

        /** 종결. */
        CLOSED
    }

    /** 통지의 종류. */
    public enum NoticeKind {

        /** 유출 통지(제34조 ①). */
        BREACH,

        /** 유출 가능성 통지(제34조 ②). */
        POSSIBILITY,

        /** 추가 통지. */
        FOLLOW_UP,

        /** 유출이 아님 통지(시행령 제39조의3 ③). */
        NOT_LEAKED;

        /** 유출 가능성을 알린 사람에게 확인한 결과를 알리는 통지인지(시행령 제39조의3 ②·③). */
        boolean result() {
            return this == BREACH || this == NOT_LEAKED;
        }
    }

    /** 추가 통지의 목적. */
    public enum NoticePurpose {

        /** 더 확인된 내용(시행령 제39조 ②). */
        UPDATE,

        /** 앞선 통지의 정정. */
        CORRECTION
    }

    /**
     * 실제로 알린 글.
     *
     * @param subject
     *            제목. 이메일은 앞에 붙은 사이트 이름까지다. 다른 글로 알렸으면 {@code null}
     * @param text
     *            본문 전체
     */
    public record NoticeContent(@Nullable String subject, String text) {
    }

    /**
     * 이메일 통지의 전송 결과. 통지를 적은 때는 발송 대기에 넣은 때이므로, 실제로 전송된 수를 따로 보인다.
     *
     * @param pending
     *            아직 전송되지 않아 다시 시도하는 수(최대 5일, {@code MailOutbox.BATCH_RETRY_LIMIT})
     * @param sent
     *            메일 서버가 받은 수
     * @param failed
     *            끝내 전송하지 못한 수
     */
    public record MailDelivery(int pending, int sent, int failed) {
    }

    /**
     * 사고의 통지 하나.
     *
     * @param id
     *            id
     * @param kind
     *            통지의 종류
     * @param purpose
     *            추가 통지의 목적
     * @param channel
     *            채널({@code member-mail}, {@code form-mail}, {@code comment-mail}, {@code MANUAL}, {@code POSTING})
     * @param audience
     *            닿은 무리
     * @param recipientCount
     *            메일을 보낸 수(직접 알림은 적은 수, 게시는 비움)
     * @param unknownContactCount
     *            연락처를 몰라 보내지 못한 수
     * @param people
     *            이메일 통지에서 앞선 통지와 비교해 센 사람 수. 직접 알림과 게시는 {@code null}
     * @param variant
     *            통지문의 대상({@link IncidentNoticeDraft#ALL}, 유출 대상의 이름, {@link IncidentNoticeDraft#POSTING}).
     *            {@link IncidentNoticeDraft#OTHER_TEXT}면 다른 글로 알렸다
     * @param contents
     *            언어 → 실제로 알린 글. 다른 글이면 언어가 빈 글자다. 적은 뒤에는 고치지 않는다
     * @param contentHash
     *            {@code contents}의 SHA-256. 감사 로그와 맞춰 본다
     * @param manualMethod
     *            직접 알린 방법
     * @param postingLocation
     *            게시 주소
     * @param postingFrom
     *            게시 시작
     * @param postingUntil
     *            게시 끝
     * @param sentAt
     *            알린 때: 메일은 보낸 시각, 직접 알림과 게시는 관리자가 적은 실제로 알린(게시를 시작한) 때
     * @param createdByName
     *            보내거나 적은 관리자
     * @param mail
     *            이메일 통지의 전송 결과. 직접 알림과 게시는 {@code null}
     * @param breachWording
     *            개인정보가 유출됐다고 알린 글인지: 유출 통지이거나, 유출됐다고 적은 추가 통지다. 추가 통지는 종류만으로 유출인지 유출 가능성인지 알 수 없다. 사람 수와 받는 사람을 가리는 데만
     *            쓰고 응답에는 넣지 않는다
     * @param failedMailsConfirmed
     *            종결할 때 다른 방법으로 알렸다고 관리자가 확인한 전송 실패의 수. 응답에는 넣지 않는다
     */
    public record Notice(long id, NoticeKind kind, @Nullable NoticePurpose purpose, String channel,
            @Nullable String audience, @Nullable Integer recipientCount, @Nullable Integer unknownContactCount,
            @Nullable NoticePeople people, String variant, Map<String, NoticeContent> contents, String contentHash,
            @Nullable String manualMethod,
            @Nullable String postingLocation,
            @Nullable LocalDate postingFrom, @Nullable LocalDate postingUntil, Instant sentAt,
            String createdByName, @Nullable MailDelivery mail, @JsonIgnore boolean breachWording,
            @JsonIgnore int failedMailsConfirmed) {

        /** 유출 가능성이 있다고 알린 글인지: 유출 가능성 통지이거나, 유출 가능성을 말하는 추가 통지다. */
        boolean possibilityWording() {
            return kind == NoticeKind.POSSIBILITY || (kind == NoticeKind.FOLLOW_UP && !breachWording);
        }

        /** 끝내 전송하지 못한 이메일 가운데 종결할 때 확인하지 않은 수. */
        private int unconfirmedFailures() {
            return mail == null ? 0 : Math.max(0, mail.failed() - failedMailsConfirmed);
        }

        /**
         * 앞선 이메일 통지를 같은 대상에게 다시 보낸 것인지. 대상의 설명만으로는 일부에게만 보냈는지 알 수 없어 받는 사람의 수도 본다. 유출되지 않음 통지는 이미 받은 사람을 빼고 보내므로 실패한 수와
         * 비교한다. 추가 통지는 글이 같아야 한다: 다른 내용의 추가 통지는 앞의 것을 대신하지 않는다.
         */
        private boolean resends(Notice earlier) {
            if (mail == null || id <= earlier.id || kind != earlier.kind || !channel.equals(earlier.channel)
                    || !Objects.equals(audience, earlier.audience) || recipientCount == null
                    || (kind == NoticeKind.FOLLOW_UP && !contentHash.equals(earlier.contentHash))) {
                return false;
            }
            Integer before = earlier.recipientCount;
            int needed = kind == NoticeKind.NOT_LEAKED || before == null ? earlier.unconfirmedFailures() : before;
            return recipientCount >= needed;
        }

        /** 한 통도 전송되지 못한 이메일 통지인지. 아무에게도 닿지 않았으므로 알린 것으로 세지 않는다. */
        boolean undelivered() {
            return mail != null && mail.failed() > 0 && mail.sent() == 0 && mail.pending() == 0;
        }
    }
}
