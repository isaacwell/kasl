package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.PersonalDataAuditAction;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.privacy.DataSubjectGroups;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.DataSubjectSearch;
import dev.isaacwell.kasl.privacy.DataSubjects;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyRequest;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.internal.ReauthRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 정보주체 찾기 API ({@code /api/admin/data-subjects}). 제공 대장의 대상, 정보주체 요구의 기록 고르기, 유출 통지의 회원 고르기, 감사 로그의 정보주체 필터가 같은 찾기를 쓴다.
 * 관리자는 번호 형식({@code member:42})을 몰라도 된다.
 *
 * <p>
 * 권한은 쓰는 화면({@code context})마다 그 화면의 권한이다: 제공 대장({@code provisions})과 유출 통지({@code breach})는 최고관리자와 재인증, 정보주체 요구
 * ({@code privacy-requests})는 그 메뉴의 등록이나 수정 권한(이미 고른 기록의 이름을 다시 보는 종류 목록과 {@code describe}는 조회 권한으로도 된다. 요구 상세가 조회 권한의
 * 화면이다. 그때 {@code describe}는 어느 요구인지 꼭 받고 그 요구에 이어진 기록만 돌려준다), 감사 로그({@code audit})는 최고관리자. 애너테이션에는 고정된 권한만 적을 수 있어 선언은
 * {@code @AuthenticatedOnly}이고 여기서 직접 본다.
 *
 * <p>
 * 찾기·다시 보이기의 결과는 개인정보이므로 보여 줄 때마다 열람 기록({@code personal-data.list}, 대상 종류는 그 화면, 참조 {@code <종류>:<id>})을 남긴다. 찾은 말은 남기지
 * 않는다. 찾은 것이 없는 찾기도 건수 0으로 남긴다(말을 바꿔 가며 있는지 알아보는 일이 보이게). 묶음 미리 보기는 인원과 요약뿐이라 남기지 않는다.
 */
@RestController
public class DataSubjectController {

    /** API의 주소. */
    public static final String BASE = "/api/admin/data-subjects";

    private final DataSubjects subjects;

    private final ProvisionLedger ledger;

    private final PrivacyRequests requests;

    private final AdminPermissionEvaluator evaluator;

    private final AuditLog auditLog;

    private final TypeNames typeNames;

    /**
     * @param subjects
     *            등록된 정보주체 종류
     * @param ledger
     *            제공 대장(묶음 미리 보기)
     * @param requests
     *            정보주체 요구(조회 권한자가 다시 볼 수 있는 기록)
     * @param evaluator
     *            화면마다의 권한 판정
     * @param auditLog
     *            열람 기록
     * @param typeNames
     *            정보주체의 종류가 아닌 대상(보류한 게시물)의 종류 이름
     */
    public DataSubjectController(DataSubjects subjects, ProvisionLedger ledger, PrivacyRequests requests,
            AdminPermissionEvaluator evaluator, AuditLog auditLog, TypeNames typeNames) {
        this.subjects = subjects;
        this.ledger = ledger;
        this.requests = requests;
        this.evaluator = evaluator;
        this.auditLog = auditLog;
        this.typeNames = typeNames;
    }

    /**
     * 고를 수 있는 종류. 등록된 종류만 나온다(회원 모듈이 없는 사이트에는 회원이 없다). 묶음은 제공 대장에서만 쓴다.
     *
     * @param context
     *            쓰는 화면
     */
    @GetMapping(BASE + "/kinds")
    @AuthenticatedOnly
    KindsView kinds(@RequestParam(required = false) @Nullable String context, HttpServletRequest request) {
        Context checked = authorize(context, request, true);
        List<KindView> items = subjects.kinds()
                .stream()
                .map(kind -> toView(kind, checked))
                .toList();
        return new KindsView(items);
    }

    /**
     * 기록을 찾는다. 최근 것부터 한 페이지와 전체 건수를 돌려주고, 열람 기록은 페이지마다 남긴다.
     *
     * @param context
     *            쓰는 화면
     * @param type
     *            종류
     * @param q
     *            찾는 말(2~100자). 숫자만이면 번호로도 찾는다
     * @param page
     *            페이지와 한 페이지의 행 수
     */
    @GetMapping(BASE + "/search")
    @AuthenticatedOnly
    PageResponse<SubjectView> search(@RequestParam(required = false) @Nullable String context,
            @RequestParam(required = false) @Nullable String type, @RequestParam(required = false) @Nullable String q,
            PageRequestParams page, HttpServletRequest request) {
        Context checked = authorize(context, request, false);
        DataSubjectKind kind = subjects.require(type, "type");
        String query = q == null ? "" : q.strip();
        if (query.codePointCount(0, query.length()) < DataSubjectSearch.MIN_QUERY_LENGTH) {
            throw InvalidInputException.of("q", "kasl.privacy.error.subject-query-short",
                    DataSubjectSearch.MIN_QUERY_LENGTH);
        }
        if (query.length() > DataSubjectSearch.MAX_QUERY_LENGTH) {
            throw InvalidInputException.of("q", "kasl.privacy.error.subject-query-long",
                    DataSubjectSearch.MAX_QUERY_LENGTH);
        }
        PageResponse<SubjectView> found = kind.search()
                .search(query, page)
                .map(candidate -> toView(kind, candidate));
        recordSearched(checked, kind, found, request);
        return found;
    }

