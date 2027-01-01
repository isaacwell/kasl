package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.PrivacyInputs.optionalText;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.require;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.requireText;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.internal.Sha256;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Answer;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeContent;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import dev.isaacwell.kasl.privacy.PrivacyIncident.ReportStatus;
import dev.isaacwell.kasl.privacy.internal.PrivacyAuditAction;
import dev.isaacwell.kasl.privacy.internal.PrivacyIncidentRepository.IncidentValues;
import dev.isaacwell.kasl.privacy.internal.PrivacyIncidentRepository;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 유출 사고 대응 (개인정보 보호법 제34조, 시행령 제39~40조, 정보통신망법 제48조의3).
 *
 * <p>
 * 신고와 기한은 사고에 딸리고, 한 사고에 먼저 통지·추가 통지·게시가 여럿 생긴다(시행령 제39조 ②). 사고를 열 때 안 때, 알게 된 경위, 민감정보·고유식별정보와 외부 불법 접근 여부(기본값 없음, 모름은
 * 예)를 받는다. 신고가 필요한지는 시행령 제40조 ① 1~3호로 계산하고, 필요하면 "신고 대상 아님"을 받지 않는다. 통지는 메일 채널({@link IncidentNoticeChannel})과 직접
 * 알림·홈페이지 게시(30일 이상)로 적는다.
 */
@ModuleApi
public class PrivacyIncidents {

    /** 신고를 하지 않은 사고를 다시 알리는 간격 (KASL 값). */
    public static final Duration ALERT_INTERVAL = Duration.ofHours(6);

    /** 전송이 늦어지는 통지 이메일을 통지 기한의 얼마 전부터 알리는지. 다른 방법(문자, 전화, 서면)으로 알릴 시간을 남긴다. */
    private static final Duration MAIL_DELAY_NOTICE = Duration.ofHours(24);

    /** 통지 이메일을 보내기 시작한 지 이만큼 지나도 전송 중인 것이 있으면 늦어지는 것으로 본다. */
    private static final Duration MAIL_DELAYED_AFTER = Duration.ofHours(1);

    /** 운영 알림 메일의 종류. */
    public static final String ALERT_KIND = "privacy-incident-report";

    /** 개인정보 유출을 신고하는 개인정보 포털(표준 개인정보 보호지침 제28조 ③). 화면의 주소는 프론트의 {@code official-sites.ts}에 있다. */
    private static final String BREACH_REPORT_SITE = "https://www.privacy.go.kr";

    /** 침해사고를 신고하는 한국인터넷진흥원 보호나라. */
    private static final String INTRUSION_REPORT_SITE = "https://www.boho.or.kr";

    private final PrivacyIncidentRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate transaction;

    private final Supplier<PrivacyHoldLinks> holds;

    private final BooleanSupplier sensitiveOrganization;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Supplier<List<IncidentNoticeChannel>> channels;

    private final Clock clock;

    private final PrivacyIncidentRepository.ReportRule rule = new PrivacyIncidentRepository.ReportRule() {

        @Override
        public boolean required(IncidentKind kind, Answer sensitive, Answer intrusion, int subjects) {
            return reportRequired(kind, sensitive, intrusion, subjects);
        }

        @Override
        public int awaitingResult(List<PrivacyIncident.Notice> notices) {
            return PrivacyIncidents.this.awaitingResult(notices);
        }

        @Override
        public int untoldFailedMails(List<PrivacyIncident.Notice> notices, IncidentStatus status) {
            return PrivacyIncident.untoldFailedMails(notices, status, channels.get()
                    .stream()
                    .collect(Collectors.toMap(IncidentNoticeChannel::key, IncidentNoticeChannel::group)));
        }
    };

    /** 처리를 마친 기록을 두는 기간: 사이트가 고른 값 ({@code kasl.legal.records-retention-years}). */
    private final Period retention;

