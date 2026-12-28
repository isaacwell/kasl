package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyEnforceAnswer;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceBlocker;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceBlockerType;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceItem;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceProcessorName;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceQuestion;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceQuestionType;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyEnforceReason;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyFillInPlace;
import dev.isaacwell.kasl.policy.PolicyEnforcementView.PolicyItemResult;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyOverseasView;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyFactView;
import dev.isaacwell.kasl.policy.internal.PolicySections.Section;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Applicability;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * 초안을 시행할 수 있는지와, 시행할 때 시스템이 확인한 것·관리자에게 물을 것을 정하는 한 곳. 시행 화면의 조회와 시행 요청, 목록의 초안 상태가 모두 이것을 쓴다.
 *
 * <p>
 * 시스템은 필수 항목이 본문에 "있는지"까지만 판정한다: 템플릿과 글자가 같거나({@code SAME}), 제목이 있고 그 아래에 글이 있다({@code KEPT}). 내용이 실제와 같은지는 말하지 않고,
 * 시행하는 관리자의 본문 확인이 맡는다. 제목만 남긴 항목, 표에서 지운 열, 지운 굵은 표시처럼 있다고 잘못 말할 수 있는 경우는 따로 보고 관리자에게 묻는다.
 */
public final class PolicyEnforceChecks {

    /** 빠진 항목의 질문 이름의 앞부분. 뒤에 제목이 온다. */
    private static final String SECTION_PREFIX = "section:";

    /** 필수 항목의 질문 이름의 앞부분. 뒤에 항목 이름이 온다. */
    private static final String ITEM_PREFIX = "item:";

    private static final Pattern HEADING = Pattern.compile("^\\s*<h2[^>]*>.*?</h2>", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);

    private static final Pattern CELL = Pattern.compile("<t[hd][^>]*>(.*?)</t[hd]>", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);

    private static final Pattern STRONG = Pattern.compile("<strong[^>]*>(.*?)</strong>", Pattern.CASE_INSENSITIVE
            | Pattern.DOTALL);

    private static final Pattern TABLE_ROW = Pattern.compile("<tr\\b", Pattern.CASE_INSENSITIVE);

    private static final List<PolicyEnforceAnswer> CONFIRM = List.of(PolicyEnforceAnswer.CONFIRMED);

    private final PolicyTemplates templates;

    /**
     * @param templates
     *            초안 템플릿
     */
    public PolicyEnforceChecks(PolicyTemplates templates) {
        this.templates = templates;
    }

    /**
     * 국외 이전에 관한 도우미의 답.
     *
     * @param none
     *            국외로 이전하는 개인정보가 없는 것이 분명한지(답, AI 기능, 제공받는 자 목록)
     * @param hostingCountries
     *            서버와 데이터베이스가 있는 해외 국가의 이름. 국내에 있으면 빈 목록, 모르면 {@code null}
     * @param view
     *            시행하면 버전에 고정되어 공개 폼이 안내할 국외 이전
     */
    public record Overseas(boolean none, @Nullable List<String> hostingCountries, PolicyOverseasView view) {
    }

    /**
     * 판정에 쓰는 값.
     *
     * @param kind
     *            문서의 종류
     * @param bodyHtml
     *            초안의 저장한 본문
     * @param templateHtml
     *            지금의 사실과 답으로 만든 본문
     * @param originTemplateHtml
     *            초안을 만들 때의 사실과 지금의 답으로 만든 본문. 사실이 그대로면 {@code templateHtml}과 같다
     * @param previousHtml
     *            직전 버전의 본문. 첫 버전이면 {@code null}
     * @param generated
     *            도우미가 만든 항목의 요약값(제목 → 요약값). 직접 쓴 초안이면 빈 값
     * @param facts
     *            지금의 사실과 사이트 설정의 값, 도우미의 답, 제공받는 자 목록
     * @param changedFacts
     *            초안을 만든 뒤 달라진 사이트 설정
     * @param processorName
     *            개인정보처리자의 지금 이름. 정하지 않았으면 {@code null}
     * @param processorNameInBody
     *            본문에 지금 이름이 있는지
     * @param oldProcessorName
     *            본문에 남은 직전 버전의 옛 이름. 없으면 {@code null}
     * @param guestArticle
     *            비회원이 쓴 댓글의 조가 템플릿의 몇 번째 항목인지. 없는 문서면 {@code null}
     * @param agencyMismatch
     *            위탁에 관한 두 답이 어긋나는지
     * @param overseas
     *            국외 이전에 관한 답. 처리방침이 아니면 {@code null}
     * @param overseasUnanswered
     *            처리방침을 시행하기 전에 꼭 답해야 하는 국외 이전 질문이 남았는지
     */
    public record Input(PolicyKind kind, String bodyHtml, String templateHtml, String originTemplateHtml,
            @Nullable String previousHtml, Map<String, String> generated, Map<String, String> facts,
            List<PolicyFactView> changedFacts, @Nullable String processorName, boolean processorNameInBody,
            @Nullable String oldProcessorName, @Nullable Integer guestArticle, boolean agencyMismatch,
            @Nullable Overseas overseas, boolean overseasUnanswered) {
    }

