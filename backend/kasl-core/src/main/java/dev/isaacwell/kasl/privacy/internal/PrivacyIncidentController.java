package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.privacy.IncidentNoticeChannel;
import dev.isaacwell.kasl.privacy.IncidentNoticeDrafts;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Answer;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import dev.isaacwell.kasl.privacy.PrivacyIncident.ReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개인정보 유출 사고 API ({@code /api/admin/privacy-incidents}). 최고관리자 전용이고 재인증이 필요하다. 사고 하나에 통지 여러 번을 경로마다 기록한다. 메일
 * 경로(회원·폼·댓글)의 보내기는 경로마다 따로 있는 API({@link IncidentNoticeChannel#path()})가 맡고, 여기는 직접 알림·홈페이지 게시의 기록과 사고의 열기·고치기·종결·다시
 * 열기를 맡는다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class PrivacyIncidentController {

    /** API의 주소. */
    public static final String BASE = "/api/admin/privacy-incidents";

    private final PrivacyIncidents incidents;

    private final Supplier<@Nullable IncidentNoticeDrafts> drafts;

    private final Supplier<List<IncidentNoticeChannel>> channels;

    private final MessageSource messages;

    /**
     * @param incidents
     *            유출 사고
     * @param drafts
     *            통지문. 메일 발송이 없는 구성이면 {@code null}을 준다
     * @param channels
     *            메일 통지 경로(켠 모듈의 것)
     * @param messages
     *            경로 이름의 문구
     */
    public PrivacyIncidentController(PrivacyIncidents incidents, Supplier<@Nullable IncidentNoticeDrafts> drafts,
            Supplier<List<IncidentNoticeChannel>> channels, MessageSource messages) {
        this.incidents = incidents;
        this.drafts = drafts;
        this.channels = channels;
        this.messages = messages;
    }

    /** 사고 목록(알게 된 때 최근 것부터). */
    @GetMapping(BASE)
    PageResponse<PrivacyIncident> list(PageRequestParams page) {
        return PageResponse.of(incidents.list(page.offset(), page.size()), page, incidents.count());
    }

    /** 화면이 입력을 확인하는 데 쓰는 법정 값({@link ComplianceDefaults})과 사이트가 고른 기록의 보관 해 수. */
    @GetMapping(BASE + "/profile")
    IncidentProfile profile() {
        return new IncidentProfile(ComplianceDefaults.PERSONAL_DATA_BREACH_NOTICE_DEADLINE.toHours(),
                ComplianceDefaults.PERSONAL_DATA_BREACH_REPORT_DEADLINE.toHours(),
                ComplianceDefaults.INCIDENT_REPORT_DEADLINE.toHours(),
                ComplianceDefaults.PERSONAL_DATA_BREACH_REPORT_MIN_SUBJECTS,
                Math.toIntExact(ComplianceDefaults.PERSONAL_DATA_BREACH_POSTING_MIN.get(ChronoUnit.DAYS)),
                incidents.retentionYears());
    }

    /** 이 사이트에 있는 메일 통지 경로. */
    @GetMapping(BASE + "/channels")
    List<ChannelView> channels() {
        return channels.get()
                .stream()
                .sorted(Comparator.comparing(IncidentNoticeChannel::group))
                .map(channel -> new ChannelView(channel.key(), Objects.requireNonNullElse(messages.getMessage(
                        channel.labelKey(), null, channel.labelKey(), KaslLocales.ADMIN_LOCALE), channel.labelKey()),
                        channel.group(), BASE + "/{id}/" + channel.path()))
                .toList();
    }

    /** 사고 하나와 그 통지들. */
    @GetMapping(BASE + "/{id}")
    PrivacyIncident get(@PathVariable long id) {
        return incidents.find(id)
                .orElseThrow(NotFoundException::new);
    }

    /** 사고를 연다(알게 된 날). 침해사고 기록에서 이어서 기록하면 그 기록과 연결한다. */
    @PostMapping(BASE)
    ResponseEntity<PrivacyIncident> open(@Valid @RequestBody IncidentRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(incidents.open(body.toForm(), body.intrusionIncidentId()));
    }

    /** 사고를 고친다(신고·침해사고 신고의 기록 포함). */
    @PutMapping(BASE + "/{id}")
    PrivacyIncident update(@PathVariable long id, @Valid @RequestBody IncidentRequest body) {
        return incidents.update(id, body.toForm(), body.version());
    }

    /** 직접 알림·홈페이지 게시를 기록한다. */
    @PostMapping(BASE + "/{id}/notices")
    PrivacyIncident recordNotice(@PathVariable long id, @Valid @RequestBody ManualNoticeRequest body) {
        IncidentNoticeDrafts notices = drafts.get();
        if (notices == null) {
            throw new NotFoundException();
        }
        return notices.recordManual(id, new PrivacyIncidents.ManualNotice(body.channel(), body.noticedAt(), body
                .audience(), body.recipientCount(), body.manualMethod(), body.postingLocation(), body.postingUntil()),
                new IncidentNoticeDrafts.ManualText(body.source(), body.variant(), body.draftVersion(), body.kind(),
                        body.purpose(), body.text()),
                body.version());
    }

    /** 사고를 닫는다. */
    @PostMapping(BASE + "/{id}/close")
    PrivacyIncident close(@PathVariable long id, @Valid @RequestBody CloseRequest body) {
        return incidents.close(id, body.mitigation(), body.lateReason(), Boolean.TRUE.equals(body
                .noticeCoverageConfirmed()), Boolean.TRUE.equals(body.possibilityResultConfirmed()),
                body.failedMailCount(), body.version());
    }

    /** 종결한 사고를 다시 연다. 추가 통지를 보내거나 기록을 고칠 때 쓴다. */
    @PostMapping(BASE + "/{id}/reopen")
    PrivacyIncident reopen(@PathVariable long id, @Valid @RequestBody ReopenRequest body) {
        return incidents.reopen(id, body.version());
    }

    /**
     * 메일 통지 경로.
     *
     * @param key
     *            경로 키
     * @param label
     *            경로 이름
     * @param group
     *            닿는 무리
     * @param path
     *            보내기 API의 주소 형식({@code {id}}에 사고 id)
     */
    public record ChannelView(String key, String label, Group group, String path) {
    }

    /**
     * 법정 값. 저장한 사고의 기한과 신고 대상 여부는 {@link PrivacyIncident}에 있고, 이 값은 저장하기 전의 입력을 확인하는 데 쓴다.
     *
     * @param noticeDeadlineHours
     *            정보주체 통지 기한(시간, 시행령 제39조 ①)
     * @param reportDeadlineHours
     *            보호위원회 신고 기한(시간, 시행령 제40조 ①)
     * @param intrusionReportDeadlineHours
     *            침해사고 신고 기한(시간, 정보통신망법 제48조의3 ①)
     * @param reportMinSubjects
     *            이만큼 이상이면 보호위원회 신고 대상(시행령 제40조 ① 1호)
     * @param postingMinDays
     *            홈페이지 게시의 최소 일수(시행령 제39조 ③)
     * @param retentionYears
     *            종결한 사고의 기록을 두는 해 수(사이트가 고른 값). 지나면 자동으로 파기된다
     */
    public record IncidentProfile(long noticeDeadlineHours, long reportDeadlineHours, long intrusionReportDeadlineHours,
            int reportMinSubjects, int postingMinDays, int retentionYears) {
    }

    /**
     * 사고 열기·고치기 요청. 각 값의 뜻은 {@link PrivacyIncidents.IncidentForm}.
     *
     * @param title
     *            제목
     * @param kind
     *            유출·분실·도난 등
     * @param knownAt
     *            안 때
     * @param breachConfirmedAt
     *            유출 가능성으로 적은 사고에서 유출을 확인한 때
     * @param knownHow
     *            어떻게 알았는지
     * @param occurredNote
     *            언제 어떻게 일어났는지
     * @param affectedGroups
     *            닿은 무리
     * @param subjectEstimate
     *            정보주체 수(어림)
     * @param sensitiveOrUnique
     *            민감정보·고유식별정보가 들었는지
     * @param externalIntrusion
     *            외부의 불법 접근인지
     * @param reportStatus
     *            신고
     * @param reportedAt
     *            신고한 때
     * @param reportNote
     *            신고의 메모
     * @param intrusionReportStatus
     *            침해사고 신고
     * @param intrusionReportedAt
     *            침해사고 신고한 때
     * @param intrusionReportNote
     *            침해사고 신고의 메모
     * @param lateReason
     *            기한을 넘긴 까닭
     * @param intrusionIncidentId
     *            연결할 침해사고 기록(열 때만 본다. 이미 있는 사고는 침해사고 기록의 API가 연결한다)
     * @param version
     *            버전(고칠 때)
     */
    public record IncidentRequest(@Nullable @Size(max = 200) String title, @Nullable IncidentKind kind,
            @Nullable Instant knownAt, @Nullable Instant breachConfirmedAt,
            @Nullable @Size(max = 1000) String knownHow,
            @Nullable @Size(max = 2000) String occurredNote, @Nullable List<Group> affectedGroups,
            @Nullable Integer subjectEstimate, @Nullable Answer sensitiveOrUnique, @Nullable Answer externalIntrusion,
            @Nullable ReportStatus reportStatus, @Nullable Instant reportedAt,
            @Nullable @Size(max = 1000) String reportNote, @Nullable IntrusionReportStatus intrusionReportStatus,
            @Nullable Instant intrusionReportedAt, @Nullable @Size(max = 1000) String intrusionReportNote,
            @Nullable @Size(max = 1000) String lateReason, @Nullable Long intrusionIncidentId, long version) {

        PrivacyIncidents.IncidentForm toForm() {
            return new PrivacyIncidents.IncidentForm(title, kind, knownAt, breachConfirmedAt, knownHow, occurredNote,
                    affectedGroups,
                    subjectEstimate, sensitiveOrUnique, externalIntrusion, reportStatus, reportedAt, reportNote,
                    intrusionReportStatus, intrusionReportedAt, intrusionReportNote, lateReason);
        }
    }

    /**
     * 직접 알림·홈페이지 게시의 기록 요청.
     *
     * @param channel
     *            {@code MANUAL} / {@code POSTING}
     * @param noticedAt
     *            실제로 알린 때(게시는 시작한 때)
     * @param audience
     *            닿은 무리
     * @param recipientCount
     *            직접 알린 사람 수
     * @param manualMethod
     *            직접 알린 방법
     * @param postingLocation
     *            게시 주소
     * @param postingUntil
     *            게시 끝
     * @param source
     *            알린 글이 이 화면의 통지문인지 다른 글인지
     * @param variant
     *            통지문이면 그 대상
     * @param draftVersion
     *            통지문이면 화면이 읽은 버전
     * @param kind
     *            다른 글이면 통지의 종류
     * @param purpose
     *            다른 글이고 추가 통지면 그 목적
     * @param text
     *            다른 글이면 알린 글 전체
     * @param version
     *            화면이 읽은 사고의 버전
     */
    public record ManualNoticeRequest(@Nullable String channel, @Nullable Instant noticedAt,
            @Nullable @Size(max = 200) String audience, @Nullable Integer recipientCount,
            @Nullable @Size(max = 500) String manualMethod, @Nullable @Size(max = 500) String postingLocation,
            @Nullable LocalDate postingUntil, IncidentNoticeDrafts.@Nullable TextSource source,
            @Nullable String variant, @Nullable Long draftVersion, @Nullable NoticeKind kind,
            @Nullable NoticePurpose purpose, @Nullable String text, long version) {
    }

    /**
     * 종결 요청.
     *
     * @param mitigation
     *            피해를 줄이려고 한 조치
     * @param lateReason
     *            기한을 넘긴 까닭
     * @param noticeCoverageConfirmed
     *            메일 통지가 없는 유출 대상에게도 직접 알림이나 게시로 알렸다고 확인했는지. 그런 대상이 있을 때만 꼭 있다
     * @param possibilityResultConfirmed
     *            유출 가능성만 알린 사람에게 결과를 알렸거나 알릴 결과가 없다고 확인했는지. 그런 사람이 남았을 수 있을 때만 꼭 있다
     * @param failedMailCount
     *            확인할 때 화면에 보인, 전송하지 못한 이메일의 수. 그 사이에 더 실패했으면 409다
     * @param version
     *            버전
     */
    public record CloseRequest(@Nullable @Size(max = 2000) String mitigation,
            @Nullable @Size(max = 1000) String lateReason, @Nullable Boolean noticeCoverageConfirmed,
            @Nullable Boolean possibilityResultConfirmed, @Nullable Integer failedMailCount, long version) {
    }

    /**
     * 다시 열기 요청.
     *
     * @param version
     *            버전
     */
    public record ReopenRequest(long version) {
    }
}
