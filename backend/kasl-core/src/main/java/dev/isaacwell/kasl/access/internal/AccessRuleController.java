package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.access.IpAccessVerdict;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.status.internal.HostJobStatus;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * IP 접근 제어 API ({@code /api/admin/access-rules/**}).
 *
 * <p>
 * 최고관리자 전용이고 재인증이 필요하다. 변경은 사유가 필수다(없으면 400). 저장하면 지금 접속한 IP가 관리자 영역에서 막히는 변경은 저장하지 않고 409 {@code ip-self-lockout}으로
 * 답한다. 화면은 저장 전에 {@code POST …/check}로 미리 볼 수 있다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class AccessRuleController {

    /** IP 접근 제어 API의 주소. */
    public static final String BASE = "/api/admin/access-rules";

    /** 국내 IP 목록 갱신 작업의 이름({@code status/kr-ip-ranges.json}). */
    public static final String KR_IP_JOB = "kr-ip-ranges";

    private final IpAccess ipAccess;

    private final KrIpRanges krIpRanges;

    private final HostJobStatusReader statusReader;

    private final ClientIpResolver clientIpResolver;

    private final Clock clock;

    /**
     * @param ipAccess
     *            IP 접근 제어
     * @param krIpRanges
     *            국내 IP 목록
     * @param statusReader
     *            서버 작업 결과(국내 IP 목록 갱신)
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param clock
     *            현재 시각의 출처
     */
    public AccessRuleController(IpAccess ipAccess, KrIpRanges krIpRanges, HostJobStatusReader statusReader,
            ClientIpResolver clientIpResolver, Clock clock) {
        this.ipAccess = ipAccess;
        this.krIpRanges = krIpRanges;
        this.statusReader = statusReader;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
    }

    /**
     * 규칙 목록. 최근에 넣은 것부터.
     *
     * @param kind
     *            종류. 비우면 모든 종류
     * @param includeExpired
     *            만료된 규칙도 볼지
     */
    @GetMapping(BASE)
    PageResponse<IpRuleView> list(@RequestParam(required = false) @Nullable IpRuleKind kind,
            @RequestParam(defaultValue = "false") boolean includeExpired, PageRequestParams page) {
        Instant now = clock.instant();
        return PageResponse.of(ipAccess.rules(kind, includeExpired, page.toPageable(Sort.unsorted()))
                .map(rule -> toView(rule, now)));
    }

    /**
     * 규칙을 넣는다. 저장하면 지금 접속한 IP가 막히는 규칙은 409 {@code ip-self-lockout}이다.
     */
    @PostMapping(BASE)
    ResponseEntity<IpRuleView> add(HttpServletRequest request,
            @Valid @RequestBody IpRuleRequest body) {
        IpAccessRule rule = ipAccess.addRule(
                new IpRuleDraft(body.kind(), body.range(), body.scope(), body.expiresAt()), body.reason(),
                clientIpResolver.resolve(request));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toView(rule, clock.instant()));
    }

    /**
     * 규칙을 지운다(차단 해제 포함). 사유는 요청 본문으로 받는다. 지우면 지금 접속한 IP가 막히면 409 {@code ip-self-lockout}이다.
     */
    @DeleteMapping(BASE + "/{id}")
    ResponseEntity<Void> remove(HttpServletRequest request,
            @PathVariable long id, @Valid @RequestBody IpRuleRemoveRequest body) {
        ipAccess.removeRule(id, body.reason(), clientIpResolver.resolve(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 지금 상태: 지금 접속한 IP, "관리자 접속은 국내 IP만" 설정과 실제 적용 여부, 전용 허용이 적용 중인지, 국내 IP 목록과 그 갱신 작업의 결과.
     */
    @GetMapping(BASE + "/status")
    IpAccessStatusView status(HttpServletRequest request) {
        return toStatus(clientIpResolver.resolve(request));
    }

    /**
     * "관리자 접속은 국내 IP만"을 켜거나 끈다. 켜면 지금 접속한 IP가 막히는 곳에서는 409 {@code ip-self-lockout}이다.
     */
    @PutMapping(BASE + "/domestic-only")
    IpAccessStatusView setDomesticOnly(HttpServletRequest request,
            @Valid @RequestBody DomesticOnlyRequest body) {
        ClientAddress client = clientIpResolver.resolve(request);
        ipAccess.setDomesticOnly(body.enabled(), body.reason(), client);
        return toStatus(client);
    }

    /**
     * 변경을 저장하면 지금 접속한 IP가 관리자 영역에서 막히는지 미리 본다. 저장하지 않는다.
     */
    @PostMapping(BASE + "/check")
    IpAccessCheckView check(HttpServletRequest request, @Valid @RequestBody IpAccessCheckRequest body) {
        ClientAddress client = clientIpResolver.resolve(request);
        IpAccessDecision decision = switch (body.change()) {
            case ADD_RULE -> {
                IpRuleKind kind = body.kind();
                String range = body.range();
                if (kind == null) {
                    throw InvalidInputException.of("kind", "kasl.access.error.check-incomplete");
                }
                if (range == null) {
                    throw InvalidInputException.of("range", "kasl.access.error.check-incomplete");
                }
                yield ipAccess.previewAdd(new IpRuleDraft(kind, range, body.scope(), body.expiresAt()), client);
            }
            case REMOVE_RULE -> {
                Long ruleId = body.ruleId();
                if (ruleId == null) {
                    throw InvalidInputException.of("ruleId", "kasl.access.error.check-incomplete");
                }
                yield ipAccess.previewRemove(ruleId, client);
            }
            case SET_DOMESTIC_ONLY -> {
                Boolean enabled = body.enabled();
                if (enabled == null) {
                    throw InvalidInputException.of("enabled", "kasl.access.error.check-incomplete");
                }
                yield ipAccess.previewDomesticOnly(enabled, client);
            }
        };
        return new IpAccessCheckView(client.ip(), !decision.allowed(), decision.verdict());
    }

    private IpAccessStatusView toStatus(ClientAddress client) {
        KrIpListStatus list = krIpRanges.status();
        IpAccess.AllowOnlyState allowOnly = ipAccess.allowOnlyState();
        Instant now = clock.instant();
        KrIpUpdateView lastUpdate = statusReader.read(KR_IP_JOB)
                .map(status -> toUpdate(status, now))
                .orElse(null);
        KrIpListView listView = new KrIpListView(list.configured(), list.available(), list.ipv4Ranges(),
                list.ipv6Ranges(), list.loadedAt(), list.fileModifiedAt(), list.problem(), lastUpdate);
        Boolean domestic = list.available() ? krIpRanges.contains(client.address()) : null;
        return new IpAccessStatusView(client.ip(), domestic, ipAccess.domesticOnly(),
                ipAccess.domesticOnlyEnforced(), allowOnly.active(), allowOnly.endsAt(), listView);
    }

    private static KrIpUpdateView toUpdate(HostJobStatus status, Instant now) {
        Object ranges = status.details()
                .get("ranges");
        return new KrIpUpdateView(status.state(), status.startedAt(), status.finishedAt(), status.message(),
                status.nextExpectedBy(), status.isOverdue(now),
                ranges instanceof Number number ? number.intValue() : null);
    }

    private static IpRuleView toView(IpAccessRule rule, Instant now) {
        return new IpRuleView(rule.id(), rule.kind(), rule.range(), rule.scope(), rule.expiresAt(),
                !rule.activeAt(now), rule.reason(), rule.createdBy(), rule.createdAt());
    }

    /** 미리 볼 변경의 종류. */
    public enum IpAccessChange {

        /** 규칙 추가({@code kind}, {@code range}, 선택 {@code scope}·{@code expiresAt}). */
        ADD_RULE,

        /** 규칙 삭제({@code ruleId}). */
        REMOVE_RULE,

        /** "관리자 접속은 국내 IP만" 변경({@code enabled}). */
        SET_DOMESTIC_ONLY
    }

    /**
     * 규칙 추가 요청.
     *
     * @param kind
     *            종류
     * @param range
     *            주소나 대역(CIDR). IPv4와 IPv6
     * @param scope
     *            적용 범위. 비우면 관리자 영역만. 사이트 전체는 차단 규칙만 된다
     * @param expiresAt
     *            만료 시각. 예외 허용은 필수
     * @param reason
     *            사유
     */
    public record IpRuleRequest(@NotNull IpRuleKind kind, @NotBlank @Size(max = 50) String range,
            @Nullable IpRuleScope scope, @Nullable Instant expiresAt, @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 규칙 삭제 요청.
     *
     * @param reason
     *            사유
     */
    public record IpRuleRemoveRequest(@NotBlank @Size(max = 500) String reason) {
    }

    /**
     * "관리자 접속은 국내 IP만" 변경 요청.
     *
     * @param enabled
     *            켤지
     * @param reason
     *            사유
     */
    public record DomesticOnlyRequest(@NotNull Boolean enabled, @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 변경 미리 보기 요청. 변경의 종류에 맞는 항목만 채운다.
     *
     * @param change
     *            변경의 종류
     * @param kind
     *            (규칙 추가) 종류
     * @param range
     *            (규칙 추가) 주소나 대역
     * @param scope
     *            (규칙 추가) 적용 범위
     * @param expiresAt
     *            (규칙 추가) 만료 시각
     * @param ruleId
     *            (규칙 삭제) 지울 규칙의 id
     * @param enabled
     *            ("국내만" 변경) 켤지
     */
    public record IpAccessCheckRequest(@NotNull IpAccessChange change, @Nullable IpRuleKind kind,
            @Size(max = 50) @Nullable String range, @Nullable IpRuleScope scope, @Nullable Instant expiresAt,
            @Nullable Long ruleId, @Nullable Boolean enabled) {
    }

    /**
     * 규칙 하나.
     *
     * @param id
     *            규칙 id
     * @param kind
     *            종류
     * @param range
     *            주소나 대역의 표준 표기
     * @param scope
     *            적용 범위
     * @param expiresAt
     *            만료 시각. 기한이 없으면 {@code null}
     * @param expired
     *            만료됐는지(적용되지 않는다)
     * @param reason
     *            넣은 사유
     * @param createdBy
     *            넣은 관리자의 계정 id. 서버 명령이나 다시 적용으로 넣었으면 {@code null}
     * @param createdAt
     *            넣은 시각
     */
    public record IpRuleView(long id, IpRuleKind kind, String range, IpRuleScope scope, @Nullable Instant expiresAt,
            boolean expired, String reason, @Nullable Long createdBy, Instant createdAt) {
    }

    /**
     * IP 접근 제어의 지금 상태.
     *
     * @param currentIp
     *            지금 접속한 IP(서버가 본 값)
     * @param currentIpDomestic
     *            지금 접속한 IP가 국내 IP인지. 국내 IP 목록이 없으면 {@code null}
     * @param domesticOnly
     *            "관리자 접속은 국내 IP만" 설정
     * @param domesticOnlyEnforced
     *            그 규칙이 실제로 적용되는지. 설정이 켜져 있어도 국내 IP 목록이 없으면 적용되지 않는다
     * @param allowOnlyRules
     *            적용 중인 전용 허용 규칙 수. 0이면 관리자 화면이 전용 허용으로 제한되지 않는다
     * @param allowOnlyEndsAt
     *            적용 중인 전용 허용이 모두 만료되는 시각. 만료일이 없는 규칙이 있거나 적용 중인 규칙이 없으면 {@code null}
     * @param krList
     *            국내 IP 목록
     */
    public record IpAccessStatusView(String currentIp, @Nullable Boolean currentIpDomestic,
            boolean domesticOnly, boolean domesticOnlyEnforced, int allowOnlyRules,
            @Nullable Instant allowOnlyEndsAt, KrIpListView krList) {
    }

    /**
     * 국내 IP 목록의 상태.
     *
     * @param configured
     *            목록 파일의 경로가 설정됐는지
     * @param available
     *            앱이 판정에 쓸 목록을 갖고 있는지
     * @param ipv4Ranges
     *            IPv4 대역 수
     * @param ipv6Ranges
     *            IPv6 대역 수
     * @param loadedAt
     *            앱이 목록을 읽은 시각
     * @param fileModifiedAt
     *            목록 파일의 수정 시각(서버 작업이 마지막으로 바꾼 때)
     * @param problem
     *            목록 파일의 문제. 없으면 {@code null}
     * @param lastUpdate
     *            서버의 갱신 작업이 남긴 마지막 결과. 결과 파일이 없으면 {@code null}
     */
    public record KrIpListView(boolean configured, boolean available, int ipv4Ranges, int ipv6Ranges,
            @Nullable Instant loadedAt, @Nullable Instant fileModifiedAt, @Nullable KrIpListProblem problem,
            @Nullable KrIpUpdateView lastUpdate) {
    }

    /**
     * 서버의 국내 IP 목록 갱신 작업의 마지막 결과({@code status/kr-ip-ranges.json}).
     *
     * @param state
     *            결과. {@code REJECTED}는 대역 수가 5% 넘게 달라 목록을 바꾸지 않았다는 뜻이다
     * @param startedAt
     *            시작 시각
     * @param finishedAt
     *            끝난 시각
     * @param message
     *            작업이 남긴 짧은 설명
     * @param nextExpectedBy
     *            다음 결과가 나와야 하는 시각
     * @param overdue
     *            그 시각이 지났는지(갱신 지연)
     * @param ranges
     *            작업이 센 대역 수(합치기 전의 줄 수). 없으면 {@code null}
     */
    public record KrIpUpdateView(HostJobState state, @Nullable Instant startedAt, @Nullable Instant finishedAt,
            @Nullable String message, @Nullable Instant nextExpectedBy, boolean overdue, @Nullable Integer ranges) {
    }

    /**
     * 변경 미리 보기의 결과.
     *
     * @param currentIp
     *            지금 접속한 IP
     * @param wouldBlock
     *            저장하면 지금 접속한 IP가 관리자 영역에서 막히는지. 참이면 저장 요청이 409로 거부된다
     * @param verdict
     *            저장한 뒤 지금 IP가 받을 판정
     */
    public record IpAccessCheckView(String currentIp, boolean wouldBlock,
            IpAccessVerdict verdict) {
    }
}
