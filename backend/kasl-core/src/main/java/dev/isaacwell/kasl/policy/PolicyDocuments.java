package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import dev.isaacwell.kasl.html.HtmlIssue;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.html.SanitizedHtml;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyEnforceRequest.PolicyApprovalRequest;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceBlocker;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceQuestion;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforcementRecord;
import dev.isaacwell.kasl.policy.PolicyViews.ChildPrivacyCheck;
import dev.isaacwell.kasl.policy.PolicyViews.InternalPlanView;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyComparison;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyComparisonSide;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentDetail;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentSummary;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDraftReadiness;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyFactView;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyKindsView;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyPendingVersion;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyUpdate;
import dev.isaacwell.kasl.policy.PolicyViews.PublicChildPrivacyCurrent;
import dev.isaacwell.kasl.policy.PolicyViews.PublicChildPrivacyView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyComparisonSide;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyComparisonView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyPeriod;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyUpcoming;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyVersionView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicPolicyView;
import dev.isaacwell.kasl.policy.PolicyViews.PublicTermsView;
import dev.isaacwell.kasl.policy.internal.InternalPlanQuestionsA;
import dev.isaacwell.kasl.policy.internal.PolicyAuditAction;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyContents;
import dev.isaacwell.kasl.policy.internal.PolicyDocumentRepository;
import dev.isaacwell.kasl.policy.internal.PolicyEnforceChecks;
import dev.isaacwell.kasl.policy.internal.PolicyEnforcementJson;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.policy.internal.PolicyOverseas;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyRecipientSource;
import dev.isaacwell.kasl.policy.internal.PolicySections;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.policy.internal.PrivacyCoverage;
import dev.isaacwell.kasl.policy.internal.SalesFacts;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyNumberedSection;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

/**
 * 처리방침, 내부 관리계획, 아동용 개인정보 안내, 이용약관의 작성·시행·공개.
 *
 * <ul>
 * <li><b>초안</b>: 종류마다 진행 중인 버전(초안이나 시행 예정)은 하나다. 본문은 시행 중인 버전의 복사, 빈 본문, 초안 작성 도우미의 답과 사이트 구성의 사실로 채운 템플릿(화면에서 채울 수 없는
 * 칸은 {@code [작성 필요: …]} 자리) 가운데 하나로 시작한다({@link PolicyDraftSource}). 본문을 만들 때의 설정 요약을 함께 저장하고(복사한 초안은 시행 중인 버전의 요약을
 * 이어받는다), 답으로 다시 만들거나 달라진 설정을 확인하고 시행하면 그때의 값으로 고쳐 적는다.
 * <li><b>시행</b>: 본문에 {@code [작성 필요} 표시가 남아 있으면 시행할 수 없다. 시행일이 오늘이면 바로 시행하고, 뒤의 날짜면 시행 예정(예고 중)이 되어 그날 0시(한국 시간)에 예약 작업이
 * 시행한다. 시행 중인 버전과 이전 버전은 고칠 수 없다: 고치려면 새 버전을 만든다.
 * <li><b>처리방침의 예고</b>: 시행 중인 버전이 있으면 시행일은 오늘부터 7일 뒤(중대한 변경은 30일 뒤) 이후를 권장한다. 권장보다 이르면 막지 않고 사유를 받아 감사 로그에 남긴다(법령에 일수가
 * 없다). 첫 버전은 바꾸는 것이 아니므로 예고 없이 시행할 수 있다.
 * <li><b>내부 관리계획</b>: 시행할 때 승인 기록(승인자 이름·직위·승인일)이 꼭 있어야 한다. 공개하지 않는다. 시행 중인 버전의 본문은 모든 관리자가 읽는다.
 * <li><b>아동용 개인정보 안내</b>: 만 14세 미만 가입을 켠 사이트(사실 {@code member.under-14} = {@code guardian-consent})에서만 만든다. 버전은 처리방침과
 * 따로다. 예고 일수 검사와 중대한 변경·다시 동의 표시가 없고(처리 내용의 변경은 처리방침이 예고하고, 아동용 안내는 그 요약이라 표현만 고치는 경우가 대부분이다) 승인 기록은 처리방침처럼 고를 수 있다.
 * 처리방침의 새 버전이 시행 예정이 되면 아동용 안내가 맞는지 확인하라고 알리고, 아동용 안내의 새 버전을 그 시행일과 같은 날이나 그 전으로 예약·시행하거나 관리자가 "확인함"을 누르거나 처리방침의 예약이
 * 취소되면 그친다.
 * <li><b>이용약관</b>: 회원 모듈이 있거나(사실 {@code member.signup-mode}) 신고·임시조치를 하는 콘텐츠가 있는(사실 {@code report.targets}) 사이트에서만 만든다.
 * 처리방침처럼 시행 중인 버전과 이전 버전, 예고 중인 버전을 공개한다. 예고 일수 검사와 중대한 변경·다시 동의 표시는 없다.
 * </ul>
 *
 * <p>
 * 문서는 언어별로 두지 않는다: 켠 언어가 여럿이어도 {@code /privacy}와 {@code /en/privacy}는 같은 문서를 보여 준다. 본문에는 이미지를 넣을 수 없다(브라우저 인쇄로 PDF를 만드는
 * 글자 문서다).
 */
@ModuleApi
public class PolicyDocuments {

    /**
     * 사이트가 채워야 하는 자리의 표시. 본문에 이 글자가 남아 있으면 시행할 수 없다. 세는 규칙은 {@link #placeholders(String)}이다.
     */
    public static final String PLACEHOLDER_MARK = "[작성 필요";