    /**
     * 고른 기록을 다시 보인다(상세 화면, 고른 목록). 없는(파기된) 기록은 {@code missing}에 담는다. 정보주체의 종류가 아닌 대상(자동 삭제 보류를 건 게시물의 요구)은 종류의 이름과 번호만
     * 보이므로 열람 기록에 넣지 않는다.
     *
     * <p>
     * 정보주체 요구의 자리에서 조회 권한만 있으면 요구의 번호가 꼭 있어야 하고, 그 요구에 이어지지 않은 참조는 있는지 없는지 알리지 않고 모두 {@code missing}에 담는다.
     */
    @PostMapping(BASE + "/describe")
    @AuthenticatedOnly
    DescribeView describe(@Valid @RequestBody DescribeRequest body, HttpServletRequest request) {
        Context checked = authorize(body.context(), request, true);
        List<String> refs = body.refs() == null ? List.of() : body.refs();
        if (checked == Context.PRIVACY_REQUESTS && refs.size() > PrivacyFeature.REQUEST_MAX_SUBJECTS) {
            throw InvalidInputException.of("refs", "kasl.privacy.error.request-subjects-limit",
                    PrivacyFeature.REQUEST_MAX_SUBJECTS);
        }
        Set<String> allowed = allowedRefs(checked, body.requestId());
        Map<String, Set<Long>> grouped = new LinkedHashMap<>();
        Set<String> order = new LinkedHashSet<>();
        for (String ref : refs) {
            DataSubjects.Ref parsed = DataSubjects.parse(ref, "refs");
            if (allowed != null && !allowed.contains(parsed.toString())) {
                order.add(parsed.toString());
                continue;
            }
            grouped.computeIfAbsent(parsed.type(), key -> new LinkedHashSet<>())
                    .add(parsed.id());
            order.add(parsed.toString());
        }
        Map<String, SubjectView> found = new LinkedHashMap<>();
        for (Map.Entry<String, Set<Long>> entry : grouped.entrySet()) {
            DataSubjectKind kind = subjects.find(entry.getKey())
                    .orElse(null);
            if (kind == null) {
                for (Long id : entry.getValue()) {
                    SubjectView view = otherView(entry.getKey(), id);
                    found.put(view.ref(), view);
                }
                continue;
            }
            for (DataSubjectCandidate candidate : subjects.describe(kind, entry.getValue())) {
                SubjectView view = toView(kind, candidate);
                found.put(view.ref(), view);
            }
        }
        List<SubjectView> items = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String ref : order) {
            SubjectView view = found.get(ref);
            if (view == null) {
                missing.add(ref);
            } else {
                items.add(view);
            }
        }
        recordShown(checked, items.stream()
                .filter(item -> subjects.find(item.type())
                        .isPresent())
                .toList(), request);
        return new DescribeView(items, missing);
    }

    /**
     * 묶음의 인원과 요약을 미리 본다. 제공 대장에서만 쓴다. 명단은 돌려주지 않는다.
     */
    @PostMapping(BASE + "/group-preview")
    @AuthenticatedOnly
    ProvisionLedger.GroupPreview groupPreview(@Valid @RequestBody GroupPreviewRequest body,
            HttpServletRequest request) {
        Context checked = authorize(body.context(), request, false);
        if (checked != Context.PROVISIONS) {
            throw InvalidInputException.of("context", "kasl.privacy.error.subject-context");
        }
        return ledger.previewGroup(body.type(), body.condition(), body.asOf(), body.recipientId());
    }

    /**
     * 자리의 권한을 확인한다. {@code look}은 이미 고른 기록의 이름을 다시 보는 것(종류 목록, {@code describe})이다: 정보주체 요구의 상세는 그 메뉴의 조회 권한으로 보므로 그
     * 자리에서는 조회 권한으로도 허용한다. 찾기와 묶음 미리 보기는 늘 등록·수정 권한이다.
     */
    private Context authorize(@Nullable String context, HttpServletRequest request, boolean look) {
        Context checked = Context.of(context);
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        if (authentication == null) {
            throw new ForbiddenException();
        }
        boolean allowed = switch (checked) {
            case PROVISIONS, BREACH, AUDIT -> evaluator.isSuperAdmin(authentication);
            case PRIVACY_REQUESTS -> canHandleRequests(authentication)
                    || (look && evaluator.hasPermission(authentication, PrivacyFeature.REQUESTS_MENU,
                            PermissionAction.VIEW));
        };
        if (!allowed) {
            throw new ForbiddenException();
        }
        if (checked.reauth() && !evaluator.isRecentlyReauthenticated(authentication, request)) {
            throw new ReauthRequiredException();
        }
        return checked;
    }

    /**
     * 다시 볼 수 있는 참조. 제한이 없으면 {@code null}이다. 정보주체 요구의 자리에서 등록·수정 권한이 없으면(조회 권한만) 그 요구에 이어진 기록뿐이다.
     */
    private @Nullable Set<String> allowedRefs(Context context, @Nullable Long requestId) {
        if (context != Context.PRIVACY_REQUESTS || canHandleRequests(SecurityContextHolder.getContext()
                .getAuthentication())) {
            return null;
        }
        if (requestId == null) {
            throw InvalidInputException.of("requestId", "kasl.privacy.error.subject-request-id");
        }
        Set<String> refs = new LinkedHashSet<>(requests.subjectRefsOf(requestId));
        requests.find(requestId)
                .map(PrivacyRequest::subjectRef)
                .ifPresent(refs::add);
        return refs;
    }

    private boolean canHandleRequests(@Nullable Authentication authentication) {
        return authentication != null && (evaluator.hasPermission(authentication, PrivacyFeature.REQUESTS_MENU,
                PermissionAction.CREATE)
                || evaluator.hasPermission(authentication, PrivacyFeature.REQUESTS_MENU, PermissionAction.UPDATE));
    }

    private SubjectView otherView(String type, long id) {
        return new SubjectView(type + ":" + id, type, id, subjects.text("kasl.privacy.subjects.other", typeNames.name(
                type), String.valueOf(id)), null, null, null, null);
    }

    /**
     * 찾기 한 페이지의 열람 기록: 보인 사람, 페이지, 전체 건수. 찾은 것이 없으면 건수 0과 종류만이다. 찾은 말은 그 자체가 개인정보일 수 있어 남기지 않는다. 한 페이지는 기록 한 행에 담기는 참조의
     * 수를 넘지 않는다.
     */
    private void recordSearched(Context context, DataSubjectKind kind, PageResponse<SubjectView> found,
            HttpServletRequest request) {
        AuditEntry.Builder entry = AuditEntry.builder(PersonalDataAuditAction.LIST)
                .target(context.target(), null)
                .detail("path", RequestPaths.of(request))
                .detail("type", kind.type())
                .detail("page", found.page())
                .detail("totalItems", found.totalItems())
                .detail("count", found.items()
                        .size());
        if (!found.items()
                .isEmpty()) {
            entry.subjectRef(found.items()
                    .stream()
                    .map(SubjectView::ref)
                    .collect(Collectors.joining(",")));
        }
        auditLog.recordInNewTransaction(entry.build());
    }

    private void recordShown(Context context, List<SubjectView> items, HttpServletRequest request) {
        if (items.isEmpty()) {
            return;
        }
        int size = PrivacyFeature.SUBJECTS_PER_RECORD;
        for (int start = 0; start < items.size(); start += size) {
            List<String> chunk = items.subList(start, Math.min(start + size, items.size()))
                    .stream()
                    .map(SubjectView::ref)
                    .toList();
            auditLog.recordInNewTransaction(AuditEntry.builder(PersonalDataAuditAction.LIST)
                    .target(context.target(), null)
                    .subjectRef(String.join(",", chunk))
                    .detail("path", RequestPaths.of(request))
                    .detail("count", chunk.size())
                    .build());
        }
    }

    private KindView toView(DataSubjectKind kind, Context context) {
        boolean canGroup = context == Context.PROVISIONS && kind.groups()
                .isPresent();
        List<GroupFieldView> fields = canGroup
                ? kind.groups()
                        .orElseThrow()
                        .fields()
                        .stream()
                        .map(this::toView)
                        .toList()
                : List.of();
        return new KindView(kind.type(), subjects.label(kind), canGroup, fields);
    }

    private GroupFieldView toView(DataSubjectGroups.GroupField field) {
        List<OptionView> options = field.kind() == DataSubjectGroups.FieldKind.SELECT
                ? field.options()
                        .stream()
                        .map(option -> new OptionView(option.value(), subjects.text(option.labelKey())))
                        .toList()
                : null;
        return new GroupFieldView(field.name(), subjects.text(field.labelKey()), field.kind()
                .name()
                .toLowerCase(Locale.ROOT), options);
    }

    private SubjectView toView(DataSubjectKind kind, DataSubjectCandidate candidate) {
        String statusKey = candidate.statusKey();
        return new SubjectView(kind.ref(candidate.id()), kind.type(), candidate.id(), candidate.label(), candidate
                .secondary(), candidate.date(), statusKey == null ? null : subjects.text(statusKey),
                candidate.parent());
    }

    /** 찾기를 쓰는 화면. */
    enum Context {

        /** 제공 기록·대장. */
        PROVISIONS("provisions", "privacy-provisions", true),

        /** 정보주체 요구. */
        PRIVACY_REQUESTS("privacy-requests", PrivacyFeature.REQUESTS_MENU, false),

        /** 유출 통지. */
        BREACH("breach", "privacy-incidents", true),

        /** 감사 로그의 정보주체 필터. */
        AUDIT("audit", "audit-log", false);

        private final String value;

        private final String target;

        private final boolean reauth;

        Context(String value, String target, boolean reauth) {
            this.value = value;
            this.target = target;
            this.reauth = reauth;
        }

        String target() {
            return target;
        }

        boolean reauth() {
            return reauth;
        }

        static Context of(@Nullable String value) {
            return Arrays.stream(values())
                    .filter(context -> context.value.equals(value))
                    .findFirst()
                    .orElseThrow(() -> InvalidInputException.of("context", "kasl.privacy.error.subject-context"));
        }
    }

    /**
     * 종류 목록.
     *
     * @param items
     *            등록된 종류(등록한 순서)
     */
    public record KindsView(List<KindView> items) {
    }

    /**
     * 종류 하나.
     *
     * @param type
     *            종류의 이름(참조의 앞부분)
     * @param label
     *            표시 이름
     * @param canGroup
     *            묶음으로 고를 수 있는지(제공 대장에서만 참일 수 있다)
     * @param groupFields
     *            묶음 조건 칸
     */
    public record KindView(String type, String label, boolean canGroup, List<GroupFieldView> groupFields) {
    }

    /**
     * 묶음 조건 칸.
     *
     * @param name
     *            칸의 이름(조건 값의 키)
     * @param label
     *            이름표
     * @param kind
     *            {@code date} / {@code select} / {@code text}
     * @param options
     *            {@code select}의 값. 다른 종류는 없다
     */
    public record GroupFieldView(String name, String label, String kind, @Nullable List<OptionView> options) {
    }

    /**
     * 고르는 칸의 값.
     *
     * @param value
     *            값
     * @param label
     *            이름표
     */
    public record OptionView(String value, String label) {
    }

    /**
     * 찾은 기록 하나.
     *
     * @param ref
     *            정보주체 참조({@code member:42})
     * @param type
     *            종류
     * @param id
     *            기록 id
     * @param label
     *            알아볼 이름
     * @param secondary
     *            가린 이메일 같은 보조 정보
     * @param date
     *            가입·제출·작성한 날
     * @param status
     *            상태(관리자 언어)
     * @param parent
     *            기록이 속한 묶음의 키(폼 제출이면 폼의 키). 화면이 관리 화면의 주소를 만든다
     */
    public record SubjectView(String ref, String type, long id, String label, @Nullable String secondary,
            @Nullable LocalDate date, @Nullable String status, @Nullable String parent) {
    }

    /**
     * 다시 보이기의 요청.
     *
     * @param context
     *            쓰는 화면
     * @param requestId
     *            정보주체 요구의 상세이면 그 요구. 조회 권한만 있으면 꼭 있어야 하고 그 요구에 이어진 기록만 다시 본다
     * @param refs
     *            참조들. 정보주체 요구의 자리에서는 100개까지
     */
    public record DescribeRequest(@Nullable String context, @Nullable Long requestId,
            @Nullable @Size(max = PrivacyFeature.PROVISION_MAX_PICKED) List<String> refs) {
    }

    /**
     * 다시 보이기의 결과.
     *
     * @param items
     *            지금 있는 기록(요청 순서)
     * @param missing
     *            없는(파기된) 기록의 참조
     */
    public record DescribeView(List<SubjectView> items, List<String> missing) {
    }

    /**
     * 묶음 미리 보기의 요청.
     *
     * @param context
     *            쓰는 화면({@code provisions}만)
     * @param type
     *            종류
     * @param condition
     *            조건 칸의 값
     * @param asOf
     *            명단 기준일
     * @param recipientId
     *            제공받는 자 목록의 회차이면 그 항목(동의 근거면 그날 동의한 사람만 센다)
     */
    public record GroupPreviewRequest(@Nullable String context, @Nullable String type,
            @Nullable @Size(max = 20) Map<String, String> condition, @Nullable LocalDate asOf,
            @Nullable Long recipientId) {
    }
}