    /**
     * 판정한 결과.
     *
     * @param blockers
     *            채우기 전에는 시행할 수 없는 것
     * @param items
     *            필수 항목마다의 판정
     * @param processorName
     *            개인정보처리자의 이름. 정하지 않았으면 {@code null}
     * @param questions
     *            관리자에게 물을 것
     * @param overseas
     *            공개 폼이 안내할 국외 이전. 관리자가 본 뒤에 달라지면 판정의 표시도 달라진다. 처리방침이 아니면 {@code null}
     */
    public record Review(List<PolicyEnforceBlocker> blockers, List<PolicyEnforceItem> items,
            @Nullable PolicyEnforceProcessorName processorName, List<PolicyEnforceQuestion> questions,
            @Nullable PolicyOverseasView overseas) {

        /** 판정의 표시: 화면이 읽은 뒤 판정이 달라졌는지 비교한다. */
        public String token() {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256")
                        .digest(toString().getBytes(StandardCharsets.UTF_8));
                return HexFormat.of()
                        .formatHex(digest)
                        .substring(0, 16);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
            }
        }
    }

    /**
     * 채우기 전에는 시행할 수 없는 것. 목록은 이것만 부른다.
     *
     * @param bodyHtml
     *            초안의 저장한 본문
     * @param overseasUnanswered
     *            처리방침을 시행하기 전에 꼭 답해야 하는 국외 이전 질문이 남았는지
     */
    public static List<PolicyEnforceBlocker> blockers(String bodyHtml, boolean overseasUnanswered) {
        List<PolicyEnforceBlocker> blockers = new ArrayList<>();
        List<PolicyFillInPlace> places = new ArrayList<>();
        int index = 0;
        for (Section section : PolicySections.split(bodyHtml)) {
            int count = PolicyDocuments.placeholders(section.html());
            if (count > 0) {
                places.add(new PolicyFillInPlace(section.heading(), count, index));
                index += count;
            }
        }
        if (!places.isEmpty()) {
            blockers.add(new PolicyEnforceBlocker(PolicyEnforceBlockerType.PLACEHOLDERS, places));
        }
        if (PolicyDocuments.emptyBody(bodyHtml)) {
            blockers.add(new PolicyEnforceBlocker(PolicyEnforceBlockerType.EMPTY_BODY, List.of()));
        }
        if (overseasUnanswered) {
            blockers.add(new PolicyEnforceBlocker(PolicyEnforceBlockerType.OVERSEAS_ANSWERS, List.of()));
        }
        return blockers;
    }

    /** 초안 하나를 판정한다. 본문이 비었으면 채울 것만 있고 항목과 질문은 없다. */
    public Review review(Input input) {
        List<PolicyEnforceBlocker> blockers = blockers(input.bodyHtml(), input.overseasUnanswered());
        PolicyOverseasView overseas = input.overseas() == null
                ? null
                : input.overseas()
                        .view();
        if (PolicyDocuments.emptyBody(input.bodyHtml())) {
            return new Review(blockers, List.of(), null, List.of(), overseas);
        }
        Body body = new Body(input);
        List<PolicyEnforceItem> items = new ArrayList<>();
        List<PolicyEnforceQuestion> questions = new ArrayList<>();
        Set<String> evidence = new HashSet<>();
        for (PolicyChecklist.Item item : PolicyChecklist.items(input.kind(), input.facts())) {
            sections(item.check()).forEach(section -> evidence.add(heading(input, section)));
            Finding finding = find(input, body, item);
            items.add(new PolicyEnforceItem(item.id(), finding.result()));
            if (finding.result() == PolicyItemResult.ASK) {
                questions.add(new PolicyEnforceQuestion(ITEM_PREFIX + item.id(), PolicyEnforceQuestionType.ITEM,
                        options(input, item), item.id(), finding.reason(), finding.details(), List.of()));
            }
        }
        PolicyEnforceProcessorName name = null;
        if (input.processorName() != null) {
            boolean confirmed = input.processorNameInBody() && input.oldProcessorName() == null;
            name = new PolicyEnforceProcessorName(input.processorName(), confirmed);
            if (!confirmed) {
                questions.add(question("processor-name", PolicyEnforceQuestionType.PROCESSOR_NAME,
                        input.processorNameInBody() ? PolicyEnforceReason.OLD_NAME : PolicyEnforceReason.MISSING,
                        input.oldProcessorName() == null ? List.of() : List.of(input.oldProcessorName())));
            }
        }
        if (!input.changedFacts()
                .isEmpty()) {
            questions.add(new PolicyEnforceQuestion("facts", PolicyEnforceQuestionType.FACTS, CONFIRM, null, null,
                    List.of(), input.changedFacts()));
        }
        List<String> stale = body.stale();
        if (!stale.isEmpty()) {
            questions.add(question("stale", PolicyEnforceQuestionType.STALE, null, stale));
        }
        questions.addAll(missingSections(input, body, evidence));
        if (input.agencyMismatch()) {
            questions.add(question("agency-mismatch", PolicyEnforceQuestionType.AGENCY_MISMATCH, null, List.of()));
        }
        if (overseas != null && !overseasMatches(input, body, overseas)) {
            questions.add(question("overseas-match", PolicyEnforceQuestionType.OVERSEAS_MATCH, null, List.of()));
        }
        return new Review(blockers, items, name, questions, overseas);
    }

    private static PolicyEnforceQuestion question(String id, PolicyEnforceQuestionType type,
            @Nullable PolicyEnforceReason reason, List<String> details) {
        return new PolicyEnforceQuestion(id, type, CONFIRM, null, reason, details, List.of());
    }

    // ---- 필수 항목 ----

    /**
     * 항목 하나의 판정과, 묻는다면 그 까닭.
     */
    private record Finding(PolicyItemResult result, @Nullable PolicyEnforceReason reason, List<String> details) {

        static Finding found(State state) {
            return new Finding(state == State.SAME ? PolicyItemResult.SAME : PolicyItemResult.KEPT, null, List.of());
        }

        static Finding ask(PolicyEnforceReason reason, List<String> details) {
            return new Finding(PolicyItemResult.ASK, reason, details);
        }
    }

    /** 본문에 있으면 있음, 없으면 해당하지 않는 것이 분명한지, 그 밖에는 묻는다. 없다고 밝혀 적은 항목("제공하지 않습니다")도 있음이다. */
    private Finding find(Input input, Body body, PolicyChecklist.Item item) {
        if (item.id()
                .equals(PolicyChecklist.Item.OVERSEAS_DIRECT)
                && applicability(input, item) == Applicability.NOT_APPLICABLE) {
            // 국외 이전 항목이 본문에 있어도 그 국가를 적었다는 뜻은 아니다: 서버가 국내에 있으면 적을 국가가 없다
            return new Finding(PolicyItemResult.NOT_APPLICABLE, null, List.of());
        }
        Finding finding = switch (item.check()) {
            case PolicyChecklist.Present check -> present(input, body, check.sections());
            case PolicyChecklist.Column check -> {
                Finding present = present(input, body, List.of(check.section()));
                String header = templates.processingColumn(check.column());
                yield present.result() == PolicyItemResult.KEPT && !body.hasCell(heading(input, check.section()),
                        header)
                                ? Finding.ask(PolicyEnforceReason.COLUMN, List.of(header))
                                : present;
            }
            case PolicyChecklist.HostingCountry check -> hostingCountry(input, body, check.section());
            case PolicyChecklist.Emphasized() -> {
                List<String> plain = body.notEmphasized(input.guestArticle());
                yield plain.isEmpty()
                        ? Finding.found(body.allSame() ? State.SAME : State.KEPT)
                        : Finding.ask(PolicyEnforceReason.NOT_EMPHASIZED, plain);
            }
            case PolicyChecklist.Untouched() -> body.allSame()
                    ? Finding.found(State.SAME)
                    : Finding.ask(PolicyEnforceReason.EDITED, body.edited());
        };
        return finding.result() == PolicyItemResult.ASK && item.conditional()
                && applicability(input, item) == Applicability.NOT_APPLICABLE
                        ? new Finding(PolicyItemResult.NOT_APPLICABLE, null, List.of())
                        : finding;
    }

    private Finding present(Input input, Body body, List<String> sections) {
        State worst = State.SAME;
        for (String section : sections) {
            State state = body.state(heading(input, section));
            if (state == State.MISSING || state == State.EMPTIED) {
                return Finding.ask(state == State.MISSING ? PolicyEnforceReason.MISSING : PolicyEnforceReason.EMPTIED,
                        List.of(heading(input, section)));
            }
            worst = state == State.KEPT ? state : worst;
        }
        return Finding.found(worst);
    }

    /** 서버가 해외에 있으면 국외 이전 항목에 그 국가의 이름이 있어야 한다. 템플릿 그대로면 템플릿이 적었다. */
    private Finding hostingCountry(Input input, Body body, String section) {
        Finding present = present(input, body, List.of(section));
        List<String> countries = input.overseas() == null
                ? null
                : input.overseas()
                        .hostingCountries();
        if (present.result() != PolicyItemResult.KEPT || countries == null) {
            return present;
        }
        String text = PolicySections.text(body.html(heading(input, section)));
        List<String> missing = countries.stream()
                .filter(country -> !text.contains(country))
                .toList();
        return missing.isEmpty() ? present : Finding.ask(PolicyEnforceReason.COUNTRY, missing);
    }

    /**
     * 본문의 국외 이전 항목이 공개 폼이 안내할 국외 이전과 같은지. 템플릿 그대로면 같다. 직접 고쳤으면 표의 행 수가 템플릿과 같고 안내할 이전의 이름·연락처·국가·보관 기간이 모두 있을 때만 같다고
     * 본다(AI 업체의 정보처럼 빈 자리만 채운 초안). 표가 없는 템플릿이면 고친 문장이 이전을 말하는지 알 수 없어 묻는다.
     */
    private boolean overseasMatches(Input input, Body body, PolicyOverseasView overseas) {
        String heading = heading(input, "overseas");
        State state = body.state(heading);
        if (state == State.MISSING || state == State.EMPTIED) {
            // 안내할 것도 없으면 비교할 것이 없다. 국외 이전 항목이 필요한지는 필수 항목의 판정이 묻는다
            return overseas.transfers()
                    .isEmpty();
        }
        if (state == State.SAME) {
            return true;
        }
        String html = body.html(heading);
        int rows = rows(PolicySections.find(input.templateHtml(), heading)
                .map(Section::html)
                .orElse(""));
        String text = PolicySections.text(html);
        return rows > 0 && rows == rows(html) && overseas.transfers()
                .stream()
                .flatMap(transfer -> Stream.of(transfer.recipient(), transfer.contact(), transfer.country(), transfer
                        .retention()))
                .allMatch(text::contains);
    }

    private static int rows(String html) {
        return (int) TABLE_ROW.matcher(html)
                .results()
                .count();
    }

    private static Applicability applicability(Input input, PolicyChecklist.Item item) {
        Overseas overseas = input.overseas();
        return switch (item.id()) {
            case PolicyChecklist.Item.OVERSEAS -> overseas != null && overseas.none()
                    ? Applicability.NOT_APPLICABLE
                    : Applicability.UNKNOWN;
            case PolicyChecklist.Item.OVERSEAS_DIRECT -> {
                List<String> countries = overseas == null ? null : overseas.hostingCountries();
                yield countries == null
                        ? Applicability.UNKNOWN
                        : countries.isEmpty() ? Applicability.NOT_APPLICABLE : Applicability.APPLIES;
            }
            default -> PolicyTemplates.applicability(item.id(), input.facts());
        };
    }

    /** "해당 없음"은 조건부 항목이고 해당하는지 시스템이 모를 때만 고를 수 있다. 굵은 표시와 없어야 하는 조항은 "다른 곳에 적었다"가 답이 아니라 확인이다. */
    private static List<PolicyEnforceAnswer> options(Input input, PolicyChecklist.Item item) {
        if (item.check() instanceof PolicyChecklist.Emphasized || item.check() instanceof PolicyChecklist.Untouched) {
            return CONFIRM;
        }
        return item.conditional() && applicability(input, item) == Applicability.UNKNOWN
                ? List.of(PolicyEnforceAnswer.ELSEWHERE, PolicyEnforceAnswer.NOT_APPLICABLE)
                : List.of(PolicyEnforceAnswer.ELSEWHERE);
    }

    /** 증거가 되는 템플릿의 항목들. */
    private static List<String> sections(PolicyChecklist.Check check) {
        return switch (check) {
            case PolicyChecklist.Present present -> present.sections();
            case PolicyChecklist.Column column -> List.of(column.section());
            case PolicyChecklist.HostingCountry country -> List.of(country.section());
            case PolicyChecklist.Emphasized() -> List.of();
            case PolicyChecklist.Untouched() -> List.of();
        };
    }

    private String heading(Input input, String section) {
        return templates.sectionHeading(input.kind(), section);
    }

    // ---- 빠진 항목 ----

    /**
     * 템플릿에 있는데 본문에 없는 항목 가운데 물을 것. 필수 항목의 증거는 필수 항목으로 묻는다. 사이트 설정이 달라져 새로 생겼거나 이 초안에서 지운 것만 묻고, 전부터 없던 항목은 묻지 않는다. 비회원
     * 댓글의 조는 시행하면 비회원 댓글을 받기 시작하므로 늘, 따로 묻는다.
     */
    private static List<PolicyEnforceQuestion> missingSections(Input input, Body body, Set<String> evidence) {
        List<PolicyEnforceQuestion> questions = new ArrayList<>();
        Set<Integer> known = matched(body.template, input.originTemplateHtml());
        Set<Integer> before = input.previousHtml() == null
                ? body.generatedSections(input.generated())
                : matched(body.template, input.previousHtml());
        for (int i = 0; i < body.template.size(); i++) {
            String heading = body.template.get(i)
                    .heading();
            if (body.matches.containsKey(i) || heading.equals(PolicySections.PREAMBLE)) {
                continue;
            }
            if (input.guestArticle() != null && input.guestArticle() == i) {
                questions.add(question("guest-section", PolicyEnforceQuestionType.GUEST_SECTION, null, List.of(
                        heading)));
            } else if (!evidence.contains(heading)) {
                PolicyEnforceReason reason = !known.contains(i)
                        ? PolicyEnforceReason.NEW
                        : before.contains(i) ? PolicyEnforceReason.REMOVED : null;
                if (reason != null) {
                    questions.add(question(SECTION_PREFIX + heading, PolicyEnforceQuestionType.SECTION, reason, List
                            .of(heading)));
                }
            }
        }
        return questions;
    }

    private static Set<Integer> matched(List<Section> template, String html) {
        return PolicySections.match(template, PolicySections.split(html))
                .keySet();
    }

    // ---- 본문 ----

    /** 본문의 항목 하나와 템플릿의 같은 항목의 사이. */
    private enum State {
        SAME, KEPT, EMPTIED, MISSING
    }

    /** 템플릿과 맞춰 본 본문. */
    private static final class Body {

        private final List<Section> template;

        private final List<Section> body;

        private final SortedMap<Integer, Integer> matches;

        private final List<Section> origin;

        private final Map<String, String> generated;

        Body(Input input) {
            this.template = PolicySections.split(input.templateHtml());
            this.body = PolicySections.split(input.bodyHtml());
            this.matches = PolicySections.match(template, body);
            this.origin = PolicySections.split(input.originTemplateHtml());
            this.generated = input.generated();
        }

        State state(String heading) {
            int at = indexOf(heading);
            Integer current = at < 0 ? null : matches.get(at);
            return current == null ? State.MISSING : state(at, current);
        }

        private State state(int at, int current) {
            Section section = body.get(current);
            if (same(template.get(at), section)) {
                return State.SAME;
            }
            String content = HEADING.matcher(section.html())
                    .replaceFirst("");
            return PolicySections.text(content)
                    .isEmpty() ? State.EMPTIED : State.KEPT;
        }

        /** 그 제목의 템플릿 항목과 맞는 본문의 HTML. 없으면 빈 글자. */
        String html(String heading) {
            int at = indexOf(heading);
            Integer current = at < 0 ? null : matches.get(at);
            return current == null
                    ? ""
                    : body.get(current)
                            .html();
        }

        private int indexOf(String heading) {
            String wanted = PolicySections.text(heading);
            return IntStream.range(0, template.size())
                    .filter(i -> template.get(i)
                            .heading()
                            .equals(wanted))
                    .findFirst()
                    .orElse(-1);
        }

        boolean hasCell(String heading, String text) {
            return CELL.matcher(html(heading))
                    .results()
                    .anyMatch(cell -> PolicySections.text(cell.group(1))
                            .equals(text));
        }

        /** 템플릿이 굵게 적는 조항 가운데 본문에 없거나 굵은 표시가 없는 것의 제목. 빠진 비회원 댓글의 조는 따로 묻는다. */
        List<String> notEmphasized(@Nullable Integer guestArticle) {
            List<String> plain = new ArrayList<>();
            for (int i = 0; i < template.size(); i++) {
                if (!emphasized(template.get(i))) {
                    continue;
                }
                Integer current = matches.get(i);
                boolean asked = current == null && guestArticle != null && guestArticle == i;
                if (!asked && (current == null || !emphasized(body.get(current)))) {
                    plain.add(current == null
                            ? template.get(i)
                                    .heading()
                            : body.get(current)
                                    .heading());
                }
            }
            return plain;
        }

        /** 글이 들어 있는 굵은 표시가 있는지. */
        private static boolean emphasized(Section section) {
            return STRONG.matcher(section.html())
                    .results()
                    .anyMatch(strong -> !PolicySections.text(strong.group(1))
                            .isEmpty());
        }

        boolean allSame() {
            return edited().isEmpty();
        }

        /** 템플릿과 글자가 다르거나 템플릿에 없는 본문 항목의 제목. */
        List<String> edited() {
            Set<Integer> same = matches.entrySet()
                    .stream()
                    .filter(match -> same(template.get(match.getKey()), body.get(match.getValue())))
                    .map(Map.Entry::getValue)
                    .collect(Collectors.toSet());
            return IntStream.range(0, body.size())
                    .filter(i -> !same.contains(i))
                    .mapToObj(i -> body.get(i)
                            .heading())
                    .toList();
        }

        /** 도우미가 만든 뒤 손대지 않았는데 다시 만들면 달라지는 항목의 제목. 달라진 사이트 설정 때문에만 바뀌는 항목은 그 설정을 물을 때 함께 본다. */
        List<String> stale() {
            SortedMap<Integer, Integer> before = PolicySections.match(origin, body);
            Set<Integer> changedByFactsOnly = before.entrySet()
                    .stream()
                    .filter(match -> same(origin.get(match.getKey()), body.get(match.getValue())))
                    .map(Map.Entry::getValue)
                    .collect(Collectors.toSet());
            List<String> stale = new ArrayList<>();
            matches.forEach((fresh, current) -> {
                Section section = body.get(current);
                boolean untouched = PolicySections.hash(section.html())
                        .equals(generated.get(section.heading()));
                if (untouched && !changedByFactsOnly.contains(current) && !same(template.get(fresh), section)) {
                    stale.add(section.heading());
                }
            });
            return stale;
        }

        /** 도우미가 만들었던 항목(템플릿의 자리). */
        Set<Integer> generatedSections(Map<String, String> generated) {
            Set<String> titles = generated.keySet()
                    .stream()
                    .map(PolicySections::title)
                    .collect(Collectors.toSet());
            return IntStream.range(0, template.size())
                    .filter(i -> titles.contains(PolicySections.title(template.get(i)
                            .heading())))
                    .boxed()
                    .collect(Collectors.toSet());
        }

        private static boolean same(Section template, Section section) {
            return Objects.equals(PolicySections.hash(PolicySections.withNumberOf(template, section.heading())),
                    PolicySections.hash(section.html()));
        }
    }
}