    /**
     * 작성할 자리를 찾는 모양: 여는 대괄호, "작성", 공백(없거나 줄바꿈·줄바꿈 없는 공백이어도), "필요". 화면(편집기의 강조와 남은 수)도 같은 모양을 쓴다: 두 쪽 테스트가 같은 사례 표
     * {@code frontend/packages/kasl/test/fixtures/policy-fill-in.json}을 읽는다.
     */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\[작성\\s*필요");

    /** 감사 기록의 대상 종류이자 본문 출력에 쓰는 소유자 종류. */
    public static final String TARGET = "policy-document";

    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    private static final Pattern SPACES = Pattern.compile("[\\s\\u00a0]+");

    private static final Pattern H2 = Pattern.compile("<h2[^>]*>(.*?)</h2>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern LINE_END = Pattern.compile("<br\\s*/?>|</(p|li|tr|h[1-6]|caption|div)>",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern CELL_END = Pattern.compile("</t[dh]>", Pattern.CASE_INSENSITIVE);

    private final PolicyDocumentRepository repository;

    private final PolicyFacts facts;

    private final PolicyTemplates templates;

    private final PolicyFactLabels factLabels;

    private final HtmlSanitizer sanitizer;

    private final HtmlBodies bodies;

    private final AuditLog auditLog;

    private final Clock clock;

    private final PolicyContacts contacts;

    private final PolicyQuestions questions;

    private final List<PolicyRecipientSource> recipientSources;

    private final PolicyEnforceChecks checks;

    /**
     * @param repository
     *            문서 저장소
     * @param facts
     *            지금의 설정 요약
     * @param templates
     *            초안 템플릿
     * @param factLabels
     *            설정 요약의 이름표
     * @param sanitizer
     *            HTML 정화
     * @param bodies
     *            본문 출력
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     * @param contacts
     *            처리방침에 적는 사이트의 값(처리자 이름, 보호책임자, 열람 청구 접수 부서)
     * @param questions
     *            초안 작성 도우미의 질문과 답
     * @param recipientSources
     *            초안의 "제3자 제공" 절 등에 적을 제공받는 자(제공받는 자 목록)
     */
    public PolicyDocuments(PolicyDocumentRepository repository, PolicyFacts facts, PolicyTemplates templates,
            PolicyFactLabels factLabels,
            HtmlSanitizer sanitizer, HtmlBodies bodies, AuditLog auditLog, Clock clock, PolicyContacts contacts,
            PolicyQuestions questions, List<PolicyRecipientSource> recipientSources) {
        this.repository = repository;
        this.facts = facts;
        this.templates = templates;
        this.factLabels = factLabels;
        this.sanitizer = sanitizer;
        this.bodies = bodies;
        this.auditLog = auditLog;
        this.clock = clock;
        this.contacts = contacts;
        this.questions = questions;
        this.recipientSources = List.copyOf(recipientSources);
        this.checks = new PolicyEnforceChecks(templates);
    }

    // ---- 관리용 ----

    /**
     * 이 사이트에서 만들 수 있는 문서 종류(처리방침, 아동용 개인정보 안내, 내부 관리계획, 이용약관의 순서)와 아동용 안내의 확인 상태.
     */
    @Transactional(readOnly = true)
    public PolicyKindsView kinds() {
        List<PolicyKind> kinds = new ArrayList<>();
        kinds.add(PolicyKind.PRIVACY_POLICY);
        if (available(PolicyKind.CHILD_PRIVACY)) {
            kinds.add(PolicyKind.CHILD_PRIVACY);
        }
        kinds.add(PolicyKind.INTERNAL_PLAN);
        if (available(PolicyKind.TERMS)) {
            kinds.add(PolicyKind.TERMS);
        }
        return new PolicyKindsView(List.copyOf(kinds), childPrivacyCheck().orElse(null), available(PolicyKind.TERMS)
                ? termsAudience()
                : null, guestCommentsBlocked(), List.copyOf(privacyGaps()));
    }

    /**
     * 이 사이트에서 그 종류의 문서를 만들 수 있는지. 아동용 개인정보 안내는 만 14세 미만 가입을 켠 사이트에서만, 이용약관은 회원 모듈이 있거나, 신고·임시조치를 하는 콘텐츠가 있거나, 물건이나 유료
     * 서비스를 파는 사이트에서만 만든다. 코어는 두 모듈을 직접 알지 않고 사실로 판별한다.
     */
    public boolean available(PolicyKind kind) {
        return PolicyTemplates.available(kind, facts.current());
    }

    /**
     * 그 종류의 버전 목록(최근 버전부터). 이 목록이 곧 수정 이력이다. 사이트 설정이 달라져 고쳐야 하는 버전({@link #update}와 같은 판정)에는 무엇이 달라졌는지 함께 준다.
     */
    @Transactional(readOnly = true)
    public PageResponse<PolicyDocumentSummary> list(PolicyKind kind, PageRequestParams page) {
        PolicyDocument target = updateTarget(kind).orElse(null);
        List<PolicyDocumentSummary> items = repository.list(kind, page.offset(), page.size())
                .stream()
                .map(document -> summary(document, target != null && target.id() == document.id()
                        ? changedLabels(document)
                        : List.of()))
                .toList();
        return PageResponse.of(items, page, repository.count(kind));
    }

    /**
     * 버전 하나의 상세.
     *
     * @throws NotFoundException
     *             없는 버전
     */
    @Transactional(readOnly = true)
    public PolicyDocumentDetail get(long id) {
        return detail(require(id));
    }

    /**
     * 초안을 만든다. 본문은 요청의 {@link PolicyDraftSource}대로 시작한다: 시행 중인 버전의 복사(없으면 빈 본문), 빈 본문, 저장한 도우미의 답으로 만든 본문. 무엇으로 만들었는지는
     * 감사 로그에 남는다.
     *
     * @throws ConflictException
     *             그 종류에 진행 중인 버전(초안이나 시행 예정)이 이미 있을 때
     * @throws PolicyDraftIncompleteException
     *             답으로 만드는데 채우지 않은 답이나 설정이 있을 때({@link #missing})
     * @throws InvalidInputException
     *             이 사이트에서 만들 수 없는 종류일 때(만 14세 미만 가입을 켜지 않은 사이트의 아동용 개인정보 안내, 회원 모듈이 없는 사이트의 이용약관)
     */
    @Transactional
    public PolicyDocumentDetail createDraft(AdminPrincipal admin, PolicyDraftRequest request) {
        PolicyKind kind = request.kind();
        if (!available(kind)) {
            throw InvalidInputException.of("kind", "kasl.policy.error.kind-unavailable");
        }
        if (pending(kind).isPresent()) {
            throw new ConflictException("kasl.policy.error.pending-exists");
        }
        Optional<PolicyDocument> current = current(kind);
        SortedMap<String, String> now = facts.current();
        PolicyDraftSource source = request.source() == null ? PolicyDraftSource.PREVIOUS : request.source();
        if (source == PolicyDraftSource.PREVIOUS && current.isEmpty()) {
            source = PolicyDraftSource.BLANK;
        }
        if (source == PolicyDraftSource.ANSWERS) {
            requireComplete(kind);
        }
        // 답으로 만드는 초안은 본문을 채운 채로 한 번에 넣는다: 만들지 못하면 빈 초안도 남지 않는다. 복사한 본문은 이미 저장본이다
        SanitizedHtml body = switch (source) {
            case ANSWERS -> template(kind, now);
            case BLANK -> sanitizer.sanitize("");
            case PREVIOUS -> sanitizer.sanitize(current.orElseThrow()
                    .bodyHtml());
        };
        // 도우미가 만든 항목의 요약값: 그 뒤에 손으로 고치지 않은 항목을 "직접 수정한 항목"으로 보지 않는다. 복사한 초안은 시행 중인 버전의 요약값을 이어받는다
        @Nullable
        Map<String, String> generated = switch (source) {
            case ANSWERS -> PolicySections.hashes(body.html());
            case BLANK -> null;
            case PREVIOUS -> repository.generatedSections(current.orElseThrow()
                    .id())
                    .orElse(null);
        };
        // 복사한 본문은 시행 중인 버전의 설정으로 쓴 글이다: 그 요약을 이어받아야 그 뒤에 달라진 설정을 시행할 때 확인받는다
        Map<String, String> basis = source == PolicyDraftSource.PREVIOUS
                ? current.orElseThrow()
                        .facts()
                : factsUsed(kind, now);
        long id;
        try {
            id = repository.insertDraft(kind, body.html(), body.version(), basis, generated, admin.id(),
                    clock.instant());
        } catch (DuplicateKeyException e) {
            // 두 사람이 동시에 만들었다.
            throw new ConflictException("kasl.policy.error.pending-exists");
        }
        PolicyDocument created = require(id);
        auditLog.record(entry(PolicyAuditAction.DRAFT_CREATE, created).detail("source", source.name()
                .toLowerCase(Locale.ROOT))
                .build());
        return detail(created);
    }

    /**
     * 초안의 항목들(제목 h2마다)과 지금의 사실·답으로 다시 만든 모습. 도우미의 "변경되는 항목만 선택해 반영"이 쓴다. 항목은 본문 차례이고, 템플릿에만 있는 항목(사이트 설정이 바뀌어 새로 생긴 조
     * 등)은 넣을 자리에 끼운다. 템플릿의 항목과는 제목으로, 없으면 번호를 뗀 제목으로 맞춘다. 지금의 템플릿에 없는 항목은 다시 만들 수 없다({@code regeneratedHtml}이
     * {@code null}). 도우미가 만들었던 것인지 관리자가 더한 것인지는 {@link PolicySectionState}로 나눈다.
     *
     * @throws ConflictException
     *             초안이 아닐 때
     */
    @Transactional(readOnly = true)
    public PolicySectionsView sections(long id) {
        PolicyDocument document = requireDraft(id);
        SanitizedHtml regenerated = template(document.kind(), facts.current());
        Map<String, String> generated = repository.generatedSections(id)
                .orElse(Map.of());
        List<PolicySections.Section> body = PolicySections.split(document.bodyHtml());
        List<PolicySections.Section> template = PolicySections.split(regenerated.html());
        SortedMap<Integer, Integer> matches = PolicySections.match(template, body);
        Map<Integer, PolicySections.Section> freshOf = new HashMap<>();
        matches.forEach((fresh, current) -> freshOf.put(current, template.get(fresh)));
        List<PolicySectionsView.PolicySection> views = new ArrayList<>();
        for (int at = 0; at <= body.size(); at++) {
            for (int i = 0; i < template.size(); i++) {
                if (!matches.containsKey(i) && PolicySections.position(i, matches, body.size()) == at) {
                    String html = template.get(i)
                            .html();
                    views.add(new PolicySectionsView.PolicySection(template.get(i)
                            .heading(), RenderedHtml.empty(), renderSection(document, html), false, true,
                            placeholders(html),
                            PolicySectionState.MISSING));
                }
            }
            if (at < body.size()) {
                views.add(sectionView(document, body.get(at), freshOf.get(at), generated));
            }
        }
        return new PolicySectionsView(document.id(), document.lockVersion(), views, numbersDiffer(template, body,
                matches), renderSection(document, document.bodyHtml()), renderSection(document, regenerated.html()));
    }

    /** 본문에 있는 항목 하나. {@code fresh}는 지금의 템플릿의 같은 항목이고, 없으면 {@code null}이다. */
    private PolicySectionsView.PolicySection sectionView(PolicyDocument document, PolicySections.Section section,
            PolicySections.@Nullable Section fresh, Map<String, String> generated) {
        String heading = section.heading();
        String hash = PolicySections.hash(section.html());
        String next = fresh == null ? null : PolicySections.withNumberOf(fresh, heading);
        boolean differs = next != null && !hash.equals(PolicySections.hash(next));
        PolicySectionState state = fresh != null
                ? PolicySectionState.PRESENT
                : generated.containsKey(heading) ? PolicySectionState.RETIRED : PolicySectionState.OWN;
        // 다시 만들어도 같은 항목은 잃을 내용이 없으므로 고친 항목으로 보이지 않는다
        boolean edited = (next == null || differs) && !hash.equals(generated.get(heading));
        return new PolicySectionsView.PolicySection(heading, renderSection(document, section.html()),
                next == null ? null : renderSection(document, next), edited, differs, placeholders(section.html()),
                state);
    }

    /** 항목의 번호가 템플릿과 다르거나, 없는 항목을 넣으면 같은 번호가 둘이 되는지. */
    private static boolean numbersDiffer(List<PolicySections.Section> template, List<PolicySections.Section> body,
            SortedMap<Integer, Integer> matches) {
        List<String> numbers = new ArrayList<>(body.stream()
                .map(section -> PolicySections.number(section.heading()))
                .toList());
        for (int i = 0; i < template.size(); i++) {
            String number = PolicySections.number(template.get(i)
                    .heading());
            Integer current = matches.get(i);
            if (current == null) {
                numbers.add(number);
            } else if (!number.equals(numbers.get(current))) {
                return true;
            }
        }
        numbers.removeIf(String::isEmpty);
        return new HashSet<>(numbers).size() < numbers.size();
    }

    /**
     * 초안을 시행하는 화면이 쓰는 값: 먼저 채울 것, 시스템이 확인한 것, 관리자에게 물을 것, 시행일의 권장 값.
     *
     * @throws ConflictException
     *             초안이 아닐 때
     */
    @Transactional(readOnly = true)
    public PolicyEnforcementView enforcement(long id) {
        PolicyDocument document = requireDraft(id);
        PolicyEnforceChecks.Review review = review(document, facts.current());
        LocalDate today = KstTime.today(clock);
        return new PolicyEnforcementView(document.id(), document.kind(), document.version(), document.lockVersion(),
                render(document, KaslLocales.ADMIN_LOCALE), previousVersion(document), hasCurrent(document.kind()),
                document.kind() == PolicyKind.TERMS ? termsAudience() : null, review.blockers(), review.items(),
                review.processorName(), review.questions(), review.overseas(), review.token(),
                recommendedEffectiveDate(document, false, today),
                adverseAsked(document) ? recommendedEffectiveDate(document, true, today) : null,
                majorAsked(document) ? recommendedEffectiveDate(document, true, today) : null, noticeRequired(document),
                document.kind() == PolicyKind.INTERNAL_PLAN);
    }

    /** 초안을 판정한다. 시행 화면의 조회와 시행이 같은 판정을 쓴다. */
    private PolicyEnforceChecks.Review review(PolicyDocument document, SortedMap<String, String> now) {
        PolicyKind kind = document.kind();
        String body = document.bodyHtml();
        Map<String, String> input = draftInput(now, questions.templateAnswers());
        String template = template(kind, now).html();
        SortedMap<String, String> originFacts = new TreeMap<>(document.facts());
        String start = now.get(PolicyImports.FACT_TRAINING_START);
        if (start != null) {
            // 요약에 없으면 그 본문에 첫 교육 문장이 없다는 뜻이다. 답이 바뀌어 생긴 문장을 설정이 바뀐 것으로 보지 않는다
            originFacts.putIfAbsent(PolicyImports.FACT_TRAINING_START, start);
        }
        String origin = now.equals(originFacts)
                ? template
                : template(kind, originFacts).html();
        String previous = repository.findPrevious(kind, document.version())
                .map(PolicyDocument::bodyHtml)
                .orElse(null);
        List<PolicyFactView> changed = factViews(document, now).stream()
                .filter(PolicyFactView::changed)
                .toList();
        return checks.review(new PolicyEnforceChecks.Input(kind, body, template, origin, previous, repository
                .generatedSections(document.id())
                .orElse(Map.of()), input, changed, contacts.processorName(), !processorNameMissing(document),
                renameFrom(document), templates.guestArticle(kind, now), agencyMismatch(document), overseas(kind,
                        input),
                overseasUnanswered(kind)));
    }

    /** 처리방침의 국외 이전에 관한 답: 서버가 있는 국가와, 시행하면 버전에 고정되어 공개 폼이 안내할 목록. */
    private PolicyEnforceChecks.@Nullable Overseas overseas(PolicyKind kind, Map<String, String> input) {
        return kind == PolicyKind.PRIVACY_POLICY
                ? new PolicyEnforceChecks.Overseas(PolicyTemplates.noOverseasTransfer(input),
                        questions.hostingCountries(), questions.overseasView())
                : null;
    }

    /** 처리방침을 시행하기 전에 꼭 답해야 하는 국외 이전 질문이 남았는지. 공개 폼이 이 답으로 안내하고 동의를 받으므로, 본문을 직접 채웠어도 답이 없으면 시행하지 않는다. */
    private boolean overseasUnanswered(PolicyKind kind) {
        return kind == PolicyKind.PRIVACY_POLICY && questions.overseasTransfers()
                .isEmpty();
    }

    /**
     * 초안의 항목 하나를 지금의 사실과 초안 작성 도우미의 답으로 다시 만든다. 저장한 본문에서 그 제목의 항목만 바꾸고 나머지는 그대로 둔다. 초안에 없는 템플릿의 항목이면 템플릿 차례의 자리에 넣는다.
     * 관리자가 고친 항목의 번호는 지킨다. 다시 만든 항목의 요약값을 적어 두어, 그 뒤에 손으로 고치지 않았으면 "직접 수정한 항목"으로 보지 않는다. 감사 로그에 항목 제목과 직접 수정한 항목이었는지,
     * 새로 넣었는지를 남긴다.
     *
     * @throws ConflictException
     *             초안이 아닐 때, 화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws InvalidInputException
     *             본문에도 지금의 템플릿에도 그 제목의 항목이 없을 때, 본문에는 있지만 지금의 템플릿에 없을 때
     */
    @Transactional
    public PolicyDocumentDetail regenerateSection(AdminPrincipal admin, long id, PolicySectionRequest request) {
        PolicyDocument document = requireDraft(id);
        String heading = request.heading();
        SortedMap<String, String> now = facts.current();
        List<PolicySections.Section> current = PolicySections.split(document.bodyHtml());
        List<PolicySections.Section> template = PolicySections.split(template(document.kind(), now).html());
        SortedMap<Integer, Integer> matches = PolicySections.match(template, current);
        Map<String, String> generated = new LinkedHashMap<>(repository.generatedSections(id)
                .orElse(Map.of()));
        Optional<PolicySections.Section> target = PolicySections.find(document.bodyHtml(), heading);
        String fresh;
        String replaced;
        boolean edited = false;
        if (target.isPresent()) {
            PolicySections.Section found = target.get();
            fresh = matches.entrySet()
                    .stream()
                    .filter(match -> current.get(match.getValue())
                            .equals(found))
                    .findFirst()
                    .map(match -> PolicySections.withNumberOf(template.get(match.getKey()), heading))
                    .orElseThrow(() -> InvalidInputException.of("heading", "kasl.policy.error.section-unavailable"));
            edited = !PolicySections.hash(found.html())
                    .equals(generated.get(heading));
            replaced = PolicySections.replace(document.bodyHtml(), found, fresh);
        } else {
            int missing = IntStream.range(0, template.size())
                    .filter(i -> !matches.containsKey(i) && template.get(i)
                            .heading()
                            .equals(heading))
                    .findFirst()
                    .orElseThrow(() -> InvalidInputException.of("heading", "kasl.policy.error.section-missing"));
            fresh = template.get(missing)
                    .html();
            int at = PolicySections.position(missing, matches, current.size());
            int offset = at < current.size()
                    ? current.get(at)
                            .start()
                    : document.bodyHtml()
                            .length();
            replaced = new StringBuilder(document.bodyHtml()).insert(offset, fresh)
                    .toString();
        }
        SanitizedHtml body = sanitizer.sanitize(replaced);
        generated.put(heading, PolicySections.hash(fresh));
        // 다시 만들 항목이 더 없으면 본문은 지금의 설정으로 만든 것이므로 설정 요약도 지금 값으로 적는다. 그대로 두면 다 다시 만들어도 "갱신이 필요합니다"가 남는다
        int changed = upToDate(template, PolicySections.split(body.html()), generated)
                ? repository.updateComposed(id, request.lockVersion(), body.html(), body.version(), generated,
                        factsUsed(document.kind(), now), admin.id(), clock.instant())
                : repository.updateSection(id, request.lockVersion(), body.html(), body.version(), generated, admin
                        .id(), clock.instant());
        if (changed == 0) {
            throw new ConflictException();
        }
        PolicyDocument updated = require(id);
        auditLog.record(entry(PolicyAuditAction.DRAFT_SECTION_REGENERATE, updated).detail("heading", heading)
                .detail("edited", edited)
                .detail("inserted", target.isEmpty())
                .build());
        return detail(updated);
    }

    /**
     * 설정이 바뀌어 지금의 템플릿에서 없어진 항목({@link PolicySectionState#RETIRED})을 초안에서 지운다. 나머지 항목이 도우미가 만든 그대로이고 지금의 템플릿과 번호만 다르면,
     * 지금의 템플릿으로 바꿔 뒤 항목의 번호와 본문이 가리키는 번호까지 맞춘다(전체 변경과 같은 결과다). 관리자가 고치거나 더한 항목이 있거나 다시 만들 항목이 남았으면 그 항목만 지우고 번호는 그대로
     * 둔다: 고친 글을 확인 없이 덮어쓰지 않고, 고친 글 속의 번호가 이 문서의 조인지 법령의 조인지 알 수 없다. 번호가 어긋나면 {@link #sections}의 {@code numbersDiffer}가
     * 알린다.
     *
     * @throws ConflictException
     *             초안이 아닐 때, 화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws InvalidInputException
     *             본문에 그 제목의 항목이 없을 때, 지금의 템플릿에 있거나 관리자가 직접 더한 항목일 때
     */
    @Transactional
    public PolicyDocumentDetail removeSection(AdminPrincipal admin, long id, PolicySectionRequest request) {
        PolicyDocument document = requireDraft(id);
        String heading = request.heading();
        SortedMap<String, String> now = facts.current();
        SanitizedHtml fresh = template(document.kind(), now);
        List<PolicySections.Section> current = PolicySections.split(document.bodyHtml());
        List<PolicySections.Section> template = PolicySections.split(fresh.html());
        SortedMap<Integer, Integer> matches = PolicySections.match(template, current);
        Map<String, String> generated = new LinkedHashMap<>(repository.generatedSections(id)
                .orElse(Map.of()));
        PolicySections.Section target = PolicySections.find(document.bodyHtml(), heading)
                .orElseThrow(() -> InvalidInputException.of("heading", "kasl.policy.error.section-missing"));
        if (!generated.containsKey(heading) || matches.containsValue(current.indexOf(target))) {
            throw InvalidInputException.of("heading", "kasl.policy.error.section-not-retired");
        }
        boolean edited = !PolicySections.hash(target.html())
                .equals(generated.get(heading));
        SanitizedHtml rest = sanitizer.sanitize(PolicySections.replace(document.bodyHtml(), target, ""));
        boolean renumbered = PolicySections.differsOnlyInNumbers(template, PolicySections.split(rest.html()),
                generated);
        SanitizedHtml body = renumbered ? fresh : rest;
        if (renumbered) {
            generated.clear();
            generated.putAll(PolicySections.hashes(body.html()));
        } else {
            generated.remove(heading);
        }
        int changed = renumbered || upToDate(template, PolicySections.split(body.html()), generated)
                ? repository.updateComposed(id, request.lockVersion(), body.html(), body.version(), generated,
                        factsUsed(document.kind(), now), admin.id(), clock.instant())
                : repository.updateSection(id, request.lockVersion(), body.html(), body.version(), generated, admin
                        .id(), clock.instant());
        if (changed == 0) {
            throw new ConflictException();
        }
        PolicyDocument updated = require(id);
        auditLog.record(entry(PolicyAuditAction.DRAFT_SECTION_REMOVE, updated).detail("heading", heading)
                .detail("edited", edited)
                .detail("renumbered", renumbered)
                .build());
        return detail(updated);
    }

    /** 템플릿의 항목이 본문에 모두 있고 내용도 같으며, 도우미가 만들었던 항목 가운데 지금의 템플릿에서 없어진 것이 본문에 남지 않았는지. 관리자가 더한 항목은 상관없다. */
    private static boolean upToDate(List<PolicySections.Section> template, List<PolicySections.Section> body,
            Map<String, String> generated) {
        SortedMap<Integer, Integer> matches = PolicySections.match(template, body);
        if (matches.size() < template.size()) {
            return false;
        }
        boolean same = matches.entrySet()
                .stream()
                .allMatch(match -> {
                    PolicySections.Section section = body.get(match.getValue());
                    String fresh = PolicySections.withNumberOf(template.get(match.getKey()), section.heading());
                    return PolicySections.hash(section.html())
                            .equals(PolicySections.hash(fresh));
                });
        return same && IntStream.range(0, body.size())
                .filter(i -> !matches.containsValue(i))
                .noneMatch(i -> generated.containsKey(body.get(i)
                        .heading()));
    }

    /**
     * 초안의 본문 전체를 초안 작성 도우미의 답과 지금의 사실로 만든 본문으로 바꾼다. 화면이 바뀌는 차이를 보이고 확인을 받은 뒤 부른다. 항목마다의 요약값을 새로 적어 "직접 수정한 항목"을 다시 가린다.
     * 본문이 모두 지금의 사실로 만든 것이므로 초안의 설정 요약도 지금 값으로 적는다.
     *
     * @throws ConflictException
     *             초안이 아닐 때, 화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws PolicyDraftIncompleteException
     *             채우지 않은 답이나 설정이 있을 때({@link #missing})
     */
    @Transactional
    public PolicyDocumentDetail compose(AdminPrincipal admin, long id, PolicyComposeRequest request) {
        PolicyDocument document = requireDraft(id);
        requireComplete(document.kind());
        SortedMap<String, String> now = facts.current();
        SanitizedHtml body = template(document.kind(), now);
        boolean replaced = !plainText(document.bodyHtml()).isEmpty();
        if (repository.updateComposed(id, request.lockVersion(), body.html(), body.version(),
                PolicySections.hashes(body.html()), factsUsed(document.kind(), now), admin.id(), clock
                        .instant()) == 0) {
            throw new ConflictException();
        }
        PolicyDocument updated = require(id);
        auditLog.record(entry(PolicyAuditAction.DRAFT_COMPOSE, updated).detail("replaced", replaced)
                .build());
        return detail(updated);
    }

    /**
     * "이름만 바꾼 새 버전" 도우미: 초안의 본문에 적힌 옛 처리자 이름(직전 버전의 이름)을 지금 이름으로 바꾼 본문을 준다. 저장하지 않는다: 화면이 차이를 보이고 확인을 받은 뒤 편집기에 넣고,
     * 관리자가 저장한다.
     *
     * @throws ConflictException
     *             초안이 아닐 때
     * @throws InvalidInputException
     *             바꿀 옛 이름이 없을 때(직전 버전의 이름이 지금 이름과 같거나 본문에 없다)
     */
    @Transactional(readOnly = true)
    public PolicyRenameView renameProcessor(long id) {
        PolicyDocument document = requireDraft(id);
        String from = renameFrom(document);
        String to = contacts.processorName();
        if (from == null || to == null) {
            throw InvalidInputException.of("processorName", "kasl.policy.error.rename-unavailable");
        }
        PolicyTemplates.Renamed renamed = PolicyTemplates.renameProcessor(document.bodyHtml(), from, to);
        SanitizedHtml body = sanitizer.sanitize(renamed.html());
        return new PolicyRenameView(from, to, body.html(), renderSection(document, body.html()), renamed.count());
    }

    /**
     * 도우미의 미리보기: 보낸 답으로 만든 질문마다의 문단과, 전체를 달라고 했으면({@code full}) 그 답으로 채운 문서 전체의 초안(정화한 HTML). 저장하지 않는다.
     */
    @Transactional(readOnly = true)
    public PolicyPreviewView preview(PolicyPreviewRequest request) {
        PolicyQuestions.Preview preview = questions.preview(request);
        if (!request.full()) {
            return preview.view();
        }
        SanitizedHtml draft = template(request.kind(), facts.current(), preview.templateAnswers(), preview.fills());
        return new PolicyPreviewView(preview.view()
                .questions(), draft.html());
    }

    /**
     * 저장한 답으로 그 종류의 초안을 만들거나 초안에 넣기 전에 채워야 하는 것. 비어 있으면 만들 수 있다. 화면에서 채울 수 없는 자리({@link PolicyPlaceholders#ELSEWHERE})는
     * 막지 않으므로 여기에 없다.
     */
    @Transactional(readOnly = true)
    public PolicyMissingItems missing(PolicyKind kind) {
        PolicyMissingItems asked = questions.missing(kind);
        Set<PolicyMissingSetting> unset = EnumSet.noneOf(PolicyMissingSetting.class);
        unset.addAll(asked.settings());
        for (String key : templates.remainingKeys(kind, draftInput(facts.current(), questions.templateAnswers()),
                contacts.processorName(), questions.fills())) {
            PolicyMissingSetting setting = PolicyPlaceholders.SETTINGS.get(key);
            if (setting != null) {
                unset.add(setting);
            }
        }
        return new PolicyMissingItems(asked.questions(), List.copyOf(unset));
    }

    private void requireComplete(PolicyKind kind) {
        PolicyMissingItems missing = missing(kind);
        if (!missing.none()) {
            throw new PolicyDraftIncompleteException(missing);
        }
    }

    /** 지금의 사실과 사이트 설정의 값, 초안 작성 도우미의 답으로 채운 템플릿(정화한 것). */
    private SanitizedHtml template(PolicyKind kind, SortedMap<String, String> now) {
        return template(kind, now, questions.templateAnswers(), questions.fills());
    }

    private SanitizedHtml template(PolicyKind kind, SortedMap<String, String> now, Map<String, String> answers,
            Map<String, PolicyTemplates.Fill> fills) {
        return sanitizer.sanitize(templates.draft(kind, draftInput(now, answers), contacts.processorName(), fills));
    }

    /** 두 초안의 글이 같은지 비교하는 데만 쓰는 본문. 저장하거나 화면에 내지 않으므로 정화하지 않는다. */
    private String draftText(PolicyKind kind, Map<String, String> values, Map<String, String> answers,
            Map<String, PolicyTemplates.Fill> fills) {
        return templates.draft(kind, draftInput(values, answers), contacts.processorName(), fills);
    }

    private Map<String, String> draftInput(Map<String, String> now, Map<String, String> answers) {
        // 처리자 이름과 보호책임자·접수 부서는 문서마다 받지 않고 사이트 설정 한 곳에서 온다. 보호책임자 등은 템플릿에만 넘기고 버전의 사실에는 요약값만 남는다.
        // 도우미의 답 가운데 문장 구조를 정하는 것(AI 학습 활용, 수탁자 없음, 운영 위탁)도 템플릿에만 넘긴다
        Map<String, String> input = new LinkedHashMap<>(now);
        input.putAll(contacts.draftValues());
        input.putAll(answers);
        // 제공받는 자 목록도 템플릿에만 넘긴다. 연락처가 담길 수 있어 버전의 사실에는 남기지 않는다("갱신 필요"는 목록의 버전 사실로 뜬다)
        for (PolicyRecipient recipient : recipients()) {
            input.putAll(recipient.draftValues());
        }
        return input;
    }

    private RenderedHtml renderSection(PolicyDocument document, String html) {
        return bodies.render(Owner.of(TARGET, document.id()), html, KaslLocales.ADMIN_LOCALE);
    }

    /**
     * 초안의 본문을 고친다.
     *
     * @throws ConflictException
     *             초안이 아닐 때(시행 중인 버전은 고치지 않는다), 화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws InvalidInputException
     *             본문에 저장을 막는 문제가 있거나 이미지가 들어 있을 때
     */
    @Transactional
    public PolicyDocumentDetail update(AdminPrincipal admin, long id, PolicyUpdateRequest request) {
        requireDraft(id);
        SanitizedHtml body = sanitizer.sanitize(request.bodyHtml());
        List<FieldMessage> errors = new ArrayList<>();
        for (Map.Entry<HtmlIssue, Integer> issue : body.issues()
                .entrySet()) {
            errors.add(FieldMessage.of("bodyHtml", issue.getKey()
                    .messageKey(), issue.getValue()));
        }
        if (!body.fileIds()
                .isEmpty() || body.droppedImages() > 0) {
            errors.add(FieldMessage.of("bodyHtml", "kasl.policy.error.images-not-supported"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        if (repository.updateDraft(id, request.lockVersion(), body.html(), body.version(), admin.id(),
                clock.instant()) == 0) {
            throw new ConflictException();
        }
        PolicyDocument updated = require(id);
        auditLog.record(entry(PolicyAuditAction.DRAFT_UPDATE, updated).build());
        return detail(updated);
    }

    /**
     * 초안을 시행한다. 시행일이 오늘이면 바로 시행 중이 되고 앞의 버전은 이전 버전이 된다. 뒤의 날짜면 시행 예정이 된다.
     *
     * <p>
     * 필수 항목이 본문에 있는지는 시스템이 판정하고({@link PolicyEnforceChecks}), 판정하지 못한 것만 관리자에게 물은 답을 받는다. 내용이 실제와 같은지는 본문 확인 하나로 받는다.
     * 초안의 설정 요약과 지금 설정이 다르면 요약을 지금 값으로 적는다: 확인하지 않으면 시행 직후에도 "갱신 필요"가 남는다.
     *
     * @throws ConflictException
     *             초안이 아닐 때, 화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     * @throws PolicyEnforceReviewChangedException
     *             화면이 읽은 뒤에 시스템의 판정이나 물을 것이 달라졌을 때
     * @throws InvalidInputException
     *             본문이 비었거나 {@code [작성 필요} 표시가 남았을 때, 시행일이 지난 날짜일 때, 권장 예고 일수보다 이른데 사유가 없을 때, 회원에게 불리한 약관 변경의 시행일이 30일
     *             뒤보다 이를 때, 본문을 확인하지 않았거나 물은 것에 답하지 않았을 때, 이용약관을 바꾸면서 불리한 변경인지 답하지 않았을 때(묻지 않는 문서에 답을 보냈을 때도), 내부 관리계획에
     *             승인 기록이 없거나 승인일이 앞날일 때
     */
    @Transactional
    public PolicyDocumentDetail enforce(AdminPrincipal admin, long id, PolicyEnforceRequest request) {
        PolicyDocument document = requireDraft(id);
        if (document.lockVersion() != request.lockVersion()) {
            throw new ConflictException();
        }
        SortedMap<String, String> current = facts.current();
        PolicyEnforceChecks.Review review = review(document, current);
        requireNoBlockers(document, review);
        if (!review.token()
                .equals(request.reviewToken())) {
            throw new PolicyEnforceReviewChangedException();
        }
        LocalDate today = KstTime.today(clock);
        LocalDate date = request.effectiveDate();
        List<FieldMessage> errors = new ArrayList<>();
        if (!Boolean.TRUE.equals(request.bodyConfirmed())) {
            errors.add(FieldMessage.of("bodyConfirmed", "kasl.policy.error.body-unconfirmed"));
        }
        Map<String, PolicyEnforceAnswer> answers = Objects.requireNonNullElse(request.answers(), Map.of());
        checkAnswers(review.questions(), answers, errors);
        boolean majorAsked = majorAsked(document);
        boolean major = Boolean.TRUE.equals(request.majorChange());
        boolean reconsent = Boolean.TRUE.equals(request.reconsentRequired());
        if (!majorAsked && (major || reconsent)) {
            errors.add(FieldMessage.of("majorChange", "kasl.policy.error.major-not-asked"));
        } else if (reconsent && !major) {
            errors.add(FieldMessage.of("reconsentRequired", "kasl.policy.error.reconsent-needs-major"));
        }
        boolean adverseAsked = adverseAsked(document);
        String adverseSuffix = switch (termsAudience()) {
            case MEMBERS -> "";
            case GUESTS -> ".guest";
            case BOTH -> ".both";
            case BUYERS -> ".buyers";
        };
        Boolean adverseAnswer = request.adverseChange();
        if (adverseAsked && adverseAnswer == null) {
            errors.add(FieldMessage.of("adverseChange", "kasl.policy.error.terms-adverse-unanswered" + adverseSuffix));
        } else if (!adverseAsked && adverseAnswer != null) {
            errors.add(FieldMessage.of("adverseChange", "kasl.policy.error.terms-adverse-not-asked" + adverseSuffix));
        }
        boolean adverse = Boolean.TRUE.equals(adverseAnswer);
        LocalDate recommended = recommendedEffectiveDate(document, major || adverse, today);
        // 권장 예고 일수보다 이른 시행은 막지 않고 사유를 받는다. 회원에게 불리한 약관 변경만 약관이 약속한 기간이라 사유가 있어도 막는다
        // 파는 사이트의 약관은 불리하지 않은 변경도 7일 전부터, 바꾸는 이유와 함께 알린다고 약속한다(소비자보호 지침 Ⅲ.4.가)
        boolean noticeRequired = noticeRequired(document);
        boolean early = !adverse && !noticeRequired && !date.isBefore(today) && date.isBefore(recommended);
        String changeReason = blankToNull(request.changeReason());
        if (noticeRequired && changeReason == null) {
            errors.add(FieldMessage.of("changeReason", "kasl.policy.error.change-reason-required"));
        } else if (!noticeRequired && changeReason != null) {
            errors.add(FieldMessage.of("changeReason", "kasl.policy.error.change-reason-not-asked"));
        }
        String earlyReason = blankToNull(request.earlyReason());
        if (adverseAsked && adverse && date.isBefore(recommended)) {
            errors.add(FieldMessage.of("effectiveDate", "kasl.policy.error.terms-adverse-notice" + adverseSuffix,
                    recommended.toString()));
        } else if (date.isBefore(today)) {
            errors.add(FieldMessage.of("effectiveDate", "kasl.policy.error.effective-date-past"));
        } else if (noticeRequired && date.isBefore(recommended)) {
            errors.add(FieldMessage.of("effectiveDate", "kasl.policy.error.terms-notice", recommended.toString()));
        } else if (early && earlyReason == null) {
            errors.add(FieldMessage.of("earlyReason", "kasl.policy.error.early-reason-required",
                    ChronoUnit.DAYS.between(today, recommended), ChronoUnit.DAYS.between(today, date),
                    recommended.toString()));
        }
        PolicyApprovalRequest approvalRequest = request.approval();
        if (approvalRequest == null && document.kind() == PolicyKind.INTERNAL_PLAN) {
            errors.add(FieldMessage.of("approval", "kasl.policy.error.approval-required"));
        }
        if (approvalRequest != null && approvalRequest.approvedOn()
                .isAfter(today)) {
            errors.add(FieldMessage.of("approval.approvedOn", "kasl.policy.error.approval-date-future"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        PolicyApproval approval = approvalRequest == null
                ? null
                : new PolicyApproval(approvalRequest.name()
                        .strip(),
                        approvalRequest.title()
                                .strip(),
                        approvalRequest.approvedOn(), blankToNull(approvalRequest.reference()));
        Instant now = clock.instant();
        boolean immediate = date.equals(today);
        Instant effectiveFrom = immediate ? now : KstTime.startOfDay(date);
        if (immediate) {
            // 시행 중인 버전은 종류마다 하나다: 앞의 버전을 먼저 이전 버전으로 돌린다.
            repository.archiveCurrent(document.kind(), effectiveFrom, now);
        }
        // 이용약관의 불리한 변경도 같은 열에 적는다. 회원이 없는 사이트에는 다시 동의를 받을 사람이 없다: 불리한 변경이라는 표시(예고 화면)만 남긴다
        repository.markChange(id, major || adverse, reconsent || (adverse && termsAudience().members()),
                changeReason);
        // 제목의 이름은 시행할 때의 이름이다: 초안을 만든 뒤 이름이 바뀌어도 옛 제목으로 시행되지 않는다
        // 시행 기록: 그때의 법 문구 개정 버전과 초안 작성 도우미의 질문별 버전, 확인한 것. 도우미의 답의 값은 국외 이전만 남긴다(다른 답에는 연락망의 이름·전화가 있다)
        String processorName = contacts.processorName();
        Map<String, Object> system = PolicyEnforcementJson.system(review);
        Map<String, Object> human = PolicyEnforcementJson.human(review, answers);
        Map<String, Object> enforcement = new LinkedHashMap<>();
        enforcement.put("wording", PolicyTemplates.WORDING_REVISION.get(document.kind()));
        enforcement.put("questions", questions.revisions(document.kind()));
        Optional<List<OverseasTransfer>> overseas = document.kind() == PolicyKind.PRIVACY_POLICY
                ? questions.overseasTransfers()
                : Optional.empty();
        overseas.ifPresent(transfers -> enforcement.put(PolicyDocumentRepository.OVERSEAS, PolicyOverseas.toJson(
                transfers)));
        if (processorName != null) {
            enforcement.put(PolicyDocumentRepository.ENFORCED_PROCESSOR_NAME, processorName);
        }
        enforcement.put(PolicyDocumentRepository.REVIEW, Map.of("system", system, "human", human));
        SortedMap<String, String> used = factsUsed(document.kind(), current);
        // 요약은 시행할 때의 값이다: 확인받은 설정, 글에 적히지 않는 설정, 답이 바뀌어 넣거나 뺄 첫 교육 시기까지 지금 값으로 다시 적는다
        boolean factsChanged = !used.equals(document.facts());
        if (repository.enforceDraft(id, request.lockVersion(),
                immediate ? PolicyStatus.CURRENT : PolicyStatus.SCHEDULED,
                effectiveFrom, approval, processorName, enforcement, factsChanged ? used : null,
                admin.id(),
                now) == 0) {
            throw new ConflictException();
        }
        if (document.kind() == PolicyKind.CHILD_PRIVACY) {
            repository.markPrivacyChecked(id, alignedPrivacyVersion(date).orElse(null));
        }
        PolicyDocument enforced = require(id);
        AuditEntry.Builder enforcedEntry = entry(immediate ? PolicyAuditAction.ENFORCE : PolicyAuditAction.SCHEDULE,
                enforced).detail("effectiveDate", date.toString())
                .detail("majorChange", enforced.majorChange())
                .detail("reconsentRequired", enforced.reconsentRequired())
                .detail("systemChecked", system)
                .detail("humanConfirmed", human);
        if (adverseAsked) {
            enforcedEntry.detail("adverseChange", adverse);
        }
        if (changeReason != null) {
            enforcedEntry.detail("changeReason", changeReason);
        }
        if (processorName != null) {
            enforcedEntry.detail("processorName", processorName);
        }
        if (early) {
            // 권장보다 이른 시행의 기록: 권장 시행일, 실제 예고 일수, 사유
            enforcedEntry.detail("recommendedEffectiveDate", recommended.toString())
                    .detail("noticeDays", ChronoUnit.DAYS.between(today, date))
                    .detail("earlyReason", earlyReason);
        }
        auditLog.record(enforcedEntry.build());
        if (approval != null) {
            auditLog.record(entry(PolicyAuditAction.APPROVAL, enforced).detail("approvedBy", approval.name())
                    .detail("title", approval.title())
                    .detail("approvedOn", approval.approvedOn()
                            .toString())
                    .detail("reference", approval.reference())
                    .build());
        }
        return detail(enforced);
    }

    /** 채울 것이 남았으면 시행하지 않는다. */
    private static void requireNoBlockers(PolicyDocument document, PolicyEnforceChecks.Review review) {
        List<FieldMessage> errors = review.blockers()
                .stream()
                .map(blocker -> switch (blocker.type()) {
                    case PLACEHOLDERS -> FieldMessage.of("bodyHtml", "kasl.policy.error.placeholders-remain",
                            placeholders(document.bodyHtml()));
                    case EMPTY_BODY -> FieldMessage.of("bodyHtml", "kasl.policy.error.empty-body");
                    case OVERSEAS_ANSWERS -> FieldMessage.of("overseas", "kasl.policy.error.overseas-unanswered");
                })
                .toList();
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
    }

    /** 물은 것마다 고를 수 있는 답을 했는지. 묻지 않은 것의 답은 받지 않는다. */
    private static void checkAnswers(List<PolicyEnforceQuestion> questions, Map<String, PolicyEnforceAnswer> answers,
            List<FieldMessage> errors) {
        Set<String> asked = new HashSet<>();
        for (PolicyEnforceQuestion question : questions) {
            asked.add(question.id());
            PolicyEnforceAnswer answer = answers.get(question.id());
            if (answer == null || !question.options()
                    .contains(answer)) {
                errors.add(FieldMessage.of("answers." + question.id(), "kasl.policy.error.answer-required"));
            }
        }
        for (String id : answers.keySet()) {
            if (!asked.contains(id)) {
                errors.add(FieldMessage.of("answers." + id, "kasl.policy.error.answer-unknown"));
            }
        }
    }

    /**
     * 시행 예정을 취소해 초안으로 되돌린다(시행일과 승인 기록을 지운다). 예고 중에 잘못을 찾았을 때 쓴다.
     *
     * @throws ConflictException
     *             시행 예정이 아닐 때
     */
    @Transactional
    public PolicyDocumentDetail cancelSchedule(AdminPrincipal admin, long id) {
        PolicyDocument document = require(id);
        if (repository.revertScheduled(id, admin.id(), clock.instant()) == 0) {
            throw new ConflictException("kasl.policy.error.not-scheduled");
        }
        Instant effectiveFrom = document.effectiveFrom();
        auditLog.record(entry(PolicyAuditAction.SCHEDULE_CANCEL, document)
                .detail("effectiveDate", effectiveFrom == null
                        ? null
                        : KstTime.toDate(effectiveFrom)
                                .toString())
                .build());
        return detail(require(id));
    }

    /**
     * 초안을 지운다.
     *
     * @throws ConflictException
     *             초안이 아닐 때(시행 예정·시행 중·이전 버전은 지울 수 없다)
     */
    @Transactional
    public void delete(long id) {
        PolicyDocument document = requireDraft(id);
        if (repository.deleteDraft(id) == 0) {
            throw new ConflictException("kasl.policy.error.not-draft");
        }
        auditLog.record(entry(PolicyAuditAction.DRAFT_DELETE, document).build());
    }

    /**
     * 직전 버전(이 버전보다 앞서 시행된 버전)과 이 버전의 본문을 함께 준다. 비교표는 화면이 두 본문으로 만든다.
     *
     * @throws NotFoundException
     *             없는 버전
     */
    @Transactional(readOnly = true)
    public PolicyComparison compare(long id) {
        PolicyDocument document = require(id);
        PolicyComparisonSide previous = repository.findPrevious(document.kind(), document.version())
                .map(this::side)
                .orElse(null);
        return new PolicyComparison(document.kind(), previous, side(document));
    }

    /**
     * 시행 시각이 된 시행 예정 버전을 시행하고 앞의 버전을 이전 버전으로 돌린다. 예약 작업이 부른다.
     *
     * @return 시행한 버전의 수
     */
    @Transactional
    public int enforceDue() {
        Instant now = clock.instant();
        int enforced = 0;
        for (PolicyDocument document : repository.findDue(now)) {
            Instant effectiveFrom = Objects.requireNonNull(document.effectiveFrom());
            repository.archiveCurrent(document.kind(), effectiveFrom, now);
            if (repository.activateScheduled(document.id(), now) == 0) {
                // 행을 잠그고 읽었으므로 일어나지 않는다. 일어나면 앞의 버전만 내려간 채 끝나지 않게 통째로 되돌린다.
                throw new IllegalStateException("시행 예정 버전을 시행하지 못했습니다: " + document.id());
            }
            auditLog.record(entry(PolicyAuditAction.ENFORCE, document)
                    .detail("effectiveDate", KstTime.toDate(effectiveFrom)
                            .toString())
                    .detail("majorChange", document.majorChange())
                    .detail("scheduled", true)
                    .build());
            enforced++;
        }
        return enforced;
    }

    /**
     * 처리방침이 바뀐(또는 바뀔) 뒤 아동용 개인정보 안내가 맞는지 확인했다고 적는다. 점검 알림 "아동용 개인정보 안내 확인"이 사라진다.
     *
     * @throws ConflictException
     *             확인할 것이 없을 때(아동용 안내나 처리방침이 없거나, 이미 그 처리방침의 버전에 맞춰 확인했을 때)
     */
    @Transactional
    public PolicyKindsView confirmChildPrivacyChecked() {
        ChildPrivacyCheck check = childPrivacyCheck()
                .orElseThrow(() -> new ConflictException("kasl.policy.error.nothing-to-check"));
        PolicyDocument child = latest(PolicyKind.CHILD_PRIVACY).orElseThrow();
        repository.markChildPrivacyChecked(check.privacyVersion());
        auditLog.record(entry(PolicyAuditAction.CHILD_PRIVACY_CHECK, child)
                .detail("privacyVersion", check.privacyVersion())
                .detail("previousPrivacyVersion", check.checkedPrivacyVersion())
                .build());
        return kinds();
    }

    // ---- 점검 알림과 다른 기능이 쓰는 조회 ----

    /**
     * 처리방침의 새 버전이 시행 예정이 되었거나 시행된 뒤 아직 확인하지 않은 아동용 안내. 비교하는 처리방침의 버전은 시행 예정인 버전이 있으면 그 버전, 없으면 시행 중인 버전이다: 예고 중에 알려야
     * 관리자가 아동용 안내도 같은 날로 예약할 수 있다. 시행 중이거나 시행 예정인 아동용 안내가 그 버전(또는 그 뒤의 버전)에 맞춰 확인되지 않았으면 알린다. 처리방침의 예약을 취소하면 비교할 버전이 시행
     * 중인 버전으로 돌아가 알림도 사라진다. 아동용 안내를 처리방침 없이 시행했다가 나중에 처리방침이 생긴 경우도 확인 대상이다.
     */
    @Transactional(readOnly = true)
    public Optional<ChildPrivacyCheck> childPrivacyCheck() {
        Optional<PolicyDocument> privacy = latest(PolicyKind.PRIVACY_POLICY);
        List<PolicyDocument> children = new ArrayList<>(
                repository.findByStatus(PolicyKind.CHILD_PRIVACY, PolicyStatus.SCHEDULED));
        children.addAll(repository.findByStatus(PolicyKind.CHILD_PRIVACY, PolicyStatus.CURRENT));
        if (privacy.isEmpty() || children.isEmpty()) {
            return Optional.empty();
        }
        Integer checked = null;
        for (PolicyDocument child : children) {
            Optional<Integer> value = repository.privacyCheckedVersion(child.id());
            if (value.isPresent() && (checked == null || value.get() > checked)) {
                checked = value.get();
            }
        }
        PolicyDocument target = privacy.get();
        if (checked != null && checked >= target.version()) {
            return Optional.empty();
        }
        return Optional.of(new ChildPrivacyCheck(children.get(0)
                .version(), target.version(), target.status(), Objects.requireNonNull(target.effectiveFrom()),
                checked));
    }

    /**
     * 만 14세 미만 가입을 켰는데 시행 중이거나 시행 예정인 아동용 개인정보 안내가 없는지. 작성지침이 권장하는 문서라 점검 알림만 띄우고 앱 시작은 막지 않는다.
     */
    @Transactional(readOnly = true)
    public boolean childPrivacyMissing() {
        return available(PolicyKind.CHILD_PRIVACY) && neitherCurrentNorScheduled(PolicyKind.CHILD_PRIVACY);
    }

    /**
     * 이용약관을 시행해 두어야 하는 까닭: 회원 가입을 받거나, 신고·임시조치를 하는 게시물을 받거나, 물건이나 유료 서비스를 판매하는 경우다. 어느 것도 아닌 사이트에는 시행하라고 알리지 않으므로 빈
     * 값이다(회원 모듈이나 신고 대상이 있으면 약관은 만들 수 있다).
     */
    public Optional<TermsPurpose> termsPurpose() {
        return PolicyTemplates.termsPurpose(facts.current());
    }

    /**
     * 공개 화면에 이용약관 페이지가 있는지: 이용약관을 만들 수 있는 사이트이거나(시행 전에는 준비 중이라고 알린다) 시행 중인 버전이 있다. 거짓이면 그 주소는 404다. 공개 화면이 푸터 링크를 뺄지
     * 정하는 데 쓴다.
     */
    @Transactional(readOnly = true)
    public boolean hasTermsPage() {
        return available(PolicyKind.TERMS) || hasCurrent(PolicyKind.TERMS);
    }

    /** 이용약관이 누구에게 적용되는지. */
    public TermsAudience termsAudience() {
        return PolicyTemplates.termsAudience(facts.current());
    }

    /**
     * 이용약관이 있어야 하는데({@link #termsPurpose()}) 시행 중이거나 시행 예정인 버전이 없으면 있어야 하는 까닭. 점검 알림이 쓴다.
     */
    @Transactional(readOnly = true)
    public Optional<TermsPurpose> termsMissing() {
        return neitherCurrentNorScheduled(PolicyKind.TERMS) ? termsPurpose() : Optional.empty();
    }

    /**
     * 시행 중인 이용약관이 비회원이 올린 게시물도 다루는지. 시행 중인 버전이 없으면 거짓이다. 비회원 댓글을 받을지 정하는 데 쓴다: 조치의 내용과 절차를 미리 약관에 밝혀야 한다(정보통신망법 제44조의2
     * ⑤).
     *
     * <p>
     * 본문을 읽지 않고 그 버전에 저장된 사이트 설정으로 판정한다. 시행할 때 달라진 설정을 본문에 반영했는지 확인받으므로 저장된 값이 곧 본문이 다루는 구성이고, 직접 쓴 약관도 같다. 지금의 설정은 보지
     * 않는다: 댓글을 껐다 켜도 시행 중인 약관은 그대로다.
     */
    @Transactional(readOnly = true)
    public boolean termsCoverGuests() {
        return current(PolicyKind.TERMS).filter(PolicyDocuments::coversGuests)
                .isPresent();
    }

    /**
     * 이용약관의 그 버전이 비회원이 올린 게시물도 다루는지. 시행 예정인 버전이 시행되면 비회원 댓글을 받는지 볼 때 쓴다.
     *
     * @throws NotFoundException
     *             그 버전이 없을 때
     */
    @Transactional(readOnly = true)
    public boolean termsCoverGuests(long id) {
        return coversGuests(require(id));
    }

    private static boolean coversGuests(PolicyDocument terms) {
        return switch (PolicyTemplates.termsAudience(terms.facts())) {
            case GUESTS, BOTH -> true;
            case MEMBERS, BUYERS -> false;
        };
    }

    /**
     * 비회원 댓글을 켰는데 시행 중인 이용약관이 비회원이 쓴 댓글을 다루지 않는지. 새 버전을 시행할 때까지 비회원 댓글을 받지 않으므로 사이트 공개 준비의 시행 단계가 할 일로 돌아온다. 시행 중인 버전이
     * 없으면 거짓이다 ({@link #termsMissing()}이 알린다).
     */
    @Transactional(readOnly = true)
    public boolean termsGuestsUncovered() {
        return PolicyTemplates.guestCommentsEnabled(facts.current()) && hasCurrent(PolicyKind.TERMS)
                && !termsCoverGuests();
    }

    /**
     * 비회원 댓글을 켰는데 그것을 다루는 이용약관이 시행 중이 아니라 받지 않고 있는지. 시행 중인 버전이 아예 없는 것도 센다({@link #termsGuestsUncovered()}는 세지 않는다).
     */
    @Transactional(readOnly = true)
    public boolean guestCommentsBlocked() {
        return PolicyTemplates.guestCommentsEnabled(facts.current()) && !termsCoverGuests();
    }

    /**
     * 비회원 댓글을 다루는 처리방침이 시행 중이면 그 버전 번호(글자), 아니면 {@code null}. 비회원 댓글을 받을지 정하는 데 쓴다: 받는 개인정보를 처리방침으로 먼저 공개해야 한다(보호법
     * 제30조, 서버가 국외이면 제28조의8 ① 3호 가목). 판정은 {@link PrivacyCoverage}가 하고, 시행 예정인 버전은 세지 않는다.
     */
    @Transactional(readOnly = true)
    public @Nullable String privacyVersionForGuestComments() {
        return versionIf(document -> PrivacyCoverage.guestComments(document.facts()));
    }

    /**
     * 방문자 AI가 질문을 지금 보내는 곳(업체, 이전받는 자, 국가)을 다루는 처리방침이 시행 중이면 그 버전 번호(글자), 아니면 {@code null}. 방문자의 질문을 받을지 정하는 데 쓴다: 이전받는
     * 자와 국가를 처리방침으로 공개한 뒤에만 보낼 수 있다(보호법 제28조의8 ① 3호 가목).
     *
     * @param aiFacts
     *            AI 모듈이 내는 지금의 사실 가운데 {@code ai.provider}와 {@code ai.transfer.*}. 모든 공개 페이지가 부르므로 모든 모듈의 사실을 모으지 않고 받는다
     */
    @Transactional(readOnly = true)
    public @Nullable String privacyVersionForVisitorAi(List<PolicyFact> aiFacts) {
        Map<String, String> now = new HashMap<>();
        aiFacts.forEach(fact -> now.put(fact.key(), fact.value()));
        return versionIf(document -> PrivacyCoverage.visitorAi(document.facts(), now));
    }

    private @Nullable String versionIf(Predicate<PolicyDocument> covers) {
        return current(PolicyKind.PRIVACY_POLICY).filter(covers)
                .map(document -> Integer.toString(document.version()))
                .orElse(null);
    }

    /**
     * 켠 기능 가운데 시행 중인 처리방침이 다루지 않아 받지 않고 있는 것. 시행 중인 버전이 없으면 빈 집합이다(그때는 처리방침이 없다고 따로 알린다). 점검 알림과 사이트 공개 준비의 시행 단계, 문서
     * 목록이 쓴다.
     */
    @Transactional(readOnly = true)
    public Set<PrivacyPolicyGap> privacyGaps() {
        return current(PolicyKind.PRIVACY_POLICY).map(document -> PrivacyCoverage.gaps(document.facts(), facts
                .current()))
                .orElse(Set.of());
    }

    /**
     * 켠 기능 가운데 처리방침의 그 버전이 다루지 않는 것. 시행 예정인 버전이 시행되면 막힌 기능이 풀리는지 볼 때 쓴다.
     *
     * @throws NotFoundException
     *             그 버전이 없을 때
     */
    @Transactional(readOnly = true)
    public Set<PrivacyPolicyGap> privacyGaps(long id) {
        return PrivacyCoverage.gaps(require(id).facts(), facts.current());
    }

    /**
     * 지금 시행 중인 이용약관의 버전 번호. 시행 중인 버전이 없으면 빈 값이다.
     */
    @Transactional(readOnly = true)
    public Optional<Integer> currentTermsVersion() {
        return current(PolicyKind.TERMS).map(PolicyDocument::version);
    }

    /**
     * 회원에게 불리한 변경이 있어 다시 동의를 받아야 하는 이용약관 가운데 가장 뒤에 시행된 버전의 번호. 시행 예정인 버전은 세지 않는다. 이보다 앞선 버전에 동의한 회원은 다시 동의해야 한다. 그런 버전이
     * 없으면 빈 값이다.
     *
     * <p>
     * 회원의 요청마다 부르므로 값 하나만 읽는다. 캐시하지 않는다: 시행한 순간부터 모든 서버가 같은 답을 내야 한다.
     */
    @Transactional(readOnly = true)
    public Optional<Integer> termsReconsentVersion() {
        return repository.latestReconsentVersion(PolicyKind.TERMS);
    }

    /**
     * 그 종류의 시행 중인 버전.
     */
    @Transactional(readOnly = true)
    public Optional<PolicyDocument> current(PolicyKind kind) {
        return repository.findByStatus(kind, PolicyStatus.CURRENT)
                .stream()
                .findFirst();
    }

    /**
     * 시행 예정인 이용약관 가운데 회원에게 불리한 변경이 있어 시행되면 다시 동의를 받는 버전. 없으면 빈 값이다. 회원의 내 정보가 미리 알리는 데 쓴다.
     */
    @Transactional(readOnly = true)
    public Optional<PolicyDocument> upcomingAdverseTerms() {
        return scheduled(PolicyKind.TERMS).filter(PolicyDocument::reconsentRequired);
    }

    /**
     * 그 종류에 시행 중인 버전이 있는지.
     */
    @Transactional(readOnly = true)
    public boolean hasCurrent(PolicyKind kind) {
        return current(kind).isPresent();
    }

    /**
     * 그 종류의 시행 예정인 버전. 초안과 시행 예정은 합쳐서 한 종류에 하나만 있다.
     */
    @Transactional(readOnly = true)
    public Optional<PolicyDocument> scheduled(PolicyKind kind) {
        return repository.findByStatus(kind, PolicyStatus.SCHEDULED)
                .stream()
                .findFirst();
    }

    /**
     * 그 종류의 초안. 초안과 시행 예정은 합쳐서 한 종류에 하나만 있다.
     */
    @Transactional(readOnly = true)
    public Optional<PolicyDocument> draft(PolicyKind kind) {
        return repository.findByStatus(kind, PolicyStatus.DRAFT)
                .stream()
                .findFirst();
    }

    /**
     * 그 종류에 시행 중인 버전도 시행 예정인 버전도 없는지. 점검 알림이 "시행 중인 내부 관리계획이 없음"을 판정하는 데 쓴다: 시행을 예약했으면 관리자가 할 일은 끝났다.
     */
    @Transactional(readOnly = true)
    public boolean neitherCurrentNorScheduled(PolicyKind kind) {
        return !hasCurrent(kind) && scheduled(kind).isEmpty();
    }

    /**
     * 시행 중인 버전을 만든 뒤에 달라져 그 문서를 고쳐야 하는 사실의 이름(이름 순). 달라졌어도 그 문서의 글이 그대로인 사실은 넣지 않는다. 시행 중인 버전이 없으면 빈 목록이다. 관리자가 할 일이
     * 있는지는 {@link #update}가 판정한다.
     */
    @Transactional(readOnly = true)
    public List<String> changedFacts(PolicyKind kind) {
        return current(kind).map(document -> factViews(document).stream()
                .filter(PolicyFactView::changed)
                .map(PolicyFactView::key)
                .toList())
                .orElse(List.of());
    }

    /**
     * 사이트 설정이 달라져 관리자가 문서를 고쳐야 하는지("갱신 필요"). 점검 알림, 시행 중인 버전의 화면이 이 판정 하나를 쓴다.
     *
     * <p>
     * 시행 예정인 버전이 있으면 그 버전을 지금의 설정과 비교한다: 곧 시행 중인 버전을 대신하므로, 그 버전이 지금의 설정과 맞으면 할 일은 끝났고, 예약한 뒤에 설정이 또 달라졌으면 그 버전을 고쳐야
     * 한다. 시행 예정인 버전이 없으면 시행 중인 버전을 비교한다. 예약을 취소하면 다시 시행 중인 버전으로 판정한다. 이 사이트에서 만들 수 없게 된 종류(예: 만 14세 미만 가입을 끈 뒤의 아동용
     * 안내)는 새 버전을 만들 수 없으므로 할 일이 없다.
     */
    @Transactional(readOnly = true)
    public PolicyUpdate update(PolicyKind kind) {
        PolicyPendingVersion pending = pendingVersion(kind);
        if (!available(kind)) {
            return new PolicyUpdate(0, pending);
        }
        if (pending != null && pending.status() == PolicyStatus.SCHEDULED) {
            return new PolicyUpdate(pending.changedFacts(), pending);
        }
        return new PolicyUpdate(changedFacts(kind).size(), pending);
    }

    /** 사이트 설정과 비교할 버전({@link #update}): 시행 예정인 버전, 없으면 시행 중인 버전. 이 사이트에서 만들 수 없는 종류면 새 버전을 만들 수 없으므로 빈 값이다. */
    private Optional<PolicyDocument> updateTarget(PolicyKind kind) {
        return available(kind) ? scheduled(kind).or(() -> current(kind)) : Optional.empty();
    }

    /** 그 버전을 만든 뒤 달라진 설정의 이름표(화면에 보이는 말). */
    private List<String> changedLabels(PolicyDocument document) {
        return factViews(document).stream()
                .filter(PolicyFactView::changed)
                .map(PolicyFactView::label)
                .distinct()
                .toList();
    }

    /** 그 종류의 초안이나 시행 예정인 버전. 없으면 {@code null} */
    private @Nullable PolicyPendingVersion pendingVersion(PolicyKind kind) {
        return pending(kind)
                .map(document -> new PolicyPendingVersion(document.id(), document.version(), document.status(),
                        document.effectiveFrom(), (int) factViews(document).stream()
                                .filter(PolicyFactView::changed)
                                .count()))
                .orElse(null);
    }

    /**
     * 처리방침·아동용 안내의 초안 작성 도우미에서 확인이 필요한 답과 새 질문의 수 ({@link PolicyQuestions#pendingChanges()}). 점검 알림이 쓴다.
     */
    @Transactional(readOnly = true)
    public int questionChanges() {
        return questions.pendingChanges();
    }

    /**
     * 이용약관의 질문(처리방침·아동용 안내와 함께 쓰는 것은 뺀다) 가운데 확인이 필요한 답과 새 질문의 수 ({@link PolicyQuestions#pendingTermsChanges()}). 점검 알림이
     * 쓴다.
     */
    @Transactional(readOnly = true)
    public int termsQuestionChanges() {
        return questions.pendingTermsChanges();
    }

    /**
     * 내부 관리계획에만 쓰는 질문 가운데 확인이 필요한 답과 새 질문의 수 ({@link PolicyQuestions#pendingPlanChanges()}). 점검 알림이 쓴다.
     */
    @Transactional(readOnly = true)
    public int internalPlanQuestionChanges() {
        return questions.pendingPlanChanges();
    }

    /**
     * 지금 시행 중인 처리방침의 버전 번호(글자). 공개 폼이 동의를 받을 때 제출 기록에 남긴다. 시행 중인 처리방침이 없으면 {@code null}이다.
     */
    @Transactional(readOnly = true)
    public @Nullable String currentPrivacyPolicyVersion() {
        return current(PolicyKind.PRIVACY_POLICY).map(document -> Integer.toString(document.version()))
                .orElse(null);
    }

    /**
     * 지금 시행 중인 처리방침의 버전 번호와, 시행할 때 그 버전에 고정한 국외 이전. 공개 폼이 방문자에게 안내하고 동의를 받을 때 쓴다. 시행 중인 처리방침이 없으면 {@code null}이다.
     *
     * @throws IllegalStateException
     *             시행 중인 버전에 국외 이전의 기록이 없을 때. 이전이 없다고 안내하지 않고 멈춘다
     */
    @Transactional(readOnly = true)
    public EnforcedPrivacyPolicy.@Nullable Current currentPrivacyPolicy() {
        return current(PolicyKind.PRIVACY_POLICY)
                .map(document -> new EnforcedPrivacyPolicy.Current(Integer.toString(document.version()),
                        PolicyOverseas.fromJson(repository.enforcedOverseas(document.id())
                                .orElseThrow(() -> new IllegalStateException("시행 중인 처리방침 " + document.version()
                                        + "버전에 국외 이전의 기록이 없습니다")))))
                .orElse(null);
    }

    /**
     * 시행 중인 내부 관리계획의 본문. 모든 관리자가 읽는다: 안전성 확보조치 기준 안내서(2026.11.)는 승인받은 내부 관리계획을 "모든 임직원과 관련자에게 알려 이를 준수하도록" 하라고 한다.
     * 초안·이전 버전·승인 기록은 싣지 않는다. 시행 중인 버전이 없으면 {@code null}이다.
     */
    @Transactional(readOnly = true)
    public @Nullable InternalPlanView currentInternalPlan() {
        return current(PolicyKind.INTERNAL_PLAN)
                .map(plan -> new InternalPlanView(plan.version(), Objects.requireNonNull(plan.effectiveFrom()),
                        render(plan, KaslLocales.ADMIN_LOCALE)))
                .orElse(null);
    }

    /**
     * 시행 중인 내부 관리계획의 절: 제목의 번호({@code 3. 개인정보취급자의 역할}) → 그 절. 번호가 없는 제목과 없는 절은 빠진다. 같은 번호가 둘이면 앞의 것이다. 이행 점검이 확인할 것 옆에
     * 계획에 적은 글을 보일 때 쓴다.
     */
    @Transactional(readOnly = true)
    public Map<Integer, PolicyNumberedSection> internalPlanSections() {
        return current(PolicyKind.INTERNAL_PLAN)
                .map(plan -> PolicyContents.numberedSections(render(plan, KaslLocales.ADMIN_LOCALE)))
                .orElse(Map.of());
    }

    /**
     * 그 관리자가 아직 열지 않은 시행 중인 내부 관리계획의 버전 (안전성 확보조치 기준 제4조). 새 버전이 시행되면 모든 관리자의 대시보드에 한 번 알리고, 그 관리자가 읽기 화면을 열면 사라진다. 시행
     * 중인 버전이 없거나 이미 열었으면 빈 값이다. 그 버전을 시행한 관리자에게는 알리지 않는다: 본문을 확인했다고 답하고 시행했다.
     */
    @Transactional(readOnly = true)
    public Optional<PolicyDocument> unreadInternalPlan(long adminId) {
        Optional<PolicyDocument> plan = current(PolicyKind.INTERNAL_PLAN);
        if (plan.isEmpty() || Long.valueOf(adminId)
                .equals(plan.get()
                        .updatedBy())) {
            return Optional.empty();
        }
        int read = repository.internalPlanReadVersion(adminId)
                .orElse(0);
        return read >= plan.get()
                .version() ? Optional.empty() : plan;
    }

    /**
     * 그 관리자가 시행 중인 내부 관리계획의 그 버전을 열었다고 적는다. 버전 번호와 연 시각만 남는다.
     *
     * @throws ConflictException
     *             그 버전이 지금 시행 중인 버전이 아닐 때(409. 화면이 읽은 뒤 새 버전이 시행됐다)
     */
    @Transactional
    public void markInternalPlanRead(AdminPrincipal admin, int version) {
        boolean current = current(PolicyKind.INTERNAL_PLAN).map(plan -> plan.version() == version)
                .orElse(false);
        if (!current) {
            throw new ConflictException();
        }
        repository.markInternalPlanRead(admin.id(), version, clock.instant());
    }

    // ---- 공개용 ----

    /**
     * 시행 중인 처리방침과 이전 버전의 목록, 예고 중인 다음 버전.
     *
     * @param locale
     *            본문 출력에 붙는 글자("새 창" 등)의 언어
     * @throws NotFoundException
     *             시행 중인 처리방침이 없을 때
     */
    @Transactional(readOnly = true)
    public PublicPolicyView currentPrivacyPolicy(Locale locale) {
        return publicCurrent(PolicyKind.PRIVACY_POLICY, locale).orElseThrow(NotFoundException::new);
    }

    /**
     * 처리방침의 버전 하나: 시행 중인 버전, 이전 버전, 예고 중인 버전. 초안은 공개하지 않는다.
     *
     * @throws NotFoundException
     *             없는 버전이거나 초안일 때
     */
    @Transactional(readOnly = true)
    public PublicPolicyVersionView privacyPolicyVersion(int version, Locale locale) {
        return publicVersion(PolicyKind.PRIVACY_POLICY, version, locale);
    }

    /**
     * 처리방침의 버전 하나와 직전 버전의 본문. 공개 화면이 변경 전후 비교표를 만든다(표준 개인정보 보호지침 제21조).
     *
     * @throws NotFoundException
     *             없는 버전이거나 초안이거나, 앞서 시행된 버전이 없는 첫 버전일 때
     */
    @Transactional(readOnly = true)
    public PublicPolicyComparisonView privacyPolicyComparison(int version, Locale locale) {
        return publicComparison(PolicyKind.PRIVACY_POLICY, version, locale);
    }

    /**
     * 시행 중인 이용약관과 이전 버전의 목록, 예고 중인 다음 버전. 이용약관을 두는 사이트지만 아직 시행한 버전이 없으면 {@code current}가 {@code null}이다(화면은 "준비 중"을
     * 보인다).
     *
     * @param locale
     *            본문 출력에 붙는 글자("새 창" 등)의 언어
     * @throws NotFoundException
     *             회원 모듈도 신고·임시조치를 하는 콘텐츠도 없고 시행 중인 버전도 없을 때(이 사이트에 없는 문서)
     */
    @Transactional(readOnly = true)
    public PublicTermsView currentTerms(Locale locale) {
        PublicPolicyView current = publicCurrent(PolicyKind.TERMS, locale).orElse(null);
        if (current == null && !available(PolicyKind.TERMS)) {
            throw new NotFoundException();
        }
        return new PublicTermsView(current);
    }

    /**
     * 이용약관의 버전 하나: 시행 중인 버전, 이전 버전, 예고 중인 버전. 초안은 공개하지 않는다.
     *
     * @throws NotFoundException
     *             없는 버전이거나 초안일 때
     */
    @Transactional(readOnly = true)
    public PublicPolicyVersionView termsVersion(int version, Locale locale) {
        return publicVersion(PolicyKind.TERMS, version, locale);
    }

    /**
     * 이용약관의 버전 하나와 직전 버전의 본문. 공개 화면이 변경 전후 비교표를 만든다.
     *
     * @throws NotFoundException
     *             없는 버전이거나 초안이거나, 앞서 시행된 버전이 없는 첫 버전일 때
     */
    @Transactional(readOnly = true)
    public PublicPolicyComparisonView termsComparison(int version, Locale locale) {
        return publicComparison(PolicyKind.TERMS, version, locale);
    }

    /** 버전마다 공개하는 종류(처리방침, 이용약관)의 시행 중인 버전, 이전 버전의 목록, 예고 중인 다음 버전. */
    private Optional<PublicPolicyView> publicCurrent(PolicyKind kind, Locale locale) {
        return current(kind).map(current -> {
            List<PublicPolicyPeriod> previous = repository.findByStatus(kind, PolicyStatus.ARCHIVED)
                    .stream()
                    .map(document -> new PublicPolicyPeriod(document.version(),
                            Objects.requireNonNull(document.effectiveFrom()),
                            Objects.requireNonNull(document.effectiveTo())))
                    .toList();
            PublicPolicyUpcoming upcoming = repository.findByStatus(kind, PolicyStatus.SCHEDULED)
                    .stream()
                    .findFirst()
                    .map(document -> new PublicPolicyUpcoming(document.version(),
                            Objects.requireNonNull(document.effectiveFrom()), document.majorChange(),
                            document.reconsentRequired(), document.changeReason()))
                    .orElse(null);
            return new PublicPolicyView(current.version(), Objects.requireNonNull(current.effectiveFrom()),
                    publicBody(current, locale), previous, upcoming, processorName(current));
        });
    }

    private PublicPolicyVersionView publicVersion(PolicyKind kind, int version, Locale locale) {
        PolicyDocument document = requirePublished(kind, version);
        Integer currentVersion = current(kind).map(PolicyDocument::version)
                .orElse(null);
        Integer previousVersion = repository.findPrevious(kind, version)
                .map(PolicyDocument::version)
                .orElse(null);
        return new PublicPolicyVersionView(document.version(), document.status(),
                Objects.requireNonNull(document.effectiveFrom()), document.effectiveTo(),
                publicBody(document, locale), document.majorChange(), document.reconsentRequired(),
                document.changeReason(), currentVersion, previousVersion, processorName(document));
    }

    private PublicPolicyComparisonView publicComparison(PolicyKind kind, int version, Locale locale) {
        PolicyDocument document = requirePublished(kind, version);
        // 직전 버전은 시행한 버전에서만 찾으므로 초안이 섞이지 않는다
        PolicyDocument previous = repository.findPrevious(kind, version)
                .orElseThrow(NotFoundException::new);
        return new PublicPolicyComparisonView(publicSide(previous, locale), publicSide(document, locale));
    }

    /** 방문자에게 보여도 되는 버전(시행 중, 이전, 예고 중). 초안은 없는 버전으로 본다. */
    private PolicyDocument requirePublished(PolicyKind kind, int version) {
        return repository.find(kind, version)
                .filter(found -> found.status() != PolicyStatus.DRAFT)
                .orElseThrow(NotFoundException::new);
    }

    private PublicPolicyComparisonSide publicSide(PolicyDocument document, Locale locale) {
        return new PublicPolicyComparisonSide(document.version(), document.status(),
                Objects.requireNonNull(document.effectiveFrom()), render(document, locale));
    }

    /**
     * 시행 중인 아동용 개인정보 안내. 만 14세 미만 가입을 켰지만 아직 시행한 버전이 없으면 {@code current}가 {@code null}이다(화면은 "준비 중"과 처리방침 링크를 보인다). 버전은
     * 공개 화면에 시행 중인 것만 둔다: 이전 버전과 시행 예정 버전은 관리 화면에만 있다.
     *
     * @param locale
     *            본문 출력에 붙는 글자("새 창" 등)의 언어
     * @throws NotFoundException
     *             만 14세 미만 가입을 켜지 않았고 시행 중인 버전도 없을 때(이 사이트에 없는 문서)
     */
    @Transactional(readOnly = true)
    public PublicChildPrivacyView currentChildPrivacy(Locale locale) {
        Optional<PolicyDocument> current = current(PolicyKind.CHILD_PRIVACY);
        if (current.isEmpty()) {
            if (!available(PolicyKind.CHILD_PRIVACY)) {
                throw new NotFoundException();
            }
            return new PublicChildPrivacyView(null);
        }
        PolicyDocument document = current.get();
        return new PublicChildPrivacyView(new PublicChildPrivacyCurrent(document.version(),
                Objects.requireNonNull(document.effectiveFrom()), publicBody(document, locale)));
    }

    /**
     * 시행 중인 처리방침에서 항목들의 본문을 글자로 꺼낸다. 개인정보 이용·제공 내역 통지의 문안을 처리방침으로 미리 채울 때 쓴다. 항목은 초안의 제목({@code
     *
    <h2>})으로 찾고 다음 제목 앞까지를 꺼낸다. 관리자가 제목을 바꿨으면 그 항목은 빈 글자다(관리자가 보내기 전에 확인하고 채운다).
     *
     * @param sections
     *            처리방침 초안의 항목 이름(예: {@code processing}, {@code third-party})
     * @return 시행 중인 처리방침의 버전과 항목별 본문. 시행 중인 처리방침이 없으면 빈 값
     */
    @Transactional(readOnly = true)
    public Optional<PrivacyPolicyExcerpt> privacyPolicyExcerpt(List<String> sections) {
        return current(PolicyKind.PRIVACY_POLICY).map(document -> {
            Map<String, String> texts = new LinkedHashMap<>();
            for (String section : sections) {
                texts.put(section, sectionText(document.bodyHtml(), templates.privacyHeading(section)));
            }
            return new PrivacyPolicyExcerpt(document.version(), Objects.requireNonNull(document.effectiveFrom()),
                    texts);
        });
    }

    private static String sectionText(String html, String heading) {
        Matcher matcher = H2.matcher(html);
        int start = -1;
        while (matcher.find()) {
            if (start >= 0) {
                return blockText(html.substring(start, matcher.start()));
            }
            if (heading.equals(HtmlUtils.htmlUnescape(plainText(matcher.group(1))))) {
                start = matcher.end();
            }
        }
        return start >= 0 ? blockText(html.substring(start)) : "";
    }

    /** 문단·목록·표의 줄을 줄바꿈으로, 표의 칸을 " / "로 이어 태그를 뗀 글자. */
    private static String blockText(String html) {
        String marked = CELL_END.matcher(LINE_END.matcher(html)
                .replaceAll("\n"))
                .replaceAll(" / ");
        String text = HtmlUtils.htmlUnescape(TAG.matcher(marked)
                .replaceAll(""));
        List<String> lines = new ArrayList<>();
        for (String line : text.lines()
                .toList()) {
            String cleaned = SPACES.matcher(line)
                    .replaceAll(" ")
                    .strip();
            while (cleaned.endsWith("/")) {
                cleaned = cleaned.substring(0, cleaned.length() - 1)
                        .strip();
            }
            if (!cleaned.isEmpty()) {
                lines.add(cleaned);
            }
        }
        return String.join("\n", lines);
    }

    /**
     * 본문에 남은 {@code [작성 필요} 자리의 수. 태그 사이에 걸친 표시도 센다.
     */
    public static int placeholders(String bodyHtml) {
        // 태그를 떼고 글자 참조(&nbsp; 등)를 풀어 공백을 하나로 모은 글에서 센다
        String text = SPACES.matcher(HtmlUtils.htmlUnescape(TAG.matcher(bodyHtml)
                .replaceAll("")))
                .replaceAll(" ");
        Matcher matcher = PLACEHOLDER.matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    /**
     * 본문에 글이 없는지. 태그와 공백(&nbsp; 포함)만 있으면 빈 본문이다. 빈 본문에는 {@code [작성 필요} 자리도 없으므로 {@link #placeholders}만 보면 다 쓴 것으로 보인다:
     * 시행 검사와 사이트 공개 준비의 초안 단계가 이 판정을 함께 쓴다.
     */
    public static boolean emptyBody(String bodyHtml) {
        return SPACES.matcher(HtmlUtils.htmlUnescape(TAG.matcher(bodyHtml)
                .replaceAll("")))
                .replaceAll("")
                .isEmpty();
    }

    private static String plainText(String html) {
        String withoutTags = TAG.matcher(html)
                .replaceAll("");
        return SPACES.matcher(withoutTags)
                .replaceAll(" ")
                .strip();
    }

    private Optional<PolicyDocument> pending(PolicyKind kind) {
        List<PolicyDocument> pending = new ArrayList<>(repository.findByStatus(kind, PolicyStatus.DRAFT));
        pending.addAll(repository.findByStatus(kind, PolicyStatus.SCHEDULED));
        return pending.stream()
                .findFirst();
    }

    private PolicyDocument require(long id) {
        return repository.find(id)
                .orElseThrow(NotFoundException::new);
    }

    private PolicyDocument requireDraft(long id) {
        PolicyDocument document = require(id);
        if (document.status() != PolicyStatus.DRAFT) {
            throw new ConflictException("kasl.policy.error.not-draft");
        }
        return document;
    }

    /** 그 종류의 시행 예정인 버전, 없으면 시행 중인 버전. */
    private Optional<PolicyDocument> latest(PolicyKind kind) {
        return repository.findByStatus(kind, PolicyStatus.SCHEDULED)
                .stream()
                .findFirst()
                .or(() -> current(kind));
    }

    /**
     * 그 날짜에 시행되는 아동용 안내가 맞춰 본 것으로 볼 처리방침의 버전. 시행 예정인 처리방침이 있고 아동용 안내가 그 시행일과 같은 날이나 그 전에 시행되면 그 버전이고, 아니면 시행 중인 처리방침의
     * 버전이다(처리방침보다 늦게 시행되는 아동용 안내는 그사이 바뀐 처리방침과 어긋나므로 알림을 지우지 않는다). 처리방침이 없으면 빈 값이다.
     */
    private Optional<Integer> alignedPrivacyVersion(LocalDate childDate) {
        Optional<PolicyDocument> scheduled = repository.findByStatus(PolicyKind.PRIVACY_POLICY, PolicyStatus.SCHEDULED)
                .stream()
                .findFirst();
        if (scheduled.isPresent() && !childDate.isAfter(KstTime.toDate(Objects.requireNonNull(scheduled.get()
                .effectiveFrom())))) {
            return Optional.of(scheduled.get()
                    .version());
        }
        return current(PolicyKind.PRIVACY_POLICY).map(PolicyDocument::version);
    }

    /**
     * 권장 예고 일수({@link PolicyNotice}, 법령에는 일수가 없다): 처리방침을 바꾸는 것이면(시행 중인 버전이 있으면) 7일, 중대한 변경이면 30일. 이용약관을 바꾸는 것이면 7일,
     * 회원에게 불리한 변경이면 30일(이것만 권장이 아니라 지키는 값이다). 그 밖에는 없다: 첫 버전은 알릴 변경이 없고, 내부 관리계획은 공개 문서가 아니고, 아동용 개인정보 안내는 처리방침의 요약이라
     * 처리 내용의 변경은 처리방침이 예고한다.
     *
     * @param major
     *            처리방침에 중대한 변경이, 이용약관에 회원에게 불리한 변경이 있는지(시행할 때의 답)
     */
    private Period noticePeriod(PolicyDocument document, boolean major) {
        if (adverseAsked(document)) {
            return major ? PolicyNotice.TERMS_ADVERSE_CHANGE_NOTICE : PolicyNotice.TERMS_RECOMMENDED_CHANGE;
        }
        if (!majorAsked(document)) {
            return Period.ZERO;
        }
        return major ? PolicyNotice.RECOMMENDED_MAJOR_CHANGE : PolicyNotice.RECOMMENDED_CHANGE;
    }

    private LocalDate recommendedEffectiveDate(PolicyDocument document, boolean major, LocalDate today) {
        return today.plus(noticePeriod(document, major));
    }

    /** 시행할 때 중대한 변경이 있는지 묻는 문서: 시행 중인 버전이 있는 처리방침의 새 버전. 첫 버전에는 바뀐 것이 없다. */
    private boolean majorAsked(PolicyDocument document) {
        return document.kind() == PolicyKind.PRIVACY_POLICY && hasCurrent(PolicyKind.PRIVACY_POLICY);
    }

    /** 시행할 때 회원에게 불리한 변경이 있는지 묻는 문서: 시행 중인 버전이 있는 이용약관의 새 버전. 첫 버전에는 앞서 동의한 회원이 없다. */
    private boolean adverseAsked(PolicyDocument document) {
        return document.kind() == PolicyKind.TERMS && hasCurrent(PolicyKind.TERMS);
    }

    /** 예고 기간보다 이르게 시행할 수 없고 바꾸는 이유를 방문자에게 알려야 하는 문서: 파는 사이트가 시행 중인 이용약관을 바꾸는 새 버전. */
    private boolean noticeRequired(PolicyDocument document) {
        return adverseAsked(document) && SalesFacts.sells(facts.current());
    }

    /**
     * 그 버전의 처리자 이름: 설정 요약에 저장한 사실({@link PolicyContacts#FACT_PROCESSOR_NAME}). 처리방침의 제목("〈이름〉 개인정보 처리방침", 작성지침 권장)에 쓴다.
     * 버전마다 저장한 값이라 이름을 바꿔도 이미 시행한 버전의 제목은 그대로다. 없으면 {@code null}(제목은 "개인정보 처리방침").
     */
    private static @Nullable String processorName(PolicyDocument document) {
        return document.facts()
                .get(PolicyContacts.FACT_PROCESSOR_NAME);
    }

    /**
     * 방문자에게 보이는 본문: 출력본의 제목에 id를 붙이고 서문 다음에 목차를 넣는다(작성지침 권장). 첫 HTML과 공개 API가 같은 값을 쓴다.
     */
    private RenderedHtml publicBody(PolicyDocument document, Locale locale) {
        return PolicyContents.withContents(render(document, locale), templates.contentsLabel(locale));
    }

    private RenderedHtml render(PolicyDocument document, Locale locale) {
        return bodies.render(Owner.of(TARGET, document.id()), document.bodyHtml(), locale);
    }

    private PolicyComparisonSide side(PolicyDocument document) {
        return new PolicyComparisonSide(document.id(), document.version(), document.status(),
                document.effectiveFrom(), render(document, KaslLocales.ADMIN_LOCALE));
    }

    private List<PolicyFactView> factViews(PolicyDocument document) {
        return factViews(document, facts.current());
    }

    private List<PolicyFactView> factViews(PolicyDocument document, SortedMap<String, String> now) {
        SortedSet<String> keys = new TreeSet<>(document.facts()
                .keySet());
        keys.addAll(now.keySet());
        String wording = PolicyTemplates.wordingFact(document.kind());
        // 폼과 제공받는 자의 이름: 지금 없는 것은 요약의 값에서 찾는다
        Map<String, String> names = new LinkedHashMap<>(document.facts());
        names.putAll(now);
        for (PolicyRecipient recipient : recipients()) {
            names.putAll(recipient.draftValues());
        }
        boolean startUsed = document.facts()
                .containsKey(PolicyImports.FACT_TRAINING_START)
                && !(document.status() == PolicyStatus.DRAFT && soloPlan(document.kind()));
        List<String> shown = new ArrayList<>();
        Set<String> different = new HashSet<>();
        for (String key : keys) {
            if ((key.startsWith(PolicyTemplates.WORDING_FACT_PREFIX) && !key.equals(wording))
                    || !PolicyImports.concerns(key, document.kind())
                    || (key.equals(PolicyImports.FACT_TRAINING_START) && !startUsed)) {
                // 다른 종류의 법 문구 개정과 내부 관리계획에만 적히는 설정, 혼자 운영하는 계획의 첫 교육 시기는 이 문서와 상관없다
                continue;
            }
            shown.add(key);
            if (!Objects.equals(document.facts()
                    .get(key), now.get(key))) {
                different.add(key);
            }
        }
        // 값이 달라졌어도 이 문서의 글이 그대로면 "갱신 필요"가 아니다
        Set<String> affecting = different.isEmpty()
                ? Set.of()
                : PolicyFactUse.affecting(document.kind(), document.facts(), now, different, List.of(
                        values -> draftText(document.kind(), values, questions.templateAnswers(values), questions
                                .fills(values)),
                        values -> draftText(document.kind(), values, Map.of(), Map.of())));
        List<PolicyFactView> views = new ArrayList<>();
        for (String key : shown) {
            String stored = document.facts()
                    .get(key);
            String current = now.get(key);
            views.add(new PolicyFactView(key, factLabels.label(key, names), stored, factLabels.value(key, stored),
                    current, factLabels.value(key, current), affecting.contains(key)));
        }
        return views;
    }

    /**
     * 그 문서의 설정 요약에 남길 사실. 혼자 운영한다고 답한 내부 관리계획에는 새 관리자의 첫 교육 문장이 없으므로({@link InternalPlanQuestionsA#plan4Schedule}) 그
     * 시기를 뺀다: 요약에 없는 것이 "이 버전의 본문에 그 문장이 없다"는 표시이고, 시기를 바꿔도 그 버전은 "갱신 필요"가 되지 않는다. 시행한 뒤에 답을 바꿔도 이미 시행한 버전의 판정은 그대로다.
     */
    private SortedMap<String, String> factsUsed(PolicyKind kind, SortedMap<String, String> now) {
        SortedMap<String, String> used = new TreeMap<>(now);
        if (soloPlan(kind)) {
            used.remove(PolicyImports.FACT_TRAINING_START);
        }
        return used;
    }

    /** 내부 관리계획이고 초안 작성 도우미에서 혼자 운영한다고 답했는지. */
    private boolean soloPlan(PolicyKind kind) {
        return kind == PolicyKind.INTERNAL_PLAN && InternalPlanQuestionsA.SOLO_VALUE.equals(questions.templateAnswers()
                .get(PolicyTemplates.ANSWER_PREFIX + InternalPlanQuestionsA.SOLO));
    }

    /**
     * "이름만 바꾼 새 버전" 도우미가 바꿀 옛 이름: 직전 버전(이 버전보다 앞서 시행된 버전)의 처리자 이름이 지금 이름과 다르고 이 초안의 본문에 있으면 그 이름. 초안이 아니면 {@code null}.
     */
    private @Nullable String renameFrom(PolicyDocument document) {
        String now = contacts.processorName();
        if (document.status() != PolicyStatus.DRAFT || now == null) {
            return null;
        }
        return repository.findPrevious(document.kind(), document.version())
                .map(PolicyDocuments::processorName)
                .filter(old -> !old.equals(now) && containsBesides(document.bodyHtml(), old, now))
                .orElse(null);
    }

    /** 본문의 글자(태그를 떼고 공백을 하나로 모은 것)에 그 이름이 있는지. */
    private static boolean contains(String bodyHtml, String name) {
        return nameText(bodyHtml).contains(singleSpaced(name));
    }

    /** 옛 이름이 새 이름의 일부("데모재단" → "재단법인 데모재단")여도 새 이름을 적은 자리는 세지 않는다. */
    private static boolean containsBesides(String bodyHtml, String old, String now) {
        String text = nameText(bodyHtml);
        return (singleSpaced(now).contains(singleSpaced(old)) ? text.replace(singleSpaced(now), "") : text).contains(
                singleSpaced(old));
    }

    private static String nameText(String bodyHtml) {
        return singleSpaced(HtmlUtils.htmlUnescape(TAG.matcher(bodyHtml)
                .replaceAll("")));
    }

    private static String singleSpaced(String text) {
        return SPACES.matcher(text)
                .replaceAll(" ");
    }

    /**
     * 지금의 처리자 이름이 본문에 없는지. 직전 버전을 복사한 초안이나 이름을 바꾸기 전에 시행한 버전은 옛 이름을 담고 있다: 사실 비교({@code legal.processor-name})는 설정끼리만
     * 비교하므로 손으로 고친 본문에 이름이 있는지는 모른다. 이름이 정해지지 않았으면 거짓이다(작성할 자리가 대신 남는다).
     */
    private boolean processorNameMissing(PolicyDocument document) {
        String name = contacts.processorName();
        if (name == null || plainText(document.bodyHtml()).isEmpty()) {
            return false;
        }
        return !contains(document.bodyHtml(), name);
    }

    /**
     * 지금 비어 있어 초안에 작성할 자리로 남는 공용 값(법정 최소). 이용약관은 이 가운데 처리자 이름만 쓰고, 없으면 도우미가 초안을 만들지 않고 알리므로 여기에 없다. 판정은
     * {@link PolicyContacts#missingRequired()} 한 곳이다(사이트 공개 준비와 같은 판정).
     */
    private List<String> missingContacts(PolicyKind kind) {
        return kind == PolicyKind.TERMS ? List.of() : contacts.missingRequired();
    }

    private PolicyDocumentDetail detail(PolicyDocument document) {
        List<PolicyFactView> factViews = factViews(document);
        boolean draft = document.status() == PolicyStatus.DRAFT;
        return new PolicyDocumentDetail(document.id(), document.kind(), document.version(), document.status(),
                document.effectiveFrom(), document.effectiveTo(), document.bodyHtml(),
                render(document, KaslLocales.ADMIN_LOCALE), placeholders(document.bodyHtml()), document.majorChange(),
                document.reconsentRequired(), document.approval(), factViews, factViews.stream()
                        .anyMatch(PolicyFactView::changed),
                previousVersion(document),
                document.createdBy(),
                document.createdAt(), document.updatedAt(), document.lockVersion(), processorName(document),
                processorNameMissing(document), missingContacts(document.kind()), contacts.processorName(),
                renameFrom(document),
                draft && repository.generatedSections(document.id())
                        .isPresent(),
                draft ? null : enforcementRecord(document),
                document.kind() == PolicyKind.TERMS ? termsAudience() : null,
                document.status() == PolicyStatus.CURRENT ? pendingVersion(document.kind()) : null);
    }

    /** 위탁을 적는 문서(처리방침, 아동용 안내, 내부 관리계획)의 초안인데 도우미의 두 답이 어긋나는지({@link PolicyQuestions#agencyMismatch}). */
    private boolean agencyMismatch(PolicyDocument document) {
        return document.status() == PolicyStatus.DRAFT
                && questions.agencyMismatch(document.kind());
    }

    /** 시행할 때 확인한 것의 기록. */
    private PolicyEnforcementRecord enforcementRecord(PolicyDocument document) {
        return PolicyEnforcementJson.record(repository.enforced(document.id()), key -> factLabels.label(key, document
                .facts()));
    }

    private @Nullable Integer previousVersion(PolicyDocument document) {
        return repository.findPrevious(document.kind(), document.version())
                .map(PolicyDocument::version)
                .orElse(null);
    }

    private List<PolicyRecipient> recipients() {
        List<PolicyRecipient> recipients = new ArrayList<>();
        for (PolicyRecipientSource source : recipientSources) {
            recipients.addAll(source.recipients());
        }
        return recipients;
    }

    private PolicyDocumentSummary summary(PolicyDocument document, List<String> changedSettings) {
        PolicyDraftReadiness readiness = document.status() == PolicyStatus.DRAFT
                ? new PolicyDraftReadiness(PolicyEnforceChecks.blockers(document.bodyHtml(), overseasUnanswered(
                        document.kind()))
                        .stream()
                        .map(PolicyEnforceBlocker::type)
                        .toList(), placeholders(document.bodyHtml()))
                : null;
        return new PolicyDocumentSummary(document.id(), document.kind(), document.version(), document.status(),
                document.effectiveFrom(), document.effectiveTo(), document.majorChange(),
                document.reconsentRequired(), document.approval(), document.createdAt(), document.updatedAt(),
                document.lockVersion(), readiness, changedSettings);
    }

    private static AuditEntry.Builder entry(PolicyAuditAction action, PolicyDocument document) {
        return AuditEntry.builder(action)
                .target(TARGET, document.id(), document.kind()
                        .name() + " v" + document.version())
                .detail("kind", document.kind()
                        .name())
                .detail("version", document.version());
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
