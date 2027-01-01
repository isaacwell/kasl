package dev.isaacwell.kasl.intrusion.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.CloseBlocker;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.IntrusionValues;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.LinkedPrivacyIncident;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.NoticeTarget;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncidents.IntrusionForm;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncidents.PrivacyRef;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 침해사고 기록 API ({@code /api/admin/intrusion-incidents}). 최고관리자 전용이고 재인증이 필요하다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class IntrusionIncidentController {

    /** API의 주소. */
    public static final String BASE = "/api/admin/intrusion-incidents";

    private final IntrusionIncidents incidents;

    private final Clock clock;

    /**
     * @param incidents
     *            침해사고 기록
     * @param clock
     *            현재 시각의 출처(이어지고 있는 장애의 길이를 계산한다)
     */
    public IntrusionIncidentController(IntrusionIncidents incidents, Clock clock) {
        this.incidents = incidents;
        this.clock = clock;
    }

    /** 사고 목록(알게 된 때 최근 것부터). 상태를 주면 그 상태인 것만(유출 사고와 연결할 기록을 선택할 때 열린 것만 찾는다). */
    @GetMapping(BASE)
    PageResponse<IntrusionIncidentView> list(PageRequestParams page,
            @RequestParam(required = false) @Nullable IncidentStatus status) {
        return PageResponse.of(incidents.list(status, page.offset(), page.size())
                .stream()
                .map(this::view)
                .toList(), page, incidents.count(status));
    }

    /** 화면이 저장하기 전의 입력을 확인하는 데 사용하는 법정 값({@link ComplianceDefaults})과 사이트가 선택한 기록의 보관 햇수. */
    @GetMapping(BASE + "/profile")
    IntrusionProfile profile() {
        return new IntrusionProfile(ComplianceDefaults.INCIDENT_REPORT_DEADLINE.toHours(),
                ComplianceDefaults.INCIDENT_USER_NOTICE_MIN_OUTAGE.toHours(),
                days(ComplianceDefaults.INCIDENT_RELIEF_SUBMISSION_DEADLINE),
                days(ComplianceDefaults.INCIDENT_RELIEF_MAX_EXTENSION), incidents.retentionYears());
    }

    private static int days(Period period) {
        return Math.toIntExact(period.get(ChronoUnit.DAYS));
    }

    /** 사고 하나. */
    @GetMapping(BASE + "/{id}")
    IntrusionIncidentView get(@PathVariable long id) {
        return view(incidents.find(id)
                .orElseThrow(NotFoundException::new));
    }

    /** 사고를 등록한다. 유출 사고에서 만들면 그 유출 사고와 연결한다. */
    @PostMapping(BASE)
    ResponseEntity<IntrusionIncidentView> open(@Valid @RequestBody IntrusionOpenRequest body) {
        PrivacyIncidentRef ref = body.privacyIncident();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(view(incidents.open(body.values(), ref == null ? null : ref.toRef())));
    }

    /** 사고를 수정한다. */
    @PutMapping(BASE + "/{id}")
    IntrusionIncidentView update(@PathVariable long id, @Valid @RequestBody IntrusionUpdateRequest body) {
        return view(incidents.update(id, body.values(), body.version()));
    }

    /** 이미 있는 유출 사고와 연결한다. */
    @PostMapping(BASE + "/{id}/privacy-incidents")
    IntrusionIncidentView link(@PathVariable long id, @Valid @RequestBody IntrusionLinkRequest body) {
        return view(incidents.link(id, body.version(), body.privacyIncident()
                .toRef()));
    }

    /** 사고를 종결한다. */
    @PostMapping(BASE + "/{id}/close")
    IntrusionIncidentView close(@PathVariable long id, @Valid @RequestBody IntrusionVersionRequest body) {
        return view(incidents.close(id, body.version()));
    }

    /** 종결한 사고를 다시 연다. */
    @PostMapping(BASE + "/{id}/reopen")
    IntrusionIncidentView reopen(@PathVariable long id, @Valid @RequestBody IntrusionVersionRequest body) {
        return view(incidents.reopen(id, body.version()));
    }

    private IntrusionIncidentView view(IntrusionIncident incident) {
        return new IntrusionIncidentView(incident.id(), incident.values(), incident.status(), incident.closedAt(),
                incident.createdByName(), incident.createdAt(), incident.updatedByName(), incident.updatedAt(), incident
                        .version(),
                incident.reportDeadline(), incident.reliefDeadline(), incident.noticeTargets(clock.instant()),
                incident.closeBlockers(), incident.privacyIncidents());
    }

    /**
     * 침해사고 하나.
     *
     * @param id
     *            id
     * @param values
     *            관리자가 입력한 값
     * @param status
     *            열림·종결
     * @param closedAt
     *            종결한 시각
     * @param createdByName
     *            등록한 관리자
     * @param createdAt
     *            등록한 시각
     * @param updatedByName
     *            수정한 관리자
     * @param updatedAt
     *            수정한 시각
     * @param version
     *            버전
     * @param reportDeadline
     *            신고 기한
     * @param reliefDeadline
     *            피해구제 사항의 제출 기한(그날까지). 신고하지 않았거나 다른 신고로 갈음했으면 {@code null}
     * @param noticeTargets
     *            이용자 통지 대상에 드는 이유. 비어 있으면 1호·2호에 들지 않는다
     * @param closeBlockers
     *            종결하지 못하게 하는 것
     * @param privacyIncidents
     *            연결한 유출 사고
     */
    public record IntrusionIncidentView(long id, IntrusionValues values, IncidentStatus status,
            @Nullable Instant closedAt, String createdByName, Instant createdAt, @Nullable String updatedByName,
            @Nullable Instant updatedAt, long version, Instant reportDeadline, @Nullable LocalDate reliefDeadline,
            List<NoticeTarget> noticeTargets, List<CloseBlocker> closeBlockers,
            List<LinkedPrivacyIncident> privacyIncidents) {
    }

    /**
     * 법정 값과 보관 기간.
     *
     * @param reportDeadlineHours
     *            신고 기한(시간, 시행령 제58조의8 ①)
     * @param noticeMinOutageHours
     *            이용자 통지 대상이 되는 장애의 길이(시간, 시행령 제58조의9 ① 1호)
     * @param reliefDeadlineDays
     *            피해구제 사항의 제출 기한(신고한 날부터의 날수, 시행령 제60조의16)
     * @param reliefMaxExtensionDays
     *            제출 기한을 연장받을 수 있는 날수(시행령 제60조의16 단서)
     * @param retentionYears
     *            종결한 기록을 두는 햇수(사이트가 선택한 값)
     */
    public record IntrusionProfile(long reportDeadlineHours, long noticeMinOutageHours, int reliefDeadlineDays,
            int reliefMaxExtensionDays, int retentionYears) {
    }

    /**
     * 연결할 유출 사고.
     *
     * @param id
     *            유출 사고의 id
     * @param version
     *            화면이 읽은 유출 사고의 버전
     */
    public record PrivacyIncidentRef(long id, long version) {

        PrivacyRef toRef() {
            return new PrivacyRef(id, version);
        }
    }

    /**
     * 등록 요청.
     *
     * @param values
     *            입력한 값
     * @param privacyIncident
     *            유출 사고에서 만들 때 그 유출 사고
     */
    public record IntrusionOpenRequest(@NotNull IntrusionForm values, @Nullable PrivacyIncidentRef privacyIncident) {
    }

    /**
     * 수정 요청.
     *
     * @param values
     *            입력한 값
     * @param version
     *            화면이 읽은 버전
     */
    public record IntrusionUpdateRequest(@NotNull IntrusionForm values, long version) {
    }

    /**
     * 잇기 요청.
     *
     * @param privacyIncident
     *            연결할 유출 사고
     * @param version
     *            화면이 읽은 침해사고 기록의 버전
     */
    public record IntrusionLinkRequest(@NotNull PrivacyIncidentRef privacyIncident, long version) {
    }

    /**
     * 종결·다시 열기 요청.
     *
     * @param version
     *            화면이 읽은 버전
     */
    public record IntrusionVersionRequest(long version) {
    }
}