    /**
     * @param repository
     *            사고와 통지의 저장소
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param transaction
     *            트랜잭션
     * @param holds
     *            보류에 묻는 자리. 쓸 때마다 꺼낸다
     * @param sensitiveOrganization
     *            회원 사실이 민감정보인 사이트인지. 참이면 한 명이라도 신고한다
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다
     * @param channels
     *            메일 통지 경로(켠 모듈의 것). 쓸 때마다 꺼낸다
     * @param retention
     *            처리를 마친 기록을 두는 기간(사이트가 고른 값)
     * @param clock
     *            현재 시각의 출처
     */
    public PrivacyIncidents(PrivacyIncidentRepository repository, AuditLog auditLog,
            AuditContextProvider contextProvider,
            TransactionTemplate transaction, Supplier<PrivacyHoldLinks> holds, BooleanSupplier sensitiveOrganization,
            @Nullable RepeatedOpsAlerts opsAlerts, Supplier<List<IncidentNoticeChannel>> channels, Period retention,
            Clock clock) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.transaction = transaction;
        this.holds = holds;
        this.sensitiveOrganization = sensitiveOrganization;
        this.opsAlerts = opsAlerts;
        this.channels = channels;
        this.retention = retention;
        this.clock = clock;
    }

    /** 처리를 마친 기록을 두는 해 수: 사이트가 고른 값. 화면이 자동 파기까지의 기간을 보인다. */
    public int retentionYears() {
        return retention.getYears();
    }

    // ---- 조회 ----

    /** 사고 하나(통지 포함). */
    public Optional<PrivacyIncident> find(long id) {
        return repository.find(id, rule);
    }

    /** 사고 목록(안 때 최근 것부터, 통지 포함). */
    public List<PrivacyIncident> list(long offset, int limit) {
        return repository.list(offset, limit, rule);
    }

    /** 사고의 전체 수. */
    public long count() {
        return repository.count();
    }

    /**
     * 열린 사고를 찾는다. 채널이 보내기 전에 부른다.
     *
     * @throws NotFoundException
     *             없는 사고(404)
     * @throws ConflictException
     *             종결한 사고(409)
     */
    public PrivacyIncident requireOpen(long id) {
        PrivacyIncident incident = find(id).orElseThrow(NotFoundException::new);
        if (incident.status() != IncidentStatus.OPEN) {
            throw new ConflictException("kasl.privacy.error.incident-closed");
        }
        return incident;
    }

    /**
     * 그 사고가 보호위원회 신고 대상인지 (제34조 ④, 시행령 제40조 ① 1~3호). 신고는 개인정보가 유출된 것을 알았을 때의 의무라, 유출 가능성만 있는 동안에는 신고 대상이 아니다. 유출이면: 운영
     * 주체가 민감정보를 다루거나, 민감·고유식별정보가 들었거나(모름 포함), 외부 불법 접근에 의한 것이거나(모름 포함), 정보주체가 1,000명 이상이다.
     */
    public boolean reportRequired(IncidentKind kind, Answer sensitive, Answer intrusion, int subjects) {
        return kind == IncidentKind.BREACH && (sensitiveOrganization.getAsBoolean() || sensitive != Answer.NO
                || intrusion != Answer.NO || subjects >= ComplianceDefaults.PERSONAL_DATA_BREACH_REPORT_MIN_SUBJECTS);
    }

    /** 사고의 지금 값으로 신고 대상인지. */
    public boolean reportRequired(PrivacyIncident incident) {
        return reportRequired(incident.kind(), incident.sensitiveOrUnique(), incident.externalIntrusion(),
                incident.tally()
                        .subjects());
    }

    // ---- 열기와 고치기 ----

    /**
     * 사고를 연다. 감사 로그 {@code privacy.incident.open}.
     *
     * @throws InvalidInputException
     *             빠진 값, 앞날의 안 때, 신고 기록이 맞지 않을 때(400)
     */
    public PrivacyIncident open(IncidentForm form) {
        return open(form, null);
    }

    /**
     * 침해사고 기록에 이어서 사고를 연다. 침해사고 신고는 침해사고 기록에서 관리하므로 입력의 신고 값은 사용하지 않는다. 감사 로그 {@code privacy.incident.open},
     * {@code privacy.incident.intrusion-link}.
     *
     * @param intrusionIncidentId
     *            연결할 침해사고 기록. {@code null}이면 {@link #open(IncidentForm)}과 같다
     * @throws InvalidInputException
     *             맞지 않는 값, 외부 불법 접근이 "아니요"일 때(400)
     * @throws ConflictException
     *             침해사고 기록이 없거나 종결했을 때(409)
     */
    public PrivacyIncident open(IncidentForm form, @Nullable Long intrusionIncidentId) {
        Instant now = clock.instant();
        boolean linked = intrusionIncidentId != null;
        IncidentValues checked = check(form, now, null, linked);
        if (linked && checked.intrusion() == Answer.NO) {
            throw InvalidInputException.of("externalIntrusion", "kasl.privacy.error.externalIntrusion-linked");
        }
        AuditActor actor = contextProvider.current()
                .actor();
        Long id = transaction.execute(status -> {
            if (intrusionIncidentId != null && !repository.lockOpenIntrusion(intrusionIncidentId)) {
                throw new ConflictException("kasl.privacy.error.intrusion-incident-closed");
            }
            long created = repository.insert(checked, intrusionIncidentId, PrivacyInputs.adminId(actor), repository
                    .recorderName(actor), now);
            auditLog.record(entry(PrivacyAuditAction.INCIDENT_OPEN, created, checked).build());
            if (intrusionIncidentId != null) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_INTRUSION_LINK)
                        .target(PrivacyFeature.INCIDENT_TYPE, created)
                        .detail("intrusion_incident", intrusionIncidentId)
                        .build());
            }
            return created;
        });
        return find(require(id, "id")).orElseThrow();
    }

    /**
     * 열린 사고의 기록을 고친다(신고 기록 포함). 보호위원회·침해사고 신고 기록이 바뀌면 그 감사 기록도 따로 남긴다.
     *
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않을 때(409)
     */
    public PrivacyIncident update(long id, IncidentForm form, long version) {
        PrivacyIncident existing = requireOpen(id);
        Instant now = clock.instant();
        IncidentValues checked = check(form, now, existing, existing.intrusionIncidentId() != null);
        Instant firstNotice = existing.firstNoticeAt();
        if (firstNotice != null && checked.knownAt()
                .isAfter(firstNotice)) {
            // 알기 전에 알릴 수는 없다: 통지를 적을 때의 검사와 같은 규칙이다
            throw InvalidInputException.of("knownAt", "kasl.privacy.error.knownAt-after-notice");
        }
        AuditActor actor = contextProvider.current()
                .actor();
        transaction.executeWithoutResult(status -> {
            int updated = repository.update(id, version, checked, repository.recorderName(actor), now);
            if (updated == 0) {
                throw new ConflictException();
            }
            auditLog.record(entry(PrivacyAuditAction.INCIDENT_UPDATE, id, checked).build());
            if (existing.reportStatus() != checked.reportStatus() || !Objects.equals(existing
                    .reportedAt(), checked.reportedAt())) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_REPORT)
                        .target(PrivacyFeature.INCIDENT_TYPE, id)
                        .detail("report_status", checked.reportStatus()
                                .name())
                        .detail("reported_at", checked.reportedAt() == null
                                ? null
                                : checked.reportedAt()
                                        .toString())
                        .detail("note_recorded", checked.reportNote() != null)
                        .build());
            }
            if (existing.intrusionReportStatus() != checked.intrusionStatus() || !Objects.equals(existing
                    .intrusionReportedAt(), checked.intrusionReportedAt())) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_INTRUSION_REPORT)
                        .target(PrivacyFeature.INCIDENT_TYPE, id)
                        .detail("intrusion_report_status", checked.intrusionStatus() == null
                                ? null
                                : checked.intrusionStatus()
                                        .name())
                        .detail("intrusion_reported_at", checked.intrusionReportedAt() == null
                                ? null
                                : checked.intrusionReportedAt()
                                        .toString())
                        .build());
            }
        });
        return find(id).orElseThrow();
    }

    /**
     * 직접 알림(메일·문자·전화·서면)이나 홈페이지 게시를 적는다. 통지의 때는 적은 때가 아니라 실제로 알린 때(게시는 시작한 때)다: 72시간 안에 알렸는지(시행령 제39조 ①)를 그때로 따진다. 게시는
     * 시작한 날(한국 날짜)부터 30일 이상이다(시행령 제39조 ③, 제39조의3 ④). 감사 로그 {@code privacy.incident.notice}.
     *
     * @param record
     *            알린 글({@link IncidentNoticeDrafts#recordManual}이 만든다). 저장하는 트랜잭션 안에서 꺼낸다
     * @param version
     *            화면이 읽은 사고의 버전. 그 뒤에 다른 통지나 수정이 있었으면 적지 않는다: 같은 통지를 두 번 적지 않는다
     * @throws InvalidInputException
     *             글·방법·알린 때·게시 기간이 맞지 않을 때(400)
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않는 사고(409)
     */
    PrivacyIncident recordNotice(long id, ManualNotice notice, Supplier<NoticeRecord> record, long version) {
        PrivacyIncident incident = requireOpen(id);
        String channel = require(notice.channel(), "channel");
        if (!"MANUAL".equals(channel) && !"POSTING".equals(channel)) {
            throw InvalidInputException.of("channel", "kasl.privacy.error.channel");
        }
        Instant noticedAt = notice.noticedAt();
        if (noticedAt == null || noticedAt.isAfter(clock.instant()) || noticedAt.isBefore(incident.knownAt())) {
            throw InvalidInputException.of("noticedAt", "MANUAL".equals(channel)
                    ? "kasl.privacy.error.noticedAt"
                    : "kasl.privacy.error.noticedAt-posting");
        }
        String method = null;
        String location = null;
        LocalDate from = null;
        LocalDate until = null;
        Integer count = notice.recipientCount();
        if ("MANUAL".equals(channel)) {
            method = requireText(notice.manualMethod(), "manualMethod", 500);
            if (count != null && count < 0) {
                throw InvalidInputException.of("recipientCount", "kasl.privacy.error.recipientCount");
            }
        } else {
            location = requireText(notice.postingLocation(), "postingLocation", 500);
            from = LocalDate.ofInstant(noticedAt, KstTime.ZONE);
            until = require(notice.postingUntil(), "postingUntil");
            if (until.isBefore(from.plus(ComplianceDefaults.PERSONAL_DATA_BREACH_POSTING_MIN))) {
                throw InvalidInputException.of("postingUntil", "kasl.privacy.error.posting-min");
            }
            count = null;
        }
        String audience = optionalText(notice.audience(), "audience", 200);
        String checkedMethod = method;
        String checkedLocation = location;
        LocalDate checkedFrom = from;
        LocalDate checkedUntil = until;
        Integer checkedCount = count;
        transaction.executeWithoutResult(status -> {
            NoticeRecord written = record.get();
            claimNotice(id, version);
            insertNotice(id, written, channel, audience, checkedCount, null, null, checkedMethod, checkedLocation,
                    checkedFrom, checkedUntil, noticedAt, null);
        });
        return find(id).orElseThrow();
    }

    /**
     * 메일 채널이 보낸 통지를 사고에 적는다. 통지의 때는 보낸 지금이다. 채널이 보내는 트랜잭션 안에서, 메일을 발송 대기에 넣기 전에 부른다: 버전이 맞지 않으면 예외로 트랜잭션이 되돌아가 메일이 나가지
     * 않는다. 감사 로그 {@code privacy.incident.notice}.
     *
     * @param version
     *            화면이 읽은 사고의 버전. 그 뒤에 다른 통지나 수정이 있었으면 보내지 않는다: 두 번 누르거나 두 사람이 함께 눌러도 같은 통지가 두 번 나가지 않는다
     * @return 통지 기록의 id(채널의 받은 사람 표가 가리킨다)
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않는 사고(409)
     */
    public long recordChannelNotice(long incidentId, ChannelNotice notice, long version) {
        requireOpen(incidentId);
        claimNotice(incidentId, version);
        return insertNotice(incidentId, notice.record(), notice.channel(), notice.audience(), notice.recipientCount(),
                notice.unknownContactCount(), notice.people(), null, null, null, null, clock.instant(),
                notice.mailBatchId());
    }

    /** 사고의 버전을 올려 이 통지의 자리를 잡는다. 함께 들어온 요청은 앞의 트랜잭션이 끝나기를 기다렸다가 버전이 달라 409가 된다. */
    private void claimNotice(long incidentId, long version) {
        if (repository.claimNotice(incidentId, version) == 0) {
            throw new ConflictException();
        }
    }

    private long insertNotice(long incidentId, NoticeRecord record, String channel, @Nullable String audience,
            @Nullable Integer count, @Nullable Integer unknown, @Nullable NoticePeople people, @Nullable String method,
            @Nullable String location, @Nullable LocalDate from, @Nullable LocalDate until, Instant noticedAt,
            @Nullable Long mailBatchId) {
        AuditActor actor = contextProvider.current()
                .actor();
        NoticePurpose purpose = record.purpose();
        long noticeId = repository.insertNotice(incidentId, record, channel, audience, count, unknown, people, method,
                location, from, until, PrivacyInputs.adminId(actor), repository.recorderName(actor), noticedAt,
                mailBatchId);
        auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_NOTICE)
                .target(PrivacyFeature.INCIDENT_TYPE, incidentId)
                .detail("notice_id", noticeId)
                .detail("kind", record.kind()
                        .name())
                .detail("purpose", purpose == null ? null : purpose.name())
                .detail("channel", channel)
                .detail("variant", record.variant())
                .detail("locales", List.copyOf(record.contents()
                        .keySet()))
                .detail("content_hash", record.contentHash())
                .detail("draft_version", record.draftVersion())
                .detail("noticed_at", noticedAt.toString())
                .detail("recipients", count)
                .detail("first_noticed", people == null ? null : people.firstNoticed())
                .detail("first_breach_noticed", people == null ? null : people.firstBreachNoticed())
                .detail("unknown_contacts", unknown)
                .detail("posting_from", from == null ? null : from.toString())
                .detail("posting_until", until == null ? null : until.toString())
                .build());
        return noticeId;
    }

    /**
     * 그 무리의 메일 경로로 보낸 통지가 없는 유출 대상. 한 통도 전송되지 못한 통지는 보내지 않은 것으로 본다. 그 무리의 경로가 이 사이트에 없어도(그 밖의 사람 등) 든다. 직접 알림과 게시는 어느
     * 무리에게 닿았는지 셈할 수 없어 보지 않는다.
     */
    public List<Group> groupsWithoutMailNotice(PrivacyIncident incident) {
        Set<String> noticed = incident.notices()
                .stream()
                .filter(notice -> !notice.undelivered())
                .map(PrivacyIncident.Notice::channel)
                .collect(Collectors.toSet());
        Set<Group> reached = channels.get()
                .stream()
                .filter(channel -> noticed.contains(channel.key()))
                .map(IncidentNoticeChannel::group)
                .collect(Collectors.toSet());
        return incident.affectedGroups()
                .stream()
                .filter(group -> !reached.contains(group))
                .toList();
    }

    /**
     * 알렸다는 기록이 하나도 없는 정보주체가 남았는지: 직접 알림도 게시도 없는데 메일 통지가 없는 유출 대상이 있거나, 연락처를 몰라 메일을 보내지 못한 사람이 있다. 해당 정보주체 모두에게 알려야
     * 하고(제34조 ①), 연락처를 모르면 30일 이상 게시로 갈음한다(시행령 제39조 ③).
     */
    private boolean noticeMissing(PrivacyIncident incident) {
        return !incident.noticedOutsideMail() && (incident.unknownContactCount() > 0 || !groupsWithoutMailNotice(
                incident).isEmpty());
    }

    /**
     * 유출 가능성을 이메일로 받고 결과는 받지 못한 사람 수. 받은 사람의 표를 가진 경로에 지금의 수를 묻는다: 탈퇴하거나 파기되어 더 알릴 수 없는 사람은 빠지고, 나중에 전송에 실패한 통지도 바로
     * 반영된다. 한 통도 전송되지 못한 통지는 받은 것으로 보지 않는다.
     */
    private int awaitingResult(List<PrivacyIncident.Notice> notices) {
        if (notices.stream()
                .noneMatch(notice -> notice.possibilityWording() && notice.people() != null)) {
            return 0;
        }
        int awaiting = 0;
        for (IncidentNoticeChannel channel : channels.get()) {
            List<PrivacyIncident.Notice> delivered = notices.stream()
                    .filter(notice -> channel.key()
                            .equals(notice.channel()) && !notice.undelivered())
                    .toList();
            List<Long> possibility = delivered.stream()
                    .filter(PrivacyIncident.Notice::possibilityWording)
                    .map(PrivacyIncident.Notice::id)
                    .toList();
            if (!possibility.isEmpty()) {
                awaiting += channel.awaitingResult(possibility, delivered.stream()
                        .filter(notice -> notice.kind()
                                .result())
                        .map(PrivacyIncident.Notice::id)
                        .toList());
            }
        }
        return awaiting;
    }

    /** 통지 경로마다 닿는 무리. 이 사이트에 없는 경로는 들어 있지 않다. */
    Map<String, Group> channelGroups() {
        return channels.get()
                .stream()
                .collect(Collectors.toMap(IncidentNoticeChannel::key, IncidentNoticeChannel::group));
    }

    /** 유출 가능성을 알린 뒤 유출을 확인했는데 유출 통지를 하지 않았거나, 유출 가능성을 알린 사람 가운데 결과를 알리지 않은 사람이 남았는지. */
    private static boolean breachNoticeMissing(PrivacyIncident incident) {
        return incident.breachNoticeDeadline() != null && (incident.firstBreachNoticeAt() == null || incident.tally()
                .resultMissing());
    }

    /**
     * 사고를 종결한다. 해당 정보주체 모두에게 알렸고(제34조 ①), 신고가 "아직 안 함"이 아니고, 피해 최소화 조치(제34조 ③)를 적어야 한다. 메일 통지가 없는 유출 대상은 직접 알림이나 게시로
     * 알렸는지, 전송에 실패한 이메일을 받을 사람에게 다시 알렸는지 관리자가 확인한다. 유출 가능성을 알린 뒤 유출을 확인했으면 유출 통지도 있어야 한다. 첫 통지나 유출을 확인한 뒤의 유출 통지, 신고가
     * 기한을 넘겼으면 그 까닭이 꼭 있다(시행령 제39조 ① 단서, 제40조 ① 단서). 감사 로그 {@code privacy.incident.close}.
     *
     * <p>
     * 전송 중인 통지 이메일이 남아 있어도 종결할 수 있다: 메일 서비스가 며칠 멈춰도 관리자가 기다리지 않는다. 종결한 뒤 실패하면 {@link #due()}가 알린다.
     *
     * @param coverageConfirmed
     *            메일 통지가 없는 유출 대상과 전송에 실패한 이메일을 받을 사람에게도 알렸다고 확인했는지. 그런 대상과 실패가 없으면 보지 않는다
     * @param resultConfirmed
     *            유출 가능성을 알린 사람 가운데 결과(유출 통지나 유출되지 않음 통지)를 이메일로 받지 못한 사람에게도 결과를 알렸거나, 확인되지 않아 알릴 결과가 없다고 확인했는지. 그런 사람이
     *            없으면 보지 않는다
     * @param failedMailsSeen
     *            확인할 때 화면에 보인, 전송하지 못한 이메일의 수. 그 사이에 더 실패했으면 확인한 것으로 보지 않는다. {@code null}이면 비교하지 않는다
     * @throws InvalidInputException
     *             조치·까닭·확인이 없을 때(400)
     * @throws ConflictException
     *             알리지 않은 대상이나 신고가 남았거나, 버전이나 전송 실패의 수가 맞지 않을 때(409)
     */
    public PrivacyIncident close(long id, @Nullable String mitigation, @Nullable String lateReason,
            boolean coverageConfirmed, boolean resultConfirmed, @Nullable Integer failedMailsSeen, long version) {
        PrivacyIncident existing = requireOpen(id);
        String checkedMitigation = requireText(mitigation, "mitigation", 1000);
        Instant firstNotice = existing.firstNoticeAt();
        if (firstNotice == null) {
            throw new ConflictException("kasl.privacy.error.close-no-notice");
        }
        if (noticeMissing(existing)) {
            throw new ConflictException("kasl.privacy.error.close-groups-unnotified");
        }
        if (existing.breachNoticeDeadline() != null && existing.firstBreachNoticeAt() == null) {
            throw new ConflictException("kasl.privacy.error.close-breach-unnotified");
        }
        if (existing.reportMissing()) {
            throw new ConflictException(existing.reportStatus() == ReportStatus.PENDING
                    ? "kasl.privacy.error.close-report-pending"
                    : "kasl.privacy.error.close-report-required");
        }
        IntrusionReportStatus intrusion = existing.intrusionReportStatus();
        if (existing.intrusionReportExpected() && (intrusion == null
                || intrusion == IntrusionReportStatus.PENDING)) {
            throw new ConflictException("kasl.privacy.error.close-intrusion-pending");
        }
        String late = optionalText(lateReason, "lateReason", 500);
        if (late == null) {
            late = existing.lateReason();
        }
        String lateMessage = lateMessage(existing, firstNotice);
        boolean wasLate = lateMessage != null;
        if (lateMessage != null && late == null) {
            throw InvalidInputException.of("lateReason", lateMessage);
        }
        List<Group> withoutMail = groupsWithoutMailNotice(existing);
        int failed = existing.failedMailCount();
        if (failedMailsSeen != null && failedMailsSeen != failed) {
            // 확인을 청하는 글이 지금의 수를 말하도록 화면을 먼저 새로 읽게 한다
            throw new ConflictException();
        }
        boolean confirmNeeded = !withoutMail.isEmpty() || failed > 0;
        if (confirmNeeded && !coverageConfirmed) {
            throw InvalidInputException.of("noticeCoverageConfirmed", "kasl.privacy.error.close-coverage");
        }
        NoticeTally tally = existing.tally();
        boolean resultUnconfirmed = tally.resultUnconfirmed();
        if (resultUnconfirmed && !resultConfirmed) {
            throw InvalidInputException.of("possibilityResultConfirmed", "kasl.privacy.error.close-result");
        }
        int pending = existing.pendingMailCount();
        String checkedLate = late;
        boolean lateClose = wasLate;
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            int updated = repository.close(id, version, checkedMitigation, checkedLate, repository.recorderName(
                    contextProvider.current()
                            .actor()),
                    now);
            if (updated == 0) {
                throw new ConflictException();
            }
            for (PrivacyIncident.Notice notice : existing.notices()) {
                PrivacyIncident.MailDelivery mail = notice.mail();
                if (mail != null && mail.failed() > 0) {
                    repository.confirmFailedMails(notice.id(), mail.failed());
                }
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_CLOSE)
                    .target(PrivacyFeature.INCIDENT_TYPE, id)
                    .detail("notices", existing.notices()
                            .size())
                    .detail("late", lateClose)
                    .detail("groups_without_mail_notice", withoutMail.stream()
                            .map(Enum::name)
                            .toList())
                    .detail("failed_mails", failed == 0 ? null : failed)
                    .detail("pending_mails", pending == 0 ? null : pending)
                    .detail("coverage_confirmed", confirmNeeded ? true : null)
                    .detail("least_people", tally.leastPeople())
                    .detail("most_people", tally.mostPeople())
                    .detail("awaiting_result", resultUnconfirmed ? tally.awaitingResult() : null)
                    .detail("result_confirmed", resultUnconfirmed ? true : null)
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 종결한 사고를 다시 연다. 종결한 뒤에 추가로 확인되는 내용은 확인되는 즉시 통지해야 하고(시행령 제39조 ②), 유출이 아님을 확인하면 그것도 통지해야 한다(제39조의3 ③). 조치와 늦은 까닭은 남겨
     * 다시 종결할 때 쓴다. 보관 기간은 다시 종결한 때부터 센다. 감사 로그 {@code privacy.incident.reopen}.
     *
     * @throws NotFoundException
     *             없는 사고(404)
     * @throws ConflictException
     *             종결하지 않았거나 버전이 맞지 않는 사고(409)
     */
    public PrivacyIncident reopen(long id, long version) {
        PrivacyIncident existing = find(id).orElseThrow(NotFoundException::new);
        Instant closedAt = existing.closedAt();
        if (closedAt == null) {
            throw new ConflictException("kasl.privacy.error.reopen-open");
        }
        Instant now = clock.instant();
        AuditActor actor = contextProvider.current()
                .actor();
        transaction.executeWithoutResult(status -> {
            if (repository.reopen(id, version, repository.recorderName(actor), now) == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_REOPEN)
                    .target(PrivacyFeature.INCIDENT_TYPE, id)
                    .detail("closed_at", closedAt.toString())
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 기한을 넘긴 것이 있으면 늦은 까닭을 요구하는 문구, 없으면 {@code null}. 법이 인정하는 까닭이 다르므로 좁게 인정하는 것부터 고른다: 신고(시행령 제40조 ① 단서)와 유출 가능성
     * 통지(제39조의3 ① 단서)는 천재지변이나 그 밖에 부득이한 사유만이고, 유출 통지(제39조 ① 단서)는 유출의 확산을 막으려는 긴급한 조치도 된다.
     */
    private static @Nullable String lateMessage(PrivacyIncident incident, Instant firstNotice) {
        if (late(incident.reportedAt(), incident.reportDeadline())) {
            return "kasl.privacy.error.lateReason-report";
        }
        boolean firstLate = late(firstNotice, incident.noticeDeadline());
        Instant firstBreach = incident.firstBreachNoticeAt();
        if (firstLate && (firstBreach == null || firstNotice.isBefore(firstBreach))) {
            return "kasl.privacy.error.lateReason-possibility";
        }
        if (firstLate || late(firstBreach, incident.breachNoticeDeadline())) {
            return "kasl.privacy.error.lateReason-breach";
        }
        return late(incident.intrusionReportedAt(), incident.intrusionReportDeadline())
                ? "kasl.privacy.error.lateReason-intrusion"
                : null;
    }

    private static boolean late(@Nullable Instant done, @Nullable Instant deadline) {
        return done != null && deadline != null && done.isAfter(deadline);
    }

    // ---- 점검 알림 ----

    /**
     * 열린 사고의 기한 요약: 알렸다는 기록이 없는 정보주체가 남은 사고의 72시간, 유출 가능성을 알린 뒤 유출을 확인했는데 유출 통지를 하지 않은 사고의 확인한 때부터 72시간, 보호위원회 신고를 아직 안
     * 한 유출 사고, 침해사고 신고를 아직 안 했거나 고르지 않은 사고. 통지 이메일을 발송 대기에 넣었어도 메일 서비스의 한도나 장애로 전송이 늦어지면 기한 전에 닿지 않을 수 있어, 전송 중인 이메일이
     * 남은 사고도 따로 센다. 끝내 전송하지 못한 이메일이 있는데 다른 방법으로 알린 기록이 없는 사고도 센다. 전송 중인 이메일은 종결한 뒤에 늦어지거나 실패할 수 있어, 이 둘은 종결한 사고도 본다.
     */
    public Due due() {
        Instant now = clock.instant();
        int noticeSoon = 0;
        int noticeOverdue = 0;
        Instant noticeEarliest = null;
        int mailDelayed = 0;
        Instant mailDelayedEarliest = null;
        int mailFailed = 0;
        int reportPending = 0;
        int reportOverdue = 0;
        Instant reportEarliest = null;
        int intrusionPending = 0;
        int intrusionOverdue = 0;
        Instant intrusionEarliest = null;
        for (PrivacyIncident incident : openIncidents()) {
            boolean unnoticed = incident.firstNoticeAt() == null || noticeMissing(incident);
            Instant breachDeadline = incident.breachNoticeDeadline();
            if (unnoticed || (breachDeadline != null && breachNoticeMissing(incident))) {
                Instant deadline = unnoticed || breachDeadline == null ? incident.noticeDeadline() : breachDeadline;
                if (deadline.isBefore(now)) {
                    noticeOverdue++;
                } else {
                    noticeSoon++;
                }
                noticeEarliest = earlier(noticeEarliest, deadline);
            } else if (incident.untoldFailedMails() > 0) {
                // 통지하지 않은 대상이 있다고 이미 알린 사고는 거듭 알리지 않는다
                mailFailed++;
            }
            if (mailDelayed(incident, now)) {
                mailDelayed++;
                mailDelayedEarliest = earlier(mailDelayedEarliest, mailDeadline(incident));
            }
            Instant reportDeadline = incident.reportDeadline();
            // 유출 가능성만 있는 동안에는 신고 기한이 없다
            if (reportDeadline != null && incident.reportMissing()) {
                if (reportDeadline.isBefore(now)) {
                    reportOverdue++;
                } else {
                    reportPending++;
                }
                reportEarliest = earlier(reportEarliest, reportDeadline);
            }
            IntrusionReportStatus intrusion = incident.intrusionReportStatus();
            Instant deadline = incident.intrusionReportDeadline();
            // 침해사고 기록과 연결한 사고의 신고는 그 기록이 알린다
            if (deadline != null && incident.intrusionReportExpected() && (intrusion == null
                    || intrusion == IntrusionReportStatus.PENDING)) {
                if (deadline.isBefore(now)) {
                    intrusionOverdue++;
                } else {
                    intrusionPending++;
                }
                intrusionEarliest = earlier(intrusionEarliest, deadline);
            }
        }
        for (PrivacyIncident incident : repository.closedWithUnsettledMail(rule)) {
            if (incident.untoldFailedMails() > 0) {
                mailFailed++;
            }
            if (mailDelayed(incident, now)) {
                mailDelayed++;
                mailDelayedEarliest = earlier(mailDelayedEarliest, mailDeadline(incident));
            }
        }
        return new Due(noticeSoon, noticeOverdue, noticeEarliest, mailDelayed, mailDelayedEarliest, mailFailed,
                reportPending, reportOverdue, reportEarliest,
                intrusionPending, intrusionOverdue, intrusionEarliest);
    }

    /** 이메일이 닿아야 하는 통지 기한. */
    private static Instant mailDeadline(PrivacyIncident incident) {
        Instant breachDeadline = incident.breachNoticeDeadline();
        return breachDeadline == null ? incident.noticeDeadline() : breachDeadline;
    }

    /** 통지 기한이 {@link #MAIL_DELAY_NOTICE} 안이거나 지났고, 보내기 시작한 지 {@link #MAIL_DELAYED_AFTER}가 지났는데 전송 중인 통지 이메일이 남았는지. */
    private static boolean mailDelayed(PrivacyIncident incident, Instant now) {
        return mailDeadline(incident).minus(MAIL_DELAY_NOTICE)
                .isBefore(now)
                && incident.notices()
                        .stream()
                        .anyMatch(notice -> {
                            PrivacyIncident.MailDelivery mail = notice.mail();
                            return mail != null && mail.pending() > 0 && notice.sentAt()
                                    .plus(MAIL_DELAYED_AFTER)
                                    .isBefore(now);
                        });
    }

    private static Instant earlier(@Nullable Instant current, Instant candidate) {
        return current == null || candidate.isBefore(current) ? candidate : current;
    }

    private List<PrivacyIncident> openIncidents() {
        return repository.open(rule);
    }

    /**
     * 보호위원회·침해사고 신고를 하지 않은 열린 사고가 있으면 운영 알림 메일을 {@link #ALERT_INTERVAL}마다 보낸다. 예약 작업이 부른다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        Due due = due();
        int pending = due.reportPending() + due.reportOverdue() + due.intrusionPending() + due.intrusionOverdue();
        if (pending == 0) {
            return false;
        }
        Instant earliest = due.reportEarliest();
        Instant intrusionEarliest = due.intrusionEarliest();
        if (intrusionEarliest != null) {
            earliest = earlier(earliest, intrusionEarliest);
        }
        String deadline = earliest == null ? "" : KstTime.format(earliest, Locale.KOREAN);
        MailTemplate template = MailTemplate.builder("kasl.mail.ops.privacy-incident-report.subject")
                .paragraph("kasl.mail.ops.privacy-incident-report.body", pending, deadline)
                .paragraph("kasl.mail.ops.privacy-incident-report.place", BREACH_REPORT_SITE, INTRUSION_REPORT_SITE)
                .build();
        return alerts.sendIfDue(PrivacyAuditAction.INCIDENT_REPORT_ALERT, "privacy-incident-alert", ALERT_KIND,
                ALERT_INTERVAL, Duration.ofMinutes(10), template, Map.of("pending", pending));
    }

    // ---- 파기 ----

    /**
     * 종결 시각이 그 시각보다 앞선 사고를 지운다(통지와 받은 사람 표는 함께 지워진다). 보류가 덮는 것은 건너뛴다.
     *
     * @return 지운 사고 수
     */
    public long destroyClosedBefore(Instant cutoff) {
        List<Long> ids = candidates(cutoff);
        if (ids.isEmpty()) {
            return 0;
        }
        return repository.delete(ids);
    }

    /**
     * 자동 파기: 종결 뒤 사이트가 고른 기간이 지난 사고를 지우고 감사 로그 {@code privacy.incident.purge}에 건수를 남긴다.
     */
    public long purgeExpired() {
        if (holds.get()
                .autoDeletionPaused()) {
            // 백업에서 복원한 뒤 며칠: 사라진 보류를 다시 등록할 때까지 쉰다
            return 0;
        }
        Instant cutoff = ZonedDateTime.ofInstant(clock.instant(), KstTime.ZONE)
                .minus(retention)
                .toInstant();
        Long deleted = transaction.execute(status -> {
            long count = destroyClosedBefore(cutoff);
            if (count > 0) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.INCIDENT_PURGE)
                        .actor(AuditActor.system("privacy-purge"))
                        .channel(AuditChannel.SYSTEM)
                        .detail("count", count)
                        .detail("retention", retention.toString())
                        .build());
            }
            return count;
        });
        return deleted == null ? 0 : deleted;
    }

    private List<Long> candidates(Instant cutoff) {
        PrivacyHoldLinks links = holds.get();
        return repository.closedBefore(cutoff)
                .stream()
                .filter(id -> !links.covers(PrivacyFeature.INCIDENT_TYPE, id, null))
                .toList();
    }

    // ---- 도우미 ----

    private AuditEntry.Builder entry(PrivacyAuditAction action, long id, IncidentValues checked) {
        return AuditEntry.builder(action)
                .target(PrivacyFeature.INCIDENT_TYPE, id)
                .detail("kind", checked.kind()
                        .name())
                .detail("known_at", checked.knownAt()
                        .toString())
                .detail("breach_confirmed_at", checked.breachConfirmedAt() == null
                        ? null
                        : checked.breachConfirmedAt()
                                .toString())
                .detail("groups", checked.groups()
                        .stream()
                        .map(Enum::name)
                        .toList())
                .detail("sensitive_or_unique", checked.sensitive()
                        .name())
                .detail("external_intrusion", checked.intrusion()
                        .name())
                .detail("report_status", checked.reportStatus()
                        .name())
                .detail("intrusion_report_status", checked.intrusionStatus() == null
                        ? null
                        : checked.intrusionStatus()
                                .name());
    }

    /**
     * 유출을 확인한 때. 유출 가능성으로 적은 사고를 유출로 바꿀 때 꼭 받는다: 유출 가능성을 이미 알렸으면 그때부터 72시간 안에 유출 통지를 한다(유출대응안내서(2026.9) 42쪽). 처음부터 유출인
     * 사고에는 없고, 다시 가능성으로 되돌리면 지운다.
     */
    private static @Nullable Instant confirmedAt(IncidentForm form, IncidentKind kind, Instant knownAt, Instant now,
            @Nullable PrivacyIncident existing) {
        if (kind != IncidentKind.BREACH || existing == null || (existing.kind() == IncidentKind.BREACH && existing
                .breachConfirmedAt() == null)) {
            return null;
        }
        Instant confirmed = form.breachConfirmedAt();
        if (confirmed == null || confirmed.isAfter(now) || confirmed.isBefore(knownAt)) {
            throw InvalidInputException.of("breachConfirmedAt", "kasl.privacy.error.breachConfirmedAt");
        }
        return confirmed;
    }

    /**
     * @param linked
     *            침해사고 기록과 연결한 사고인지. 연결했으면 침해사고 신고 값을 받지 않는다
     */
    private IncidentValues check(IncidentForm form, Instant now, @Nullable PrivacyIncident existing, boolean linked) {
        String title = requireText(form.title(), "title", 200);
        IncidentKind kind = require(form.kind(), "kind");
        Instant knownAt = form.knownAt();
        if (knownAt == null || knownAt.isAfter(now)) {
            throw InvalidInputException.of("knownAt", "kasl.privacy.error.knownAt");
        }
        Instant confirmedAt = confirmedAt(form, kind, knownAt, now, existing);
        String knownHow = requireText(form.knownHow(), "knownHow", 500);
        String occurred = optionalText(form.occurredNote(), "occurredNote", 500);
        List<Group> groups = form.affectedGroups();
        if (groups == null || groups.isEmpty()) {
            throw InvalidInputException.of("affectedGroups", "kasl.privacy.error.affectedGroups");
        }
        Integer estimate = form.subjectEstimate();
        if (estimate != null && estimate < 0) {
            throw InvalidInputException.of("subjectEstimate", "kasl.privacy.error.subjectEstimate");
        }
        Answer sensitive = require(form.sensitiveOrUnique(), "sensitiveOrUnique");
        Answer intrusion = require(form.externalIntrusion(), "externalIntrusion");
        int subjects = NoticeTally.of(estimate, existing == null ? List.of() : existing.notices(), 0)
                .subjects();
        ReportStatus reportStatus = require(form.reportStatus(), "reportStatus");
        String reportNote = optionalText(form.reportNote(), "reportNote", 500);
        Instant reportedAt = null;
        switch (reportStatus) {
            case REPORTED -> {
                reportedAt = form.reportedAt();
                if (reportedAt == null || reportedAt.isAfter(now) || reportedAt.isBefore(knownAt)) {
                    throw InvalidInputException.of("reportedAt", "kasl.privacy.error.reportedAt");
                }
            }
            case PENDING -> {
            }
            case NOT_REQUIRED -> {
                if (reportRequired(kind, sensitive, intrusion, subjects)) {
                    throw InvalidInputException.of("reportStatus", "kasl.privacy.error.report-required");
                }
                if (reportNote == null) {
                    throw InvalidInputException.of("reportNote", "kasl.privacy.error.reportNote");
                }
            }
            case MITIGATED -> {
                if (reportNote == null) {
                    throw InvalidInputException.of("reportNote", "kasl.privacy.error.report-mitigated-note");
                }
            }
        }
        IntrusionReportStatus intrusionStatus = null;
        Instant intrusionAt = null;
        String intrusionNote = null;
        if (intrusion != Answer.NO && !linked) {
            intrusionStatus = require(form.intrusionReportStatus(), "intrusionReportStatus");
            intrusionNote = optionalText(form.intrusionReportNote(), "intrusionReportNote", 500);
            if (intrusionStatus == IntrusionReportStatus.REPORTED) {
                intrusionAt = form.intrusionReportedAt();
                if (intrusionAt == null || intrusionAt.isAfter(now) || intrusionAt.isBefore(knownAt)) {
                    throw InvalidInputException.of("intrusionReportedAt", "kasl.privacy.error.intrusionReportedAt");
                }
            } else if ((intrusionStatus == IntrusionReportStatus.COVERED
                    || intrusionStatus == IntrusionReportStatus.NOT_APPLICABLE) && intrusionNote == null) {
                throw InvalidInputException.of("intrusionReportNote", "kasl.privacy.error.intrusionReportNote");
            }
        }
        String late = optionalText(form.lateReason(), "lateReason", 500);
        boolean reportLate = late(reportedAt, PrivacyIncident.reportDeadlineOf(kind, knownAt, confirmedAt));
        boolean intrusionLate = late(intrusionAt, knownAt.plus(ComplianceDefaults.INCIDENT_REPORT_DEADLINE));
        if ((reportLate || intrusionLate) && late == null) {
            throw InvalidInputException.of("lateReason", reportLate
                    ? "kasl.privacy.error.lateReason-report"
                    : "kasl.privacy.error.lateReason-intrusion");
        }
        return new IncidentValues(title, kind, knownAt, confirmedAt, knownHow, occurred,
                List.copyOf(new LinkedHashSet<>(groups)),
                estimate, sensitive, intrusion, reportStatus, reportedAt, reportNote, intrusionStatus, intrusionAt,
                intrusionNote, late);
    }

    /**
     * 사고를 열거나 고치는 입력.
     *
     * @param title
     *            사고 이름
     * @param kind
     *            유출·유출 가능성
     * @param knownAt
     *            안 때(지금이거나 그 전)
     * @param breachConfirmedAt
     *            유출 가능성으로 적은 사고에서 유출을 확인한 때. 종류를 유출로 바꿀 때 꼭 적는다
     * @param knownHow
     *            알게 된 경위
     * @param occurredNote
     *            유출 시점과 경위(모르면 비움)
     * @param affectedGroups
     *            유출된 무리
     * @param subjectEstimate
     *            정보주체 수(알면)
     * @param sensitiveOrUnique
     *            민감정보·고유식별정보가 들었는지(기본값 없음)
     * @param externalIntrusion
     *            외부 불법 접근에 의한 것인지(기본값 없음)
     * @param reportStatus
     *            보호위원회 신고(기본값 없음)
     * @param reportedAt
     *            신고한 때
     * @param reportNote
     *            접수번호·메모·까닭·한 조치
     * @param intrusionReportStatus
     *            침해사고 신고(외부 접근이 예·모름이면 꼭 고른다)
     * @param intrusionReportedAt
     *            침해사고 신고한 때
     * @param intrusionReportNote
     *            침해사고 신고의 메모·갈음한 신고·까닭
     * @param lateReason
     *            기한을 넘긴 까닭
     */
    public record IncidentForm(@Nullable String title, @Nullable IncidentKind kind, @Nullable Instant knownAt,
            @Nullable Instant breachConfirmedAt, @Nullable String knownHow, @Nullable String occurredNote,
            @Nullable List<Group> affectedGroups,
            @Nullable Integer subjectEstimate, @Nullable Answer sensitiveOrUnique, @Nullable Answer externalIntrusion,
            @Nullable ReportStatus reportStatus, @Nullable Instant reportedAt, @Nullable String reportNote,
            @Nullable IntrusionReportStatus intrusionReportStatus, @Nullable Instant intrusionReportedAt,
            @Nullable String intrusionReportNote, @Nullable String lateReason) {
    }

    /**
     * 직접 알림·홈페이지 게시의 기록.
     *
     * @param channel
     *            {@code MANUAL}(직접 알림) / {@code POSTING}(홈페이지 게시)
     * @param noticedAt
     *            실제로 알린 때(게시는 시작한 때). 안 때와 지금 사이이고, 기한은 이때로 따진다
     * @param audience
     *            닿은 무리
     * @param recipientCount
     *            직접 알린 사람 수
     * @param manualMethod
     *            직접 알린 방법
     * @param postingLocation
     *            게시 주소
     * @param postingUntil
     *            게시 끝(시작한 날부터 30일 이상)
     */
    public record ManualNotice(@Nullable String channel, @Nullable Instant noticedAt, @Nullable String audience,
            @Nullable Integer recipientCount, @Nullable String manualMethod, @Nullable String postingLocation,
            @Nullable LocalDate postingUntil) {
    }

    /**
     * 통지 기록에 남길 알린 글.
     *
     * @param kind
     *            통지의 종류
     * @param purpose
     *            추가 통지의 목적
     * @param variant
     *            통지문의 대상
     * @param contents
     *            언어 → 실제로 알린 제목과 본문 전체
     * @param answers
     *            통지문을 만든 답의 사본(다음 추가 통지에서 바뀐 칸을 찾는다). 다른 글로 알렸으면 {@code null}
     * @param draftVersion
     *            통지문의 버전. 다른 글로 알렸으면 {@code null}
     * @param breachWording
     *            개인정보가 유출됐다고 알리는 글인지(유출 통지, 유출됐다고 적은 추가 통지)
     */
    public record NoticeRecord(NoticeKind kind, @Nullable NoticePurpose purpose, String variant,
            Map<String, NoticeContent> contents, @Nullable IncidentNoticeAnswers answers,
            @Nullable Long draftVersion, boolean breachWording) {

        /** 언어를 태그의 순서로 맞춘다. */
        public NoticeRecord {
            contents = new TreeMap<>(contents);
        }

        /** 알린 글 전체의 SHA-256. */
        public String contentHash() {
            StringBuilder all = new StringBuilder();
            for (Map.Entry<String, NoticeContent> entry : contents.entrySet()) {
                String subject = entry.getValue()
                        .subject();
                all.append(entry.getKey())
                        .append('\n')
                        .append(subject == null ? "" : subject)
                        .append('\n')
                        .append(entry.getValue()
                                .text())
                        .append('\n');
            }
            return Sha256.hex(all.toString());
        }
    }

    /**
     * 메일 채널이 보낸 통지.
     *
     * @param record
     *            보낸 글
     * @param channel
     *            채널 이름
     * @param audience
     *            고른 기준의 짧은 설명
     * @param recipientCount
     *            메일을 보낸 수
     * @param unknownContactCount
     *            연락처를 몰라 보내지 못한 수
     * @param people
     *            앞선 통지와 비교해 센 사람 수({@link NoticePeople#count})
     * @param mailBatchId
     *            보낸 메일의 묶음({@link IncidentNoticeDrafts.Sending#mailBatchId()}). 전송 결과를 통지 기록에 보인다
     */
    public record ChannelNotice(NoticeRecord record, String channel, @Nullable String audience, int recipientCount,
            int unknownContactCount, NoticePeople people, long mailBatchId) {
    }

    /**
     * 기한 알림의 요약.
     *
     * @param noticeSoon
     *            통지하지 않은 유출 대상이 있고 72시간이 남은 사고 수
     * @param noticeOverdue
     *            통지하지 않은 유출 대상이 있고 72시간이 지난 사고 수
     * @param noticeEarliest
     *            가장 이른 통지 기한
     * @param mailDelayed
     *            통지 이메일의 전송이 늦어지고 통지 기한이 하루 안으로 다가왔거나 지난 사고 수
     * @param mailDelayedEarliest
     *            그 가운데 가장 이른 통지 기한
     * @param mailFailed
     *            통지 이메일의 일부를 끝내 전송하지 못했는데 받지 못한 사람에게 다른 방법으로 알린 기록이 없는 사고 수(종결한 사고 포함)
     * @param reportPending
     *            신고를 아직 안 했고 기한이 남은 수
     * @param reportOverdue
     *            신고를 아직 안 했고 기한이 지난 수
     * @param reportEarliest
     *            가장 이른 신고 기한
     * @param intrusionPending
     *            침해사고 신고를 아직 안 했고 기한이 남은 수
     * @param intrusionOverdue
     *            침해사고 신고를 아직 안 했고 기한이 지난 수
     * @param intrusionEarliest
     *            가장 이른 침해사고 신고 기한
     */
    public record Due(int noticeSoon, int noticeOverdue, @Nullable Instant noticeEarliest, int mailDelayed,
            @Nullable Instant mailDelayedEarliest, int mailFailed, int reportPending, int reportOverdue,
            @Nullable Instant reportEarliest, int intrusionPending, int intrusionOverdue,
            @Nullable Instant intrusionEarliest) {
    }
}
