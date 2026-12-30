package dev.isaacwell.kasl.policy.internal;

import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHILD;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_CHECKS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_CHOICE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_NUMBER;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_ROWS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_SELECT;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_TEXT;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_TRUSTEE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.KIND_URL;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.MAX_LINE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.NONE;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.OTHER;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.OTHER_SUFFIX;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PLAN;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.PRIVACY;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.ROWS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.TERMS;
import static dev.isaacwell.kasl.policy.internal.PolicyQuestionParts.TEXT;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.forms.OverseasTransfer;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.policy.PolicyAnswer;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyMissingItems;
import dev.isaacwell.kasl.policy.PolicyMissingSetting;
import dev.isaacwell.kasl.policy.PolicyOverseasView;
import dev.isaacwell.kasl.policy.PolicyPreviewRequest;
import dev.isaacwell.kasl.policy.PolicyPreviewView.PolicyQuestionPreview;
import dev.isaacwell.kasl.policy.PolicyPreviewView;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PlanValues;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyField;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyFieldColumn;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyKnownValues;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyQuestion;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.PolicyShowWhen;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.SalesValues;
import dev.isaacwell.kasl.policy.internal.PolicyQuestionsView.TermsValues;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates.Fill;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingSummary;
import dev.isaacwell.kasl.settings.SettingType;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.IntSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 초안 작성 도우미의 질문과 답: 사이트가 답해야 채워지는 작성할 자리({@code [작성 필요: …]})를 묻고, 답을 사이트에 한 벌 저장해 세 문서(처리방침, 내부 관리계획, 아동용 안내)의 초안과 이후의
 * 버전에 함께 쓴다.
 *
 * <ul>
 * <li><b>질문 정의는 문서 종류·호 범위별 파일</b>({@link PrivacyPolicyQuestions}, {@link InternalPlanQuestionsA},
 * {@link InternalPlanQuestionsB}, {@link ChildPrivacyQuestions})에 있고 {@link #QUESTIONS}가 차례로 잇는다. 질문마다 바뀌지 않는 이름과
 * 버전({@code rev})이 있고, 문서마다 채우는 자리를 적는다. 둘 이상의 문서에 자리가 있으면 <b>공유 질문</b>이라 답 하나를 함께 쓴다(수탁자, 재수탁자, AI 학습 활용). 아동용 안내의
 * <b>파생 질문</b>은 처리방침의 답으로 미리 채우고 쉬운 말로 고쳐 쓴다.
 * <li><b>질문 하나 = 입력 칸 여러 개</b>({@link Field}) + 미리보기. 생성기({@link PolicyAnswerWriter})가 있는 질문은 서버에서 문단을 만든다. 생성기가 없는
 * 질문(선택지 {@code choice}와 글 상자 {@code text}, 수탁자의 {@code rows})은 답을 그대로 자리에 넣는다.
 * <li>답은 일부만 저장할 수 있다: 보이는 필수 칸이 비면 "일부만 답함"이고, 생성기가 있는 질문은 그 칸을 {@code [작성 필요: 칸 이름]}으로 남겨 미리보기와 항목 다시 만들기에 쓴다. 답으로
 * 초안을 만들거나 본문 전체를 바꾸려면 모두 답해야 한다({@link #missing(PolicyKind)}).
 * <li>이 사이트의 초안에 그 자리가 있을 때만 묻는다. 이미 사이트 설정·설정 파일에 있는 값은 묻지 않고 보인다({@link PolicyKnownValues}).
 * <li><b>법의 빈틈</b>은 기본값 없이 고르고, 사유를 꼭 적는다.
 * <li><b>저장</b>은 설정 저장소의 키 하나({@link #ANSWERS})다. 답마다 답할 때의 질문 버전과 질문 목록의 버전을 함께 적는다. 답은 도우미의 기억이지 공개 사실이 아니어서 답을 바꿔도
 * "갱신 필요"가 뜨지 않는다.
 * <li><b>버전 관리</b>: 질문의 뜻이 바뀌면 버전을 올리고 {@link Change}에 옛 답을 어떻게 가져올지 적는다. 확인이 필요하게 바뀐 질문의 옛 답은 "확인 필요"로 보이고 확인하기 전에는
 * 초안에 넣지 않는다. 없어진 질문({@link #RETIRED})의 답은 보관하되 쓰지 않는다. 새 질문은 답하지 않은 것으로 보인다({@link #pendingChanges()}).
 * </ul>
 */
public class PolicyQuestions {

    /** 개인정보 처리방침 화면에서 다루는 문서. */
    private static final Set<PolicyKind> PRIVACY_KINDS = Set.of(PolicyKind.PRIVACY_POLICY, PolicyKind.CHILD_PRIVACY);

    /** 사유의 최대 길이(기록 보관 기간의 이유와 같다). */
    public static final int MAX_REASON = 300;

    /** 표의 행으로 받는 답의 최대 행 수. */
    public static final int MAX_ROWS = 30;

    /**
     * 질문 목록의 버전. 질문을 더하거나({@code since}) 버전을 올릴 때 함께 올린다. 답마다 저장할 때의 이 값을 적어 두어, 그 뒤에 생긴 질문을 "새 질문"으로 알린다.
     */
    public static final int CATALOG = 1;

    /** 이 화면의 관리자 주소. 사이트 설정의 요약이 가리킨다. */
    public static final String SCREEN = "/policy-documents/questions";

    /** 답의 상태: 답하지 않음. */
    public static final String UNANSWERED = "unanswered";

    /** 답의 상태: 일부만 답함(보이는 필수 칸이 비었다). */
    public static final String INCOMPLETE = "incomplete";

    /** 답의 상태: 모두 답함. */
    public static final String ANSWERED = "answered";

    /** 답의 상태: 질문이 바뀌어 확인이 필요한 답(초안에 쓰지 않는다). */
    public static final String CONFIRM = "confirm";

    /** 제어 문자와 대괄호·꺾쇠는 받지 않는다: 대괄호는 작성할 자리의 표시와, 꺾쇠는 HTML과 헷갈린다(처리방침에 적는 정보와 같다). */
    private static final Pattern FORBIDDEN = Pattern.compile("[\\p{Cntrl}\\[\\]<>]");

    /** 예문의 대괄호 자리가 남은 긴 글. 같은 거부 검사이고, 오류 문구만 "자리를 채워 달라"로 알린다. 예문이 있는 글 상자에만 쓴다. */
    private static final Pattern PLACEHOLDER = Pattern.compile("[\\[\\]]");

    /** 답 끝의 마침표와 공백. */
    private static final Pattern TRAILING_PERIODS = Pattern.compile("[.。\\s]+$");

    /** 겹친 마침표 둘. */
    private static final Pattern DOUBLE_PERIOD = Pattern.compile("(?<!\\.)\\.\\.(?!\\.)");

    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** 칸이 없는 답(물을 칸이 모두 숨은 질문의 답). */
    private static final PolicyAnswer NOTHING = new PolicyAnswer(Map.of(), null);

    /** 내부 관리계획의 호 질문({@code plan-<호>}). */
    private static final Pattern PLAN_ITEM = Pattern.compile("plan-(\\d+)");

    private static final String TEMPLATE = "kasl.policy.template.";

    private static final String ANSWER = TEMPLATE + "answer.";

    private static final String ANSWERS_PREFIX = "answers.";

    /** 고른 이유를 적는 칸의 이름. */
    private static final String REASON = "reason";

    private static final String ERROR = "kasl.policy.questions.error.";

    /** 질문들(화면에 보일 차례). 자리의 메시지 키는 {@code kasl.policy.template.} 뒤다(이용약관의 자리는 {@code terms.}로 시작한다). */
    public static final List<Definition> QUESTIONS = Stream.of(InternalPlanQuestionsA.LIST, InternalPlanQuestionsB.LIST,
            PrivacyPolicyQuestions.LIST, ChildPrivacyQuestions.LIST, TermsQuestions.LIST)
            .flatMap(List::stream)
            .toList();

    /**
     * 없어진 질문. 답은 설정에 남지만(감사와 지난 기록을 위해) 화면과 초안에는 쓰지 않는다. 같은 이름을 다시 쓰지 않는다.
     */
    public static final List<Retired> RETIRED = List.of(
            // 설정 파일 kasl.ai.transfer.training·retention과 같은 사실이라 "이미 정한 값"으로 보인다
            new Retired("ai-provider-terms", 1, 1));

    /** 저장한 답(질문 이름 → 답과 답할 때의 버전). */
    public static final SettingKey<Map<String, Stored>> ANSWERS = SettingKey
            .builder("kasl.legal.policy-answers", new AnswersType(), Map.<String, Stored>of())
            .group(SettingGroup.PRIVACY)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .screen(SCREEN)
            .summary(value -> SettingSummary.of("kasl.settings.key.kasl.legal.policy-answers.summary",
                    settledCount(value)))
            .build();

    private final Settings settings;

    private final PolicyFacts facts;

    private final PolicyTemplates templates;

    private final PolicyContacts contacts;

    private final MessageSource messages;

    private final boolean english;

    private final Clock clock;

    private final IntSupplier adminAccounts;

    /** 옛 답을 새 버전으로 가져오는 방법. */
    public enum Carry {
        /** 선택지를 더하기만 했다: 옛 답이 여전히 맞아 그대로 쓴다. */
        KEEP,
        /** 뜻이 바뀌었다: 옛 답을 "확인 필요"로 보이고 확인하기 전에는 쓰지 않는다. */
        CONFIRM
    }

    /**
     * 질문의 버전 하나가 바뀐 기록. 무엇이 왜 바뀌었는지는 그 KASL 버전의 업그레이드 안내({@code kasl/upgrade/<버전>.txt})의 advice 항목으로 알린다.
     *
     * @param rev
     *            새 버전
     * @param carry
     *            그 앞의 버전에 한 답을 가져오는 방법
     */
    public record Change(int rev, Carry carry) {
    }

    /**
     * 없어진 질문.
     *
     * @param id
     *            질문 이름
     * @param lastRev
     *            마지막 버전
     * @param retiredIn
     *            없어진 질문 목록의 버전({@link #CATALOG})
     */
    public record Retired(String id, int lastRev, int retiredIn) {
    }

    /**
     * 저장한 답 하나.
     *
     * @param answer
     *            답
     * @param rev
     *            답할 때의 질문 버전
     * @param catalog
     *            답할 때의 질문 목록의 버전({@link #CATALOG})
     * @param savedAt
     *            마지막으로 저장한 시각. 저장하지 않은 답(미리보기)이면 {@code null}
     */
    public record Stored(PolicyAnswer answer, int rev, int catalog, @Nullable Instant savedAt) {

        /** 저장한 시각의 기록이 없는 답. */
        public Stored(PolicyAnswer answer, int rev, int catalog) {
            this(answer, rev, catalog, null);
        }
    }

    /**
     * 입력 칸 하나의 정의. 화면에는 {@link PolicyField}로 나간다. 만드는 법은 {@link PolicyQuestionParts}의 칸 종류마다의 메소드다.
     *
     * @param id
     *            칸 이름(질문 안에서 하나. 바꾸지 않는다)
     * @param kind
     *            종류({@code PolicyQuestionParts.KIND_*})
     * @param options
     *            선택지. {@code other}가 있으면 고를 때 {@code <칸>-other} 글 칸이 함께 나타난다
     * @param required
     *            보일 때 꼭 답해야 하는지(비면 "일부만 답함")
     * @param showWhen
     *            보이는 조건. 없으면 늘 보인다
     * @param max
     *            글의 최대 길이
     * @param columns
     *            {@code rows}의 칸들
     * @param alsoWhen
     *            {@code showWhen}과 함께 맞아야 하는 둘째 조건. 되풀이 목록의 칸에만 쓴다. 없으면 {@code null}
     * @param auto
     *            비워 두면 정해 둔 문장을 쓰는 칸인지. 화면은 그 문장을 보이고, 관리자가 고칠 때만 입력란을 연다
     * @param english
     *            영어 화면의 양식에 보일 글인지. 영어를 켜고 개인정보를 받는 양식이 있는 사이트에만 묻는다
     */
    public record Field(String id, String kind, List<String> options, boolean required, @Nullable ShowWhen showWhen,
            int max,
            List<Field> columns, @Nullable ShowWhen alsoWhen, boolean auto, boolean english) {

        /** 자동 문장도 영어 칸도 아닌 칸. */
        Field(String id, String kind, List<String> options, boolean required, @Nullable ShowWhen showWhen, int max,
                List<Field> columns) {
            this(id, kind, options, required, showWhen, max, columns, null, false, false);
        }

        /** 비워 두어도 되는 칸. */
        Field optional() {
            return new Field(id, kind, options, false, showWhen, max, columns, alsoWhen, auto,
                    english);
        }

        /** 같은 질문의 칸이 이 값들 가운데 하나일 때만 보인다. */
        Field when(String field, String... values) {
            return shown(new ShowWhen(null, field, List.of(values), false));
        }

        /** 같은 질문의 칸이 이 값들이 아닐 때만 보인다. */
        Field whenNot(String field, String... values) {
            return shown(new ShowWhen(null, field, List.of(values), true));
        }

        /** 다른 질문의 칸이 이 값들 가운데 하나일 때만 보인다(예: 운영을 맡겼을 때의 운영 담당자 칸). */
        Field whenAnswer(String question, String field, String... values) {
            return shown(new ShowWhen(question, field, List.of(values), false));
        }

        /** 다른 질문의 칸이 이 값들이 아닐 때(답하지 않았을 때 포함)만 보인다(예: 혼자 운영이 아닐 때의 사람 칸). */
        Field whenAnswerNot(String question, String field, String... values) {
            return shown(new ShowWhen(question, field, List.of(values), true));
        }

        /** 같은 행의 칸을 적었을 때만 보인다(예: 직접 고친 문장의 영어 칸). */
        Field whenFilled(String field) {
            return whenNot(field, "");
        }

        /** 앞의 조건에 더해, 같은 행의 칸이 이 값들 가운데 하나일 때만 보인다. */
        Field alsoWhen(String field, String... values) {
            return new Field(id, kind, options, required, showWhen, max, columns,
                    new ShowWhen(null, field, List.of(values), false), auto, english);
        }

        /** 비워 두면 정해 둔 문장을 쓰는 칸. */
        Field automatic() {
            return new Field(id, kind, options, false, showWhen, max, columns, alsoWhen, true,
                    english);
        }

        /** 영어 화면의 양식에 보일 글. */
        Field asEnglish() {
            return new Field(id, kind, options, required, showWhen, max, columns, alsoWhen, auto,
                    true);
        }

        /** 영어 칸을 뺀 되풀이 목록. */
        Field withoutEnglish() {
            return new Field(id, kind, options, required, showWhen, max, columns.stream()
                    .filter(column -> !column.english())
                    .toList(), alsoWhen, auto, english);
        }

        private Field shown(ShowWhen condition) {
            return new Field(id, kind, options, required, condition, max, columns, alsoWhen, auto,
                    english);
        }
    }

    /**
     * 칸이 보이는 조건({@link PolicyShowWhen}와 같다).
     *
     * @param question
     *            다른 질문이면 그 이름
     * @param field
     *            칸 이름
     * @param values
     *            값들
     * @param negate
     *            값들이 아닐 때 보이는지
     */
    public record ShowWhen(@Nullable String question, String field, List<String> values, boolean negate) {
    }

    /**
     * 질문 하나의 정의.
     *
     * @param id
     *            질문 이름(화면 문구의 키에도 쓴다). 바꾸지 않는다: 뜻이 완전히 달라지면 새 이름으로 만들고 옛 질문은 {@link #RETIRED}에 둔다
     * @param rev
     *            버전. 답의 뜻이 바뀌는 변경(칸·선택지의 뜻 변경·삭제, 범위)에서만 올린다. 문구·도움말·근거 표시만 바뀌면 올리지 않는다
     * @param lawGap
     *            법령에 정해진 기준이 없는 질문인지
     * @param fields
     *            입력 칸(차례대로). 보이는 조건은 앞의 칸만 가리킨다. 비었으면 묻지 않고 생성기가 문장만 만든다
     * @param keys
     *            문서마다 채우는 자리의 메시지 키({@code kasl.policy.template.} 뒤)
     * @param derivedFrom
     *            미리 채우는 처리방침의 질문(아동용 안내의 파생 질문). 없으면 {@code null}
     * @param history
     *            버전이 바뀐 기록(오래된 것부터)
     * @param since
     *            처음 생긴 질문 목록의 버전
     * @param writer
     *            칸으로 받은 답에서 문단을 만드는 생성기. 없으면 고른 선택지·글·행을 그대로 자리에 넣는다
     * @param shape
     *            되풀이 목록의 답을 표나 목록으로 만드는 것. 없으면 {@code null}
     * @param either
     *            보일 때 하나 이상 채워야 하는 목록들의 칸 이름. 없으면 빈 목록
     */
    public record Definition(String id, int rev, boolean lawGap, List<Field> fields,
            Map<PolicyKind, List<String>> keys, @Nullable String derivedFrom, List<Change> history, int since,
            @Nullable PolicyAnswerWriter writer, @Nullable Shape shape, List<String> either) {

        /** 표와 목록을 만들지 않는 질문. */
        Definition(String id, int rev, boolean lawGap, List<Field> fields,
                Map<PolicyKind, List<String>> keys, @Nullable String derivedFrom, List<Change> history, int since,
                @Nullable PolicyAnswerWriter writer) {
            this(id, rev, lawGap, fields, keys, derivedFrom, history, since, writer, null, List.of());
        }

        /** 모든 문서의 자리 키. */
        public Set<String> allKeys() {
            Set<String> all = new LinkedHashSet<>();
            for (List<String> list : keys.values()) {
                all.addAll(list);
            }
            return all;
        }

        /** 생성기를 둔다. */
        Definition withWriter(PolicyAnswerWriter generator) {
            return new Definition(id, rev, lawGap, fields, keys, derivedFrom, history, since, generator, shape,
                    either);
        }

        /** 되풀이 목록의 답을 표의 행이나 표, 목록으로 만드는 것을 둔다. */
        Definition withShape(Shape rows) {
            return new Definition(id, rev, lawGap, fields, keys, derivedFrom, history, since, writer, rows,
                    either);
        }

        /** 이 목록들 가운데 하나 이상을 채우게 한다. 목록마다는 비워 둘 수 있는 칸({@link Field#optional()})이어야 한다. */
        Definition withEither(String... lists) {
            return new Definition(id, rev, lawGap, fields, keys, derivedFrom, history, since, writer, shape,
                    List.of(lists));
        }

        /** 버전과 바뀐 기록을 둔다. */
        public Definition withHistory(int version, List<Change> changes) {
            return new Definition(id, version, lawGap, fields, keys, derivedFrom, changes, since, writer, shape,
                    either);
        }

        /** 되풀이 목록의 영어 칸을 묻지 않는 질문. */
        public Definition withoutEnglish() {
            return new Definition(id, rev, lawGap, fields.stream()
                    .map(Field::withoutEnglish)
                    .toList(), keys, derivedFrom, history, since, writer, shape, either);
        }

        /** 이 사이트에는 물을 칸이 없는 질문. */
        Definition withoutFields() {
            return new Definition(id, rev, lawGap, List.of(), keys, derivedFrom, history, since, writer, shape, either);
        }

        /** 이름으로 찾은 칸. 없으면 {@code null}. */
        @Nullable
        public Field field(String name) {
            return fields.stream()
                    .filter(field -> field.id()
                            .equals(name))
                    .findFirst()
                    .orElse(null);
        }
    }

    /** 되풀이 목록의 답을 자리에 넣을 표의 행, 표, 목록으로 만든다. 문단으로 적을 답이면 {@code null}({@link PolicyAnswerWriter}가 만든다). */
    @FunctionalInterface
    interface Shape {

        @Nullable
        Fill write(PolicyAnswerWriter.Input input);
    }

    /**
     * 미리보기의 결과: 질문마다의 미리보기와, 문서 전체의 초안을 만들 때 쓸 자리 채움·템플릿 답.
     *
     * @param view
     *            화면에 보낼 미리보기(전체 초안은 아직 없다)
     * @param fills
     *            자리 채움({@link #fills()}와 같은 모양)
     * @param templateAnswers
     *            템플릿 답({@link #templateAnswers()}와 같은 모양)
     */
    public record Preview(PolicyPreviewView view, Map<String, Fill> fills, Map<String, String> templateAnswers) {
    }

    /**
     * @param settings
     *            설정 저장소
     * @param facts
     *            지금의 사실
     * @param templates
     *            초안 템플릿(이 사이트의 초안에 남는 자리를 찾는다)
     * @param contacts
     *            처리방침에 적는 사이트의 값
     * @param messages
     *            문구 사전(답으로 채우는 근거 문구)
     * @param english
     *            사이트가 영어 화면을 켰는지. 켰으면 양식의 국외 이전 안내에 쓸 영어 글도 묻는다
     * @param clock
     *            답을 저장한 시각을 적는 시계
     * @param adminAccounts
     *            쓰는 중인 관리자 계정의 수를 센다. 내부 관리계획의 도우미가 보인다
     */
    public PolicyQuestions(Settings settings, PolicyFacts facts, PolicyTemplates templates, PolicyContacts contacts,
            MessageSource messages, boolean english, Clock clock, IntSupplier adminAccounts) {
        this.settings = settings;
        this.facts = facts;
        this.templates = templates;
        this.contacts = contacts;
        this.messages = messages;
        this.english = english;
        this.clock = clock;
        this.adminAccounts = adminAccounts;
    }

    /**
     * 내부 관리계획의 도우미에 저장한 답 가운데 이행 점검이 문장을 고르는 데 쓰는 것.
     *
     * @param solo
     *            혼자 운영한다고 답했는지
     * @param ownServerRoom
     *            서버가 직접 쓰는 건물 안에 있다고 답했는지
     * @param trustees
     *            개인정보 처리를 맡긴 업체의 이름. 없다고 답했으면 빈 목록, 답하지 않아 모르면 {@code null}
     */
    public record PlanOperation(boolean solo, boolean ownServerRoom, @Nullable List<String> trustees) {
    }

    /** 이행 점검이 문장을 고르는 데 쓰는 답. */
    @Transactional(readOnly = true)
    public PlanOperation planOperation() {
        Map<String, PolicyAnswer> answers = answersOf(settings.get(ANSWERS));
        Map<String, String> current = facts.current();
        List<String> trustees = List.copyOf(PolicyTrustees.names(answers, current, messages));
        return new PlanOperation(InternalPlanQuestionsA.SOLO_VALUE.equals(field(answers, InternalPlanQuestionsA.SOLO,
                PolicyQuestionParts.CHOICE)), InternalPlanQuestionsB.OWN_ROOM.equals(
                        field(answers,
                                InternalPlanQuestionsB.PLACE, InternalPlanQuestionsB.SERVER)),
                trustees.isEmpty() && !PolicyTrustees.none(answers, current, messages) ? null : trustees);
    }

    private static @Nullable Object field(Map<String, PolicyAnswer> answers, String question, String name) {
        PolicyAnswer answer = answers.get(question);
        return answer == null
                ? null
                : answer.fields()
                        .get(name);
    }

    /** 설정 저장소에 등록할 키. */
    public static List<SettingKey<?>> settingKeys() {
        return List.of(ANSWERS);
    }

    /** 그 종류의 질문과 저장한 답, 다시 묻지 않는 값. */
    @Transactional(readOnly = true)
    public PolicyQuestionsView view(PolicyKind kind) {
        SettingValue<Map<String, Stored>> stored = settings.find(ANSWERS, null);
        Map<String, PolicyAnswer> context = answersOf(stored.value());
        int seen = seenCatalog(stored.value());
        PolicyKnownValues known = known(kind, context, applicable(kind).stream()
                .map(Definition::id)
                .collect(Collectors.toSet()));
        Map<String, String> input = draftInput();
        List<PolicyQuestion> questions = new ArrayList<>();
        Instant savedAt = null;
        for (Definition definition : applicable(kind)) {
            if (ChildPrivacyQuestions.OVERSEAS.equals(definition.id())
                    && ChildPrivacyQuestions.overseasNotApplicable(context)) {
                // 쉬운 말로 고쳐 쓸 행이 없다: 나머지 국외 이전은 정해 둔 쉬운 문장으로 적는다
                continue;
            }
            if (definition.fields()
                    .isEmpty()) {
                // 물을 것이 없는 호: 문장만 초안에 들어간다
                continue;
            }
            Stored answer = stored.value()
                    .get(definition.id());
            Instant saved = answer == null ? null : answer.savedAt();
            if (saved != null && (savedAt == null || saved.isAfter(savedAt))) {
                savedAt = saved;
            }
            String state = state(definition, answer, context, input);
            PolicyAnswer derived = null;
            String source = definition.derivedFrom();
            if (source != null) {
                Stored from = stored.value()
                        .get(source);
                if (from != null && ANSWERED.equals(state(asked(definition(source), input), from, context, input))) {
                    derived = ChildPrivacyQuestions.OVERSEAS.equals(definition.id())
                            ? PolicyOverseas.childAnswer(from.answer(), messages)
                            : from.answer();
                }
            }
            questions.add(new PolicyQuestion(definition.id(), definition.rev(), definition.lawGap(),
                    definition.fields()
                            .stream()
                            .map(field -> fieldView(definition, field, input))
                            .toList(),
                    state, CONFIRM.equals(state) ? changes(definition, answer) : List.of(),
                    answer == null && !stored.value()
                            .isEmpty() && definition.since() > seen,
                    kinds(definition), source, derived, answer == null ? null : answer.answer(),
                    PolicyVendorExampleList.of(definition.id(), LocaleContextHolder.getLocale())));
        }
        return new PolicyQuestionsView(kind, questions, known,
                chosen(context, InternalPlanQuestionsA.AGENCY), stored.version(), savedAt);
    }

    /**
     * 그 종류의 질문에 답을 저장한다. 빈 답은 저장한 답을 지운다. 요청에 없는 질문의 답(다른 종류에만 있는 질문, 확인 필요인 채로 둔 답, 없어진 질문)은 그대로 둔다. 저장한 답은 지금의 질문
     * 버전으로 적힌다(확인 필요였던 답은 확인한 것이 된다). 필수 칸이나 사유가 비어도 저장한다("일부만 답함").
     *
     * @throws InvalidInputException
     *             모르는 질문이거나, 선택지에 없는 값이거나, 길거나 쓸 수 없는 글자가 있을 때(칸은 {@code answers.<질문>.<칸>})
     * @throws ConflictException
     *             화면이 읽은 뒤 다른 사람이 먼저 바꿨을 때
     */
    @Transactional
    public PolicyQuestionsView update(PolicyAnswersUpdateRequest request) {
        Map<String, Definition> byId = byId(request.kind());
        SettingValue<Map<String, Stored>> before = settings.find(ANSWERS, null);
        Map<String, PolicyAnswer> context = answersOf(before.value());
        context.putAll(request.answers());
        List<FieldMessage> errors = new ArrayList<>();
        Map<String, @Nullable PolicyAnswer> cleaned = new LinkedHashMap<>();
        for (Map.Entry<String, PolicyAnswer> entry : new TreeMap<>(request.answers()).entrySet()) {
            Definition definition = byId.get(entry.getKey());
            if (definition == null) {
                errors.add(FieldMessage.of(ANSWERS_PREFIX + entry.getKey(), ERROR + "unknown"));
                continue;
            }
            cleaned.put(definition.id(), clean(definition, entry.getValue(), context, errors));
        }
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        if (before.version() != request.version()) {
            throw new ConflictException();
        }
        SortedMap<String, Stored> next = new TreeMap<>(before.value());
        Instant now = clock.instant()
                .truncatedTo(ChronoUnit.MILLIS);
        for (Map.Entry<String, @Nullable PolicyAnswer> entry : cleaned.entrySet()) {
            PolicyAnswer answer = entry.getValue();
            if (answer == null) {
                next.remove(entry.getKey());
            } else {
                Definition definition = Objects.requireNonNull(byId.get(entry.getKey()));
                next.put(entry.getKey(), new Stored(answer, definition.rev(), CATALOG, now));
            }
        }
        SettingChange change = SettingChange.withoutReason()
                .expectingVersion(before.version());
        if (next.isEmpty()) {
            if (before.stored()) {
                settings.reset(ANSWERS, null, change);
            }
        } else {
            settings.set(ANSWERS, null, Map.copyOf(next), change);
        }
        return view(request.kind());
    }

    /**
     * 저장하지 않고 보낸 답으로 미리보기를 만든다. 보낸 답은 저장할 때처럼 다듬되 잘못된 값은 오류 없이 뺀다(입력하는 중이다). 보내지 않은 질문은 저장한 답을 쓴다. 이 문서에 해당하는 질문마다 초안에
     * 들어갈 문단과 빈 필수 칸을 돌려준다. 답하지 않은 생성기 질문도 문단을 만들어 빈 칸을 {@code [작성 필요: 칸 이름]}으로 보인다.
     */
    @Transactional(readOnly = true)
    public Preview preview(PolicyPreviewRequest request) {
        Map<String, Definition> byId = byId(request.kind());
        Map<String, Stored> stored = settings.get(ANSWERS);
        Map<String, PolicyAnswer> context = answersOf(stored);
        context.putAll(request.answers());
        Map<String, String> input = draftInput();
        Map<String, Stored> merged = new LinkedHashMap<>(stored);
        for (Map.Entry<String, PolicyAnswer> entry : request.answers()
                .entrySet()) {
            Definition definition = byId.get(entry.getKey());
            if (definition == null) {
                continue;
            }
            PolicyAnswer answer = clean(definition, entry.getValue(), context, new ArrayList<>());
            if (answer == null) {
                merged.remove(definition.id());
            } else {
                merged.put(definition.id(), new Stored(answer, definition.rev(), CATALOG));
            }
        }
        Set<String> placed = templates.placeholderKeys(request.kind(), input);
        Map<String, PolicyAnswer> usable = usable(merged, input);
        Map<String, Fill> fills = fills(merged, input);
        List<PolicyQuestionPreview> previews = new ArrayList<>();
        for (Definition definition : byId.values()) {
            if (definition.fields()
                    .isEmpty()) {
                continue;
            }
            PolicyAnswer answer = usable.get(definition.id());
            Stored saved = merged.get(definition.id());
            PolicyAnswer shown = saved == null ? new PolicyAnswer(Map.of(), null) : saved.answer();
            List<String> paragraphs = new ArrayList<>();
            PolicyAnswerWriter writer = definition.writer();
            if (writer != null && (answer != null || saved == null)) {
                // 이 문서에 남은 자리 가운데 첫 자리의 문장(자리마다 문장이 다른 질문)
                List<String> keys = definition.keys()
                        .getOrDefault(request.kind(), List.of())
                        .stream()
                        .filter(placed::contains)
                        .toList();
                Shape shape = definition.shape();
                // 한 표의 행을 자리 둘에 나눠 채우는 질문(백업과 접속기록)은 두 자리를 모두 보인다
                for (String key : keys.isEmpty() ? List.of("") : shape == null ? List.of(keys.getFirst()) : keys) {
                    PolicyAnswerWriter.Input in = new PolicyAnswerWriter.Input(definition.id(), shown, usable, input,
                            messages, key);
                    Fill shaped = shape == null ? null : shape.write(in);
                    if (shaped == null || shaped instanceof Fill.DropRow) {
                        paragraphs.addAll(singlePeriods(writer.write(in)));
                    } else {
                        paragraphs.addAll(paragraphs(singlePeriods(shaped)));
                    }
                }
            } else if (answer != null && TermsQuestions.AUTOMATED_SIGNUP.equals(definition.id())) {
                // 이 답은 조항 전체를 고른다: 고른 선택지의 조항을 그대로 보인다
                Map<String, String> chosen = new LinkedHashMap<>(input);
                chosen.putAll(templateAnswers(merged, input));
                paragraphs.addAll(templates.termsAutomatedLines(chosen));
            } else if (answer != null && TermsQuestions.WITHDRAWAL.equals(definition.id())) {
                // 이 답은 문장 안의 일수다: 일수가 들어간 항을 보인다
                Map<String, String> chosen = new LinkedHashMap<>(input);
                chosen.putAll(templateAnswers(merged, input));
                paragraphs.addAll(templates.termsWithdrawalLines(chosen));
            } else if (answer != null && TermsQuestions.SHIPPING.equals(definition.id())) {
                // 이 답은 문장 하나를 고른다: 그 문장이 든 항을 보인다
                Map<String, String> chosen = new LinkedHashMap<>(input);
                chosen.putAll(templateAnswers(merged, input));
                paragraphs.addAll(templates.termsShippingLines(chosen));
            } else if (answer != null) {
                for (String key : definition.keys()
                        .getOrDefault(request.kind(), List.of())) {
                    for (String paragraph : paragraphs(fills.get(key))) {
                        if (!paragraphs.contains(paragraph)) {
                            paragraphs.add(paragraph);
                        }
                    }
                }
            }
            previews.add(new PolicyQuestionPreview(definition.id(), fixed(definition, input), paragraphs,
                    missing(definition, shown, usable, input)));
        }
        return new Preview(new PolicyPreviewView(previews, null), fills, templateAnswers(merged, input));
    }

    /**
     * 저장한 답으로 채울 자리들(자리의 메시지 키 → 채울 것). 초안을 만들 때와 항목을 다시 만들 때 쓴다. 확인 필요인 답과 없어진 질문의 답은 쓰지 않는다(자리로 남는다). 일부만 답한 답은 생성기가
     * 있는 질문만 쓴다(빈 칸이 {@code [작성 필요: 칸 이름]}으로 남는다).
     */
    @Transactional(readOnly = true)
    public Map<String, Fill> fills() {
        return fills(settings.get(ANSWERS), draftInput());
    }

    /**
     * 저장한 답과 주어진 사실로 채울 자리들. 사실이 바뀌면 문서의 글이 달라지는지 비교할 때 쓴다.
     */
    @Transactional(readOnly = true)
    public Map<String, Fill> fills(Map<String, String> facts) {
        return fills(settings.get(ANSWERS), draftInput(facts));
    }

    /** 저장한 답과 주어진 사실로 본 {@link #templateAnswers()}. */
    @Transactional(readOnly = true)
    public Map<String, String> templateAnswers(Map<String, String> facts) {
        return templateAnswers(settings.get(ANSWERS), draftInput(facts));
    }

    /**
     * 템플릿이 문장을 고르는 데 쓰는 답(사실과 같은 모양: {@code answer.<질문>} → 고른 선택지, {@code answer.<질문>.<칸>} → 칸의 글). 문장 구조가 답에 따라 달라지는
     * 질문(AI 학습 활용, 수탁자 없음, 운영 위탁)이 쓴다. 버전의 사실에는 넣지 않는다(답은 공개 사실이 아니다). 초안에 쓰는 답만 담는다.
     */
    @Transactional(readOnly = true)
    public Map<String, String> templateAnswers() {
        return templateAnswers(settings.get(ANSWERS), draftInput());
    }

    /**
     * 저장한 답으로 그 종류의 초안을 만들기 전에 채워야 하는 것: 이 사이트에 해당하는 질문 가운데 모두 답하지 않은 것과, 질문의 문장에 들어가는 설정 값. 템플릿이 직접 넣는 설정 값은
     * {@link PolicyDocuments#missing(PolicyKind)}가 더한다. 설정에서 가져온 값 말고 비워도 되는 칸은 세지 않는다.
     */
    @Transactional(readOnly = true)
    public PolicyMissingItems missing(PolicyKind kind) {
        Map<String, Stored> stored = settings.get(ANSWERS);
        Map<String, PolicyAnswer> context = answersOf(stored);
        Map<String, String> input = draftInput();
        Map<String, PolicyAnswer> usable = usable(stored, input);
        List<PolicyMissingItems.PolicyMissingQuestion> questions = new ArrayList<>();
        Set<PolicyMissingSetting> needs = new LinkedHashSet<>();
        for (Definition definition : applicable(kind)) {
            Stored item = stored.get(definition.id());
            PolicyAnswer answer = item == null ? NOTHING : item.answer();
            String state = state(definition, item, context, input);
            if (!ANSWERED.equals(state)) {
                questions.add(missingQuestion(kind, definition, item, state, context, input));
            }
            PolicyAnswerWriter writer = definition.writer();
            if (writer != null) {
                // 확인이 필요한 답은 지금의 선택지에 없는 값일 수 있다: 문장을 만들 때처럼 쓰지 않는다
                PolicyAnswerWriter.Input in = new PolicyAnswerWriter.Input(definition.id(),
                        CONFIRM.equals(state) ? NOTHING : answer, usable, input, messages, "");
                writer.write(in);
                needs.addAll(in.needs());
            }
        }
        if (kind == PolicyKind.CHILD_PRIVACY) {
            // 다른 나라로 가는 정보는 처리방침의 답으로 적는다: 거기에 답하지 않았으면 이 문서도 채울 수 없다
            for (Definition definition : overseasQuestions(input)) {
                Stored item = stored.get(definition.id());
                String state = state(definition, item, context, input);
                if (!ANSWERED.equals(state)) {
                    questions.add(missingQuestion(PolicyKind.PRIVACY_POLICY, definition, item, state, context, input));
                }
            }
        }
        return new PolicyMissingItems(questions, List.copyOf(needs));
    }

    private PolicyMissingItems.PolicyMissingQuestion missingQuestion(PolicyKind kind, Definition definition,
            @Nullable Stored item, String state, Map<String, PolicyAnswer> context, Map<String, String> input) {
        PolicyAnswer answer = item == null ? NOTHING : item.answer();
        return new PolicyMissingItems.PolicyMissingQuestion(definition.id(), kind, state, CONFIRM.equals(state)
                ? null
                : firstMissing(definition, answer, missing(definition, answer, context, input),
                        PolicyTrustees.names(context, input, messages)));
    }

    /**
     * 국외 이전 질문들에 저장한 답으로 만든 국외 이전 목록. 처리방침을 시행할 때 그 버전에 고정하고, 공개 폼이 그 목록으로 방문자에게 안내한다.
     *
     * @return 모두 답하지 않았으면 빈 값
     */
    @Transactional(readOnly = true)
    public Optional<List<OverseasTransfer>> overseasTransfers() {
        Map<String, Stored> stored = settings.get(ANSWERS);
        Map<String, PolicyAnswer> context = answersOf(stored);
        Map<String, String> input = draftInput();
        boolean answered = overseasQuestions(input).stream()
                .allMatch(definition -> ANSWERED.equals(state(definition, stored.get(definition.id()), context,
                        input)));
        return answered ? Optional.of(PolicyOverseas.transfers(context, english)) : Optional.empty();
    }

    /**
     * 처리방침을 시행하면 공개 폼이 안내할 국외 이전. 시행 화면이 본문과 비교해 보게 표로 보인다.
     */
    @Transactional(readOnly = true)
    public PolicyOverseasView overseasView() {
        return PolicyOverseas.view(overseasTransfers().orElse(null), facts.current(), messages);
    }

    /** 서버와 데이터베이스가 있는 해외 국가의 이름(처리방침 본문에 적는 말). 국내에 있다고 답했으면 빈 목록, 답하지 않았으면 {@code null}이다. */
    @Transactional(readOnly = true)
    @Nullable
    public List<String> hostingCountries() {
        return PolicyOverseas.hostingCountries(answersOf(settings.get(ANSWERS)), messages);
    }

    private List<Definition> overseasQuestions(Map<String, String> input) {
        return PolicyOverseas.QUESTIONS.stream()
                .map(id -> asked(definition(id), input))
                .toList();
    }

    /** 이 사이트에 물을 칸만 남긴 질문. 백업을 두지 않으면 백업의 암호화를 묻지 않는다. 영어 칸은 영어 화면을 켰고, 그 이전이 닿는 양식이 있을 때만 묻는다. */
    private Definition asked(Definition definition, Map<String, String> input) {
        if (InternalPlanQuestionsA.ENCRYPTION.equals(definition.id()) && !InternalPlanQuestionsA.backupKept(input)) {
            return definition.withoutFields();
        }
        return english && PolicyOverseas.reachesForm(definition.id(), input) ? definition : definition.withoutEnglish();
    }

    /**
     * 처리방침·아동용 안내의 질문 가운데 확인이 필요한 답과 마지막으로 저장한 뒤 새로 생긴 질문의 수(이 사이트의 문서에 해당하는 질문만). 점검 알림이 쓴다: 질문이 바뀐 것을 관리자에게 알린다. 답을
     * 저장한 적이 없으면 새 질문은 세지 않는다(도우미를 아직 쓰지 않았다).
     */
    @Transactional(readOnly = true)
    public int pendingChanges() {
        return pending(PRIVACY_KINDS).size();
    }

    /**
     * 이용약관의 질문 가운데 처리방침·아동용 안내에는 쓰지 않는 질문의 수. 세는 기준은 {@link #pendingChanges()}와 같고, 함께 쓰는 질문은 거기서 세므로 뺀다: 화면이 달라 알림도 따로
     * 낸다.
     */
    @Transactional(readOnly = true)
    public int pendingTermsChanges() {
        return pendingOnly(PolicyKind.TERMS, PRIVACY_KINDS);
    }

    /**
     * 내부 관리계획에만 쓰는 질문의 수. 세는 기준은 {@link #pendingChanges()}와 같고, 다른 문서도 쓰는 질문은 그 문서의 수에 들어가므로 뺀다.
     */
    @Transactional(readOnly = true)
    public int pendingPlanChanges() {
        return pendingOnly(PolicyKind.INTERNAL_PLAN, EnumSet.complementOf(EnumSet.of(PolicyKind.INTERNAL_PLAN)));
    }

    private int pendingOnly(PolicyKind kind, Set<PolicyKind> others) {
        Set<String> only = new LinkedHashSet<>(pending(EnumSet.of(kind)));
        only.removeAll(pending(others));
        return only.size();
    }

    private Set<String> pending(Set<PolicyKind> kinds) {
        Map<String, Stored> stored = settings.get(ANSWERS);
        if (stored.isEmpty()) {
            return Set.of();
        }
        Map<String, PolicyAnswer> context = answersOf(stored);
        int seen = seenCatalog(stored);
        Set<String> counted = new LinkedHashSet<>();
        for (PolicyKind kind : kinds) {
            if (!PolicyTemplates.available(kind, facts.current())) {
                continue;
            }
            for (Definition definition : applicable(kind)) {
                Stored answer = stored.get(definition.id());
                if (CONFIRM.equals(state(definition, answer, context))
                        || (answer == null && definition.since() > seen)) {
                    counted.add(definition.id());
                }
            }
        }
        return counted;
    }

    /**
     * 그 종류의 문서에 쓰는 질문마다 저장한 답의 질문 버전(질문 이름 순). 문서를 시행할 때 기록에 남긴다. 답의 값은 담지 않는다. 답하지 않은 질문과 사유가 빠진 답은 빠진다.
     */
    @Transactional(readOnly = true)
    public Map<String, Integer> revisions(PolicyKind kind) {
        Map<String, Stored> stored = settings.get(ANSWERS);
        Map<String, Integer> revisions = new TreeMap<>();
        for (Definition definition : applicable(kind)) {
            Stored answer = stored.get(definition.id());
            if (answer != null && !reasonMissing(definition, answer.answer())) {
                revisions.put(definition.id(), answer.rev());
            }
        }
        return revisions;
    }

    /**
     * 저장한 두 답이 어긋나는지: 수탁자는 없다고 하고 운영은 맡겼다고 했으면 처리방침(아동용 안내)과 내부 관리계획이 서로 다르게 쓴다
     * ({@link InternalPlanQuestionsB#agencyMismatch}). 그 문서를 시행할 때 확인받는다. 아동용 안내는 수탁자를 자기 질문으로 따로 답한다.
     */
    @Transactional(readOnly = true)
    public boolean agencyMismatch(PolicyKind kind) {
        if (kind == PolicyKind.TERMS) {
            return false;
        }
        Map<String, PolicyAnswer> answers = answersOf(settings.get(ANSWERS));
        String trustees = kind == PolicyKind.CHILD_PRIVACY
                ? ChildPrivacyQuestions.TRUSTEES
                : InternalPlanQuestionsB.TRUSTEES;
        return InternalPlanQuestionsB.agencyMismatch(chosen(answers, trustees),
                chosen(answers, InternalPlanQuestionsA.AGENCY));
    }

    /** 이름으로 찾은 질문의 정의. */
    public static Definition definition(String id) {
        return QUESTIONS.stream()
                .filter(definition -> definition.id()
                        .equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("모르는 질문: " + id));
    }

    /** 답의 상태(다른 질문의 답을 보지 않고). */
    public static String state(Definition definition, @Nullable Stored stored) {
        return state(definition, stored, Map.of());
    }

    /**
     * 답의 상태: 없으면 답하지 않음. 그 뒤에 확인이 필요한 변경이 있었거나, 저장한 값이 지금의 선택지에 없으면 확인 필요. 보이는 필수 칸이 비었으면 일부만 답함. 아니면 모두 답함.
     *
     * @param context
     *            질문 이름마다의 답(다른 질문의 답에 따라 보이는 칸)
     */
    static String state(Definition definition, @Nullable Stored stored, Map<String, PolicyAnswer> context) {
        if (stored == null) {
            return settled(definition, context) ? ANSWERED : UNANSWERED;
        }
        if (!changes(definition, stored).isEmpty() || !fits(definition, stored.answer())) {
            return CONFIRM;
        }
        return missing(definition, stored.answer(), context).isEmpty() ? ANSWERED : INCOMPLETE;
    }

    /**
     * 답이 없어도 문장이 정해지는 질문인지: 생성기가 있고, 보이는 필수 칸이 하나도 없다. 칸이 없는 호와 다른 질문의 답으로 칸이 모두 숨은 질문이 그렇다. 저장할 칸이 없어 답이 저장되지 않으므로, 이런
     * 질문은 빈 답으로 모두 답한 것으로 본다.
     */
    static boolean settled(Definition definition, Map<String, PolicyAnswer> context) {
        return definition.writer() != null && definition.fields()
                .stream()
                .noneMatch(field -> field.required() && visible(field, Map.of(), context));
    }

    /**
     * 보이는 필수 칸 가운데 빈 칸의 이름. 되풀이 목록은 행이 없거나 어느 행의 필수 칸이 비면 그 목록의 이름이다. "그 밖에"를 골랐는데 글이 없으면 {@code <칸>-other}, 사유를 남겨야 하는
     * 질문인데 사유가 없으면 {@code reason}이다.
     */
    public static List<String> missing(Definition definition, PolicyAnswer answer, Map<String, PolicyAnswer> context) {
        List<String> missing = new ArrayList<>();
        Map<String, Object> own = answer.fields();
        for (Field field : definition.fields()) {
            if (!visible(field, own, context)) {
                continue;
            }
            Object value = own.get(field.id());
            if (value == null) {
                if (field.required()) {
                    missing.add(field.id());
                }
                continue;
            }
            if (field.kind()
                    .equals(KIND_ROWS) && value instanceof List<?> rows && rowMissing(field, rows)) {
                missing.add(field.id());
            }
            if (chose(value, OTHER) && !(own.get(field.id() + OTHER_SUFFIX) instanceof String)) {
                missing.add(field.id() + OTHER_SUFFIX);
            }
        }
        eitherMissing(definition, own, context).ifPresent(missing::add);
        if (reasonMissing(definition, answer)) {
            missing.add(REASON);
        }
        return missing;
    }

    /** 하나 이상 채워야 하는 목록이 보이는데 모두 비었으면 그 첫 목록의 이름. */
    private static Optional<String> eitherMissing(Definition definition, Map<String, Object> own,
            Map<String, PolicyAnswer> context) {
        List<String> shown = definition.fields()
                .stream()
                .filter(field -> definition.either()
                        .contains(field.id()) && visible(field, own, context))
                .map(Field::id)
                .toList();
        return shown.stream()
                .anyMatch(own::containsKey)
                        ? Optional.empty()
                        : shown.stream()
                                .findFirst();
    }

    /** 저장한 답의 수. 사유가 빠진 답은 아직 정한 것이 아니라 세지 않는다. */
    private static long settledCount(Map<String, Stored> stored) {
        long unsettled = QUESTIONS.stream()
                .filter(definition -> {
                    Stored item = stored.get(definition.id());
                    return item != null && reasonMissing(definition, item.answer());
                })
                .count();
        return stored.size() - unsettled;
    }

    /** 법이 정하지 않아 고른 이유를 남겨야 하는 질문인데 사유가 비었는지. 사유가 없는 답은 초안과 시행 기록에 쓰지 않는다. */
    private static boolean reasonMissing(Definition definition, PolicyAnswer answer) {
        return definition.lawGap() && answer.reason() == null;
    }

    /** 어느 행의 필수 칸이 비었는지. */
    private static boolean rowMissing(Field field, List<?> rows) {
        for (Object row : rows) {
            for (Field column : field.columns()) {
                Object cell = row instanceof Map<?, ?> cells ? cells.get(column.id()) : null;
                if (cellRequired(column, row) && (cell == null || String.valueOf(cell)
                        .isBlank())) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 이 행에서 꼭 채울 칸인지. 숨은 칸은 묻지 않는다. */
    private static boolean cellRequired(Field column, Object row) {
        return column.required() && cellVisible(column, row);
    }

    /** 이 행에서 보이는 칸인지: 조건이 없거나 같은 행의 칸이 조건에 맞을 때(예: 근거가 법령상 의무인 행의 근거 법령). */
    private static boolean cellVisible(Field column, Object row) {
        return cellMatches(column.showWhen(), row) && cellMatches(column.alsoWhen(), row);
    }

    private static boolean cellMatches(@Nullable ShowWhen condition, Object row) {
        if (condition == null) {
            return true;
        }
        if (!(row instanceof Map<?, ?> cells)) {
            return false;
        }
        Object value = cells.get(condition.field());
        return condition.values()
                .contains(value == null
                        ? ""
                        : String.valueOf(value)
                                .strip()) != condition.negate();
    }

    /** 첫 빈 칸의 이름. 되풀이 목록이면 그 행의 칸({@code rows[1].name}), 행이 없으면 목록의 이름. */
    private static @Nullable String firstMissing(Definition definition, PolicyAnswer answer, List<String> missing,
            Set<String> trustees) {
        if (missing.isEmpty()) {
            return null;
        }
        String name = missing.getFirst();
        Field field = definition.field(name);
        if (field != null && answer.fields()
                .get(name) instanceof List<?> rows) {
            for (int i = 0; i < rows.size(); i++) {
                Object row = rows.get(i);
                for (Field column : field.columns()) {
                    Object cell = row instanceof Map<?, ?> cells ? cells.get(column.id()) : null;
                    if (staleTrustee(column, row, trustees) || (cellRequired(column, row) && (cell == null || String
                            .valueOf(cell)
                            .isBlank()))) {
                        return name + "[" + i + "]." + column.id();
                    }
                }
            }
        }
        return name;
    }

    /**
     * 지금의 사실과 설정까지 본 답의 상태. 다른 질문의 답으로 "해당 없음"이 정해진 질문은 답하지 않아도 모두 답한 것이다.
     */
    private String state(Definition definition, @Nullable Stored stored, Map<String, PolicyAnswer> context,
            Map<String, String> input) {
        String state = state(definition, stored, context);
        if (CONFIRM.equals(state)) {
            return state;
        }
        if (notApplicable(definition, context, input)) {
            return ANSWERED;
        }
        if (stored == null) {
            return state;
        }
        return missing(definition, stored.answer(), context, input).isEmpty() ? ANSWERED : INCOMPLETE;
    }

    /** 지금의 사실과 설정까지 본 빈 필수 칸. */
    private List<String> missing(Definition definition, PolicyAnswer answer, Map<String, PolicyAnswer> context,
            Map<String, String> input) {
        if (notApplicable(definition, context, input)) {
            return List.of();
        }
        Map<String, Object> fields = answer.fields();
        List<String> missing = missing(definition, answer, context);
        Set<String> trustees = PolicyTrustees.names(context, input, messages);
        for (Field field : definition.fields()) {
            // 고른 뒤에 수탁자 목록에서 빠졌거나 이름이 바뀐 업체는 다시 골라야 한다. 저장한 답은 지우지 않는다
            if (visible(field, fields, context) && fields.get(field.id()) instanceof List<?> rows && !missing.contains(
                    field.id()) && rows.stream()
                            .anyMatch(row -> field.columns()
                                    .stream()
                                    .anyMatch(column -> staleTrustee(column, row, trustees)))) {
                missing.add(field.id());
            }
        }
        return missing;
    }

    /** 이 행에서 고른 수탁자가 지금의 수탁자 목록에 없는지. */
    private static boolean staleTrustee(Field column, Object row, Set<String> trustees) {
        return column.kind()
                .equals(KIND_TRUSTEE) && row instanceof Map<?, ?> cells
                && cells.get(column
                        .id()) instanceof String name
                && !name.isBlank() && !trustees.contains(name);
    }

    private boolean notApplicable(Definition definition, Map<String, PolicyAnswer> context,
            Map<String, String> input) {
        if (definition.id()
                .equals(ChildPrivacyQuestions.OVERSEAS)) {
            return ChildPrivacyQuestions.overseasNotApplicable(context);
        }
        // 수탁자가 없으면 재수탁자도 없다: 묻지 않는다
        return definition.id()
                .equals("subcontract") && PolicyTrustees.none(context, input, messages);
    }

    /** 칸이 보이는지: 조건이 없거나, 조건의 칸 값이 맞을 때. 같은 질문은 이 답의 칸을, 다른 질문은 그 질문의 답을 본다. */
    static boolean visible(Field field, Map<String, Object> own, Map<String, PolicyAnswer> context) {
        ShowWhen condition = field.showWhen();
        return condition == null || matches(condition, own, context);
    }

    private static boolean matches(ShowWhen condition, Map<String, Object> own, Map<String, PolicyAnswer> context) {
        String question = condition.question();
        Map<String, Object> source;
        if (question == null) {
            source = own;
        } else {
            PolicyAnswer other = context.get(question);
            source = other == null ? Map.of() : other.fields();
        }
        Object value = source.get(condition.field());
        boolean matches = condition.values()
                .stream()
                .anyMatch(wanted -> chose(value, wanted));
        return matches != condition.negate();
    }

    /** 저장한 답에서 그 질문의 고른 것. 답하지 않았으면 {@code null}. */
    private static @Nullable String chosen(Map<String, PolicyAnswer> answers, String question) {
        PolicyAnswer answer = answers.get(question);
        return answer != null && answer.fields()
                .get(CHOICE) instanceof String value ? value : null;
    }

    /** 고른 값이 이것인지(여러 개 고르는 칸은 그 가운데 하나라도). */
    private static boolean chose(@Nullable Object value, String option) {
        if (value instanceof List<?> list) {
            return list.contains(option);
        }
        return option.equals(value);
    }

    /** 저장한 값이 지금의 선택지에 모두 있는지(선택지를 없앴으면 확인 필요). */
    private static boolean fits(Definition definition, PolicyAnswer answer) {
        for (Field field : definition.fields()) {
            Object value = answer.fields()
                    .get(field.id());
            if (value == null || field.options()
                    .isEmpty()) {
                continue;
            }
            List<?> values = value instanceof List<?> list ? list : List.of(value);
            if (!field.options()
                    .containsAll(values)) {
                return false;
            }
        }
        return true;
    }

    /** 답할 때의 버전 뒤에 확인이 필요하게 바뀐 버전들. 저장한 버전이 지금 버전보다 크면(버전을 되돌린 경우) 확인 필요로 본다. */
    private static List<Integer> changes(Definition definition, @Nullable Stored stored) {
        if (stored == null || stored.rev() == definition.rev()) {
            return List.of();
        }
        if (stored.rev() > definition.rev()) {
            return List.of(definition.rev());
        }
        List<Integer> revs = new ArrayList<>();
        for (Change change : definition.history()) {
            if (change.rev() > stored.rev() && change.rev() <= definition.rev() && change.carry() == Carry.CONFIRM) {
                revs.add(change.rev());
            }
        }
        return List.copyOf(revs);
    }

    private static int seenCatalog(Map<String, Stored> stored) {
        int seen = 0;
        for (Stored answer : stored.values()) {
            seen = Math.max(seen, answer.catalog());
        }
        return seen;
    }

    private static List<PolicyKind> kinds(Definition definition) {
        List<PolicyKind> kinds = new ArrayList<>();
        for (PolicyKind kind : PolicyKind.values()) {
            if (definition.keys()
                    .containsKey(kind)) {
                kinds.add(kind);
            }
        }
        return kinds;
    }

    private static Map<String, PolicyAnswer> answersOf(Map<String, Stored> stored) {
        Map<String, PolicyAnswer> answers = new LinkedHashMap<>();
        stored.forEach((id, item) -> answers.put(id, item.answer()));
        return answers;
    }

    /** 초안에 쓰는 답: 모두 답한 답, 생성기가 있는 질문은 일부만 답한 답도(사유가 빠진 답은 빼고). */
    private Map<String, PolicyAnswer> usable(Map<String, Stored> stored, Map<String, String> input) {
        Map<String, PolicyAnswer> context = answersOf(stored);
        Map<String, PolicyAnswer> usable = new LinkedHashMap<>();
        for (Definition question : QUESTIONS) {
            Definition definition = asked(question, input);
            Stored item = stored.get(definition.id());
            String state = state(definition, item, context, input);
            if (item != null
                    && (ANSWERED.equals(state) || (definition.writer() != null && INCOMPLETE.equals(state)
                            && !reasonMissing(definition, item.answer())))) {
                usable.put(definition.id(), item.answer());
            } else if (item == null && ANSWERED.equals(state)) {
                usable.put(definition.id(), NOTHING);
            }
        }
        return usable;
    }

    private Map<String, Definition> byId(PolicyKind kind) {
        Map<String, Definition> byId = new LinkedHashMap<>();
        for (Definition definition : applicable(kind)) {
            byId.put(definition.id(), definition);
        }
        return byId;
    }

    private List<Definition> applicable(PolicyKind kind) {
        Map<String, String> input = draftInput();
        Set<String> keys = templates.placeholderKeys(kind, input);
        return QUESTIONS.stream()
                .filter(definition -> definition.keys()
                        .getOrDefault(kind, List.of())
                        .stream()
                        .anyMatch(keys::contains))
                .map(definition -> asked(definition, input))
                .toList();
    }

    /** 템플릿과 생성기가 읽는 값: 지금의 사실과 사이트 설정의 값. */
    private Map<String, String> draftInput() {
        return draftInput(facts.current());
    }

    private Map<String, String> draftInput(Map<String, String> values) {
        Map<String, String> input = new LinkedHashMap<>(values);
        input.putAll(contacts.draftValues());
        return input;
    }

    private Map<String, Fill> fills(Map<String, Stored> stored, Map<String, String> input) {
        Map<String, PolicyAnswer> usable = usable(stored, input);
        Map<String, Fill> fills = new LinkedHashMap<>();
        for (Definition definition : QUESTIONS) {
            PolicyAnswer answer = usable.get(definition.id());
            if (answer == null) {
                continue;
            }
            for (String key : definition.allKeys()) {
                Fill fill = fill(definition, key, answer, usable, input);
                if (fill != null) {
                    fills.put(key, fill);
                }
            }
        }
        return fills;
    }

    private Map<String, String> templateAnswers(Map<String, Stored> stored, Map<String, String> input) {
        Map<String, PolicyAnswer> usable = usable(stored, input);
        Map<String, String> values = new LinkedHashMap<>(PolicyOverseas.reach(usable));
        usable.forEach((id, answer) -> answer.fields()
                .forEach((field, value) -> {
                    if (value instanceof String text) {
                        if (field.equals(CHOICE)) {
                            values.put(PolicyTemplates.ANSWER_PREFIX + id, text);
                        }
                        values.put(PolicyTemplates.ANSWER_PREFIX + id + "." + field, text);
                    } else if (value instanceof Number number) {
                        values.put(PolicyTemplates.ANSWER_PREFIX + id + "." + field, number.toString());
                    }
                }));
        return values;
    }

    private PolicyField fieldView(Definition definition, Field field, Map<String, String> input) {
        return new PolicyField(field.id(), field.kind(), field.options(), field.required(), showWhenView(field),
                field.max(), field.columns()
                        .stream()
                        .map(column -> new PolicyFieldColumn(column.id(), column.kind(), column.options(),
                                column.required(), column.max(), showWhenView(column),
                                column.alsoWhen() == null ? null : showWhenView(column.alsoWhen()),
                                column.auto()
                                        ? PolicyOverseas.autoText(definition.id(), field.id(), column.id(), input,
                                                messages)
                                        : null))
                        .toList());
    }

    private static @Nullable PolicyShowWhen showWhenView(Field field) {
        ShowWhen condition = field.showWhen();
        return condition == null
                ? null
                : new PolicyShowWhen(condition.question(), condition.field(), condition.values(), condition.negate());
    }

    private static PolicyShowWhen showWhenView(ShowWhen condition) {
        return new PolicyShowWhen(condition.question(), condition.field(), condition.values(), condition.negate());
    }

    private PolicyKnownValues known(PolicyKind kind, Map<String, PolicyAnswer> answers, Set<String> asked) {
        PolicyContactsView view = contacts.view();
        Map<String, String> now = facts.current();
        // 법이 요구하는 것은 성명이나 부서 이름이다(법 제30조 ① 6호). 직위만 비었으면 보호책임자가 없는 것이 아니라 직위가 빠진 것이다
        String title = view.officerTitle();
        boolean titleMissing = !view.officerName()
                .isBlank() && title.isBlank();
        String officer = view.officerName()
                .isBlank()
                        ? view.officerDepartment()
                        : titleMissing ? view.officerName() : view.officerName() + " " + title;
        // 접수 부서가 비었으면 보호책임자의 연락처로 함께 받는 것이라 빠진 것이 아니다(처리방침이 그렇게 안내한다). 부서를 따로 두었을 때만 그 연락처가 빠질 수 있다
        boolean accessContactMissing = !view.accessByOfficer() && view.accessContact()
                .isBlank();
        String reports = now.get("report.records");
        String provider = now.get(PolicyTemplates.AI_PROVIDER);
        return new PolicyKnownValues(view.processorName(),
                officer.isBlank() ? null : officer, titleMissing,
                view.accessByOfficer() ? null : view.accessDepartment(), accessContactMissing,
                now.get(RetentionChoices.FACT_BACKUP_DAYS),
                now.get(RetentionChoices.FACT_PRIVACY_RECORDS), reports == null ? null : reports.split(";", 2)[0],
                now.get(RetentionChoices.FACT_ACCESS_LOG_DAYS), provider,
                provider == null ? null : now.get(PolicyTemplates.AI_TRANSFER_RECIPIENT),
                provider == null ? null : now.get(PolicyTemplates.AI_TRANSFER_TRAINING),
                provider == null ? null : now.get(PolicyTemplates.AI_TRANSFER_RETENTION),
                PolicyTrustees.known(now, answers, asked, messages), termsValues(now),
                kind == PolicyKind.INTERNAL_PLAN ? planValues(now) : null);
    }

    /** 내부 관리계획 초안이 설정에서 채우는 값. */
    private PlanValues planValues(Map<String, String> now) {
        String intrusion = PolicyImports.intrusion(now);
        boolean notProvider = PolicyImports.NOT_PROVIDER.equals(intrusion);
        return new PlanValues(adminAccounts.getAsInt(), now.get(PolicyTemplates.AUTH_ADMIN_IDLE_TIMEOUT),
                PolicyImports.domesticOnly(now), PolicyImports.allowOnly(now),
                PolicyImports.workHours(now.get(PolicyImports.FACT_WORK_HOURS), messages),
                now.get(PolicyImports.FACT_TRAINING_INTERVAL), now.get(PolicyImports.FACT_TRAINING_START),
                PolicyImports.trainingMethods(now),
                intrusion == null ? null : !notProvider,
                notProvider ? message(TEMPLATE + "plan.14.s.intrusion-reason") : null);
    }

    /** 이용약관 초안이 설정에서 채우는 값. 이용약관을 만들 수 없는 사이트는 {@code null}. */
    private @Nullable TermsValues termsValues(Map<String, String> now) {
        if (!PolicyTemplates.available(PolicyKind.TERMS, now)) {
            return null;
        }
        return new TermsValues(contacts.siteName(), now.get(PolicyTemplates.MEMBER_SIGNUP_MODE),
                now.get(PolicyTemplates.MEMBER_UNDER_14),
                now.get(PolicyTemplates.MEMBER_APPROVAL_RETENTION), now.get(PolicyTemplates.MEMBER_DORMANT_PURGE),
                now.containsKey(PolicyTemplates.COMMENT_MEMBER), now.containsKey(PolicyTemplates.COMMENT_GUEST),
                now.containsKey(PolicyTemplates.MEMBER_UPLOAD), PolicyTemplates.termsAudience(now),
                salesValues(now));
    }

    /** 이용약관 초안이 채우는 판매의 값. 팔지 않는 사이트는 {@code null}. */
    private static @Nullable SalesValues salesValues(Map<String, String> now) {
        return SalesFacts.sells(now)
                ? new SalesValues(List.of(now.getOrDefault(SalesFacts.KINDS, "")
                        .split(",")), now.getOrDefault(SalesFacts.BUYERS, ""),
                        now.getOrDefault(SalesFacts.RECURRING, ""), now.get(SalesFacts.ESCROW),
                        SalesFacts.buyerContact(now))
                : null;
    }

    /**
     * 답을 검사해 다듬는다. 빈 답(칸이 모두 없음)이면 {@code null}. 숨은 칸과 모르는 칸은 버린다. 잘못된 값은 오류를 더하고 그 칸을 뺀다.
     */
    private @Nullable PolicyAnswer clean(Definition definition, PolicyAnswer answer, Map<String, PolicyAnswer> context,
            List<FieldMessage> errors) {
        String prefix = ANSWERS_PREFIX + definition.id() + ".";
        Map<String, Object> fields = new LinkedHashMap<>();
        for (Field field : definition.fields()) {
            // 보이는 조건은 앞에서 읽은 칸을 본다
            if (!visible(field, fields, context)) {
                continue;
            }
            Object raw = answer.fields()
                    .get(field.id());
            Object value = value(field, raw, prefix + field.id(), errors);
            if (value == null) {
                continue;
            }
            fields.put(field.id(), value);
            if (chose(value, OTHER)) {
                String name = field.id() + OTHER_SUFFIX;
                String other = singleLine(stringOf(answer.fields()
                        .get(name)));
                if (other != null && check(prefix + name, other, MAX_LINE, false, errors)) {
                    fields.put(name, other);
                }
            }
        }
        if (fields.isEmpty()) {
            // 칸 없이 적어 둔 사유는 버린다(초안에 쓰이지 않는다)
            return null;
        }
        String reason = null;
        if (definition.lawGap()) {
            reason = singleLine(answer.reason());
            // 사유가 비어도 저장한다(쓰다 만 답이다). 사유가 없는 동안은 일부만 답한 것이라 초안에 쓰지 않는다
            if (reason != null) {
                check(prefix + REASON, reason, MAX_REASON, false, errors);
            }
        }
        return new PolicyAnswer(fields, reason);
    }

    /** 칸 하나의 값을 그 종류대로 읽는다. 비었거나 잘못됐으면 {@code null}(잘못됐으면 오류를 더한다). */
    private @Nullable Object value(Field field, @Nullable Object raw, String name, List<FieldMessage> errors) {
        if (raw == null) {
            return null;
        }
        return switch (field.kind()) {
            case KIND_TEXT -> {
                String text = singleLine(stringOf(raw));
                yield text != null && check(name, text, field.max(), field.max() > MAX_LINE, errors) ? text : null;
            }
            case KIND_CHOICE, KIND_SELECT -> {
                String chosen = blankToNull(stringOf(raw));
                if (chosen != null && !field.options().contains(chosen)) {
                    errors.add(FieldMessage.of(name, ERROR + "choice"));
                    yield null;
                }
                yield chosen;
            }
            case KIND_NUMBER -> number(field, raw, name, errors);
            case KIND_CHECKS -> checked(field, raw, name, errors);
            case KIND_ROWS -> rows(field, raw, name, errors);
            default -> null;
        };
    }

    /** 수 칸의 글을 읽는다. 범위 밖이거나 숫자가 아니면 오류를 더하고 {@code null}이다. */
    private static @Nullable String number(Field field, Object raw, String name, List<FieldMessage> errors) {
        String text = blankToNull(stringOf(raw));
        if (text == null) {
            return null;
        }
        int min = TermsQuestions.minimum(field.id());
        String digits = text.strip();
        int number = digits.matches("\\d{1,9}") ? Integer.parseInt(digits) : -1;
        if (number < min || number > field.max()) {
            errors.add(FieldMessage.of(name, ERROR + "number-range", min, field.max()));
            return null;
        }
        return Integer.toString(number);
    }

    /** 여러 개 고른 값(선택지의 차례로, 겹친 것은 하나로). 하나도 없으면 {@code null}. */
    private @Nullable List<String> checked(Field field, Object raw, String name, List<FieldMessage> errors) {
        if (!(raw instanceof List<?> list)) {
            errors.add(FieldMessage.of(name, ERROR + "choice"));
            return null;
        }
        Set<String> chosen = new LinkedHashSet<>();
        for (Object item : list) {
            chosen.add(String.valueOf(item));
        }
        List<String> allowed = field.options();
        if (!allowed.containsAll(chosen)) {
            errors.add(FieldMessage.of(name, ERROR + "choice"));
            return null;
        }
        List<String> values = allowed.stream()
                .filter(chosen::contains)
                .toList();
        return values.isEmpty() ? null : values;
    }

    /** 처리방침에 링크로 넣을 수 있는 주소인지: {@code https}이고 호스트가 있으며, 사용자 정보와 정화기가 링크를 지울 글자가 없다. */
    private static boolean webAddress(String text) {
        try {
            URI uri = new URI(text);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    /** 되풀이 목록의 행. 모든 칸이 빈 행은 버린다(오류의 행 번호는 보낸 차례). 행이 없으면 {@code null}. */
    private static @Nullable List<Map<String, String>> rows(Field field, Object raw, String name,
            List<FieldMessage> errors) {
        if (!(raw instanceof List<?> list)) {
            return null;
        }
        List<Map<String, String>> rows = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof Map<?, ?> cells)) {
                continue;
            }
            Map<String, String> row = new LinkedHashMap<>();
            boolean empty = true;
            for (Field column : field.columns()) {
                // 숨은 칸에 남은 글은 버린다(근거를 바꾸기 전에 적은 법령 등)
                String cell = cellVisible(column, cells) ? singleLine(stringOf(cells.get(column.id()))) : null;
                String cellName = name + "[" + i + "]." + column.id();
                if (cell != null) {
                    empty = false;
                    if (column.options()
                            .isEmpty()) {
                        if (check(cellName, cell, column.max(), false, errors) && column.kind()
                                .equals(KIND_URL) && !webAddress(cell)) {
                            errors.add(FieldMessage.of(cellName, ERROR + "url"));
                        }
                    } else if (!column.options()
                            .contains(cell)) {
                        // 고르는 칸은 선택지에 있는지만 본다(최대 길이가 없다)
                        errors.add(FieldMessage.of(cellName, ERROR + "choice"));
                    }
                }
                row.put(column.id(), cell == null ? "" : cell);
            }
            if (!empty) {
                rows.add(Map.copyOf(row));
            }
        }
        if (rows.size() > MAX_ROWS) {
            errors.add(FieldMessage.of(name, ERROR + "too-many-rows", MAX_ROWS));
            return null;
        }
        return rows.isEmpty() ? null : List.copyOf(rows);
    }

    /** 길이와 글자를 본다. 맞으면 {@code true}. */
    private static boolean check(String field, String value, int max, boolean example, List<FieldMessage> errors) {
        if (value.length() > max) {
            errors.add(FieldMessage.of(field, "kasl.policy.contacts.error.too-long", max));
            return false;
        }
        if (example && PLACEHOLDER.matcher(value)
                .find()) {
            errors.add(FieldMessage.of(field, ERROR + "placeholder"));
            return false;
        }
        if (FORBIDDEN.matcher(value)
                .find()) {
            errors.add(FieldMessage.of(field, "kasl.policy.contacts.error.characters"));
            return false;
        }
        return true;
    }

    /** 내부 관리계획의 호 질문이면 그 호의 KASL 문장(미리보기에서 그 호 전체를 읽게). */
    private List<String> fixed(Definition definition, Map<String, String> input) {
        Matcher matcher = PLAN_ITEM.matcher(definition.id());
        if (!matcher.matches()) {
            return List.of();
        }
        return templates.planFixedLines(Integer.parseInt(matcher.group(1)), input);
    }

    /** 미리보기에 보일 자리 채움의 글. 표의 행은 넣지 않는다(화면이 추가한 항목을 표로 보인다). 자리를 지우거나 템플릿이 문장을 고르는 답이면 빈 목록. */
    private static List<String> paragraphs(@Nullable Fill fill) {
        return switch (fill) {
            case null -> List.of();
            case Fill.Text text -> List.of(text.text());
            case Fill.Paragraphs list -> list.paragraphs();
            case Fill.Table table -> List.of(table.lead());
            case Fill.Listing list -> Stream.concat(Stream.of(list.lead()), list.items()
                    .stream())
                    .toList();
            case Fill.Items items -> items.items();
            default -> List.of();
        };
    }

    /** 답을 그 자리에 넣을 것으로 바꾼다. 템플릿이 답을 보고 문장을 고르는 자리이거나 맞지 않는 답이면 {@code null}(자리로 남거나 템플릿이 정한다). */
    private @Nullable Fill fill(Definition definition, String key, PolicyAnswer answer,
            Map<String, PolicyAnswer> usable, Map<String, String> input) {
        PolicyAnswerWriter writer = definition.writer();
        if (writer != null) {
            PolicyAnswerWriter.Input in = new PolicyAnswerWriter.Input(definition.id(), answer, usable, input,
                    messages, key);
            Shape shape = definition.shape();
            Fill shaped = shape == null ? null : shape.write(in);
            if (shaped != null) {
                return singlePeriods(shaped);
            }
            List<String> paragraphs = writer.write(in);
            if (paragraphs.isEmpty()) {
                return Fill.dropParagraph();
            }
            return Fill.paragraphs(singlePeriods(paragraphs));
        }
        // 생성기가 없는 질문: 수탁자의 행, 선택지와 글, 글 상자
        String text = answer.fields()
                .get(TEXT) instanceof String value ? value : null;
        if (definition.field(ROWS) != null) {
            return rowsFill(key, answer);
        }
        if (definition.field(CHOICE) != null) {
            return choiceFill(answer.fields()
                    .get(CHOICE) instanceof String value ? value : null, text);
        }
        if (text == null) {
            return null;
        }
        // 약관의 문장이 자리 뒤에 마침표를 찍는다: 답 끝의 마침표는 뺀다
        String fitting = key.startsWith(TERMS)
                ? TRAILING_PERIODS.matcher(text)
                        .replaceFirst("")
                : text;
        return fitting.isEmpty() ? null : Fill.text(fitting);
    }

    /** 답 끝의 마침표가 문장의 마침표와 겹친 것("없음..")을 하나로 줄인다. 말줄임표(셋 이상)는 그대로 둔다. */
    private static List<String> singlePeriods(List<String> paragraphs) {
        return paragraphs.stream()
                .map(paragraph -> DOUBLE_PERIOD.matcher(paragraph)
                        .replaceAll("."))
                .toList();
    }

    private static Fill singlePeriods(Fill fill) {
        return switch (fill) {
            case Fill.Rows rows -> Fill.rows(singlePeriodRows(rows.rows()));
            case Fill.Table table -> Fill.linkedTable(table.lead(), table.caption(), table.headers(), table.rows()
                    .stream()
                    .map(row -> row.stream()
                            .map(cell -> new Fill.Cell(singlePeriods(List.of(cell.text()))
                                    .getFirst(), cell.href()))
                            .toList())
                    .toList());
            case Fill.Listing list -> Fill.list(list.lead(), singlePeriods(list.items()));
            default -> fill;
        };
    }

    private static List<List<String>> singlePeriodRows(List<List<String>> rows) {
        return rows.stream()
                .map(PolicyQuestions::singlePeriods)
                .toList();
    }

    /** 수탁자: 처리방침의 표는 행으로, 아동용 안내는 목록 항목으로, 내부 관리계획은 한 줄로. "수탁자 없음"이면 처리방침의 행과 아동용 안내의 줄을 지운다. */
    private @Nullable Fill rowsFill(String key, PolicyAnswer answer) {
        if (NONE.equals(answer.fields()
                .get(CHOICE))) {
            if (key.startsWith(PLAN)) {
                return Fill.text(message(ANSWER + "trustees-none"));
            }
            return key.startsWith(CHILD) ? Fill.drop() : Fill.dropRow();
        }
        List<Map<String, String>> rows = new ArrayList<>();
        if (answer.fields()
                .get(ROWS) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> cells) {
                    rows.add(Map.of("name", String.valueOf(Objects.requireNonNullElse(cells.get("name"), "")),
                            "task", String.valueOf(Objects.requireNonNullElse(cells.get("task"), ""))));
                }
            }
        }
        if (rows.isEmpty()) {
            return null;
        }
        if (key.startsWith(PRIVACY)) {
            return Fill.rows(rows.stream()
                    .map(row -> List.of(Objects.requireNonNull(row.get("name")), Objects.requireNonNull(row.get(
                            "task"))))
                    .toList());
        }
        List<String> items = new ArrayList<>();
        for (Map<String, String> row : rows) {
            String name = Objects.requireNonNull(row.get("name"));
            String task = Objects.requireNonNull(row.get("task"));
            items.add(name.isEmpty() ? task : message(ANSWER + "trustee-item", name, task));
        }
        if (key.startsWith(CHILD)) {
            return Fill.items(items);
        }
        return Fill.text(String.join(", ", items));
    }

    private @Nullable Fill choiceFill(@Nullable String choice, @Nullable String text) {
        if (choice == null) {
            return null;
        }
        return switch (choice) {
            // "없습니다"를 고르면 그 자리만 지운다(생성기가 있는 질문은 생성기가 정한다)
            case NONE -> Fill.drop();
            case "not-trustee", "not-used" -> Fill.dropRow();
            case TEXT, "trustee" -> text == null ? null : Fill.text(text);
            case "consent", "contract", "vital-interest", "legitimate-interest", "public-safety" -> Fill
                    .text(message(ANSWER + "basis." + choice));
            case "law" -> text == null ? null : Fill.text(message(ANSWER + "basis." + choice, text));
            // AI 학습 활용(entrustment·third-party), 운영 위탁(agency), 혼자 운영(solo·team)은 템플릿이나 생성기가 답을 보고 문장을 고른다
            default -> null;
        };
    }

    private String message(String key, Object... arguments) {
        return messages.getMessage(key, arguments, KaslLocales.ADMIN_LOCALE);
    }

    private static @Nullable String stringOf(@Nullable Object value) {
        return value instanceof String text ? text : null;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    /** 줄바꿈과 겹친 공백을 하나로 모은다(처리방침의 한 문단·한 칸에 들어간다). 비었으면 {@code null}. */
    private static @Nullable String singleLine(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String line = SPACES.matcher(value)
                .replaceAll(" ")
                .strip();
        return line.isEmpty() ? null : line;
    }

    /**
     * 저장 형식: 질문 이름 → {@code {fields: {칸: 값}, reason, rev, catalog, savedAt}}. 빈 칸은 적지 않는다. {@code fields}가 없는 항목은 답하지
     * 않은 것으로 읽는다.
     */
    private static final class AnswersType implements SettingType<Map<String, Stored>> {

        @Override
        public Object toJson(Map<String, Stored> value) {
            Map<String, Object> json = new TreeMap<>();
            for (Map.Entry<String, Stored> entry : value.entrySet()) {
                PolicyAnswer answer = entry.getValue()
                        .answer();
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("fields", new TreeMap<>(answer.fields()));
                putIfPresent(item, REASON, answer.reason());
                item.put("rev", entry.getValue()
                        .rev());
                item.put("catalog", entry.getValue()
                        .catalog());
                Instant savedAt = entry.getValue()
                        .savedAt();
                putIfPresent(item, "savedAt", savedAt == null ? null : savedAt.toString());
                json.put(entry.getKey(), item);
            }
            return json;
        }

        @Override
        public Map<String, Stored> fromJson(Object json) {
            if (!(json instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("처리방침 답은 JSON 객체여야 합니다");
            }
            Map<String, Stored> answers = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?> item)) {
                    throw new IllegalArgumentException("처리방침 답의 항목은 JSON 객체여야 합니다");
                }
                if (!(item.get("fields") instanceof Map<?, ?> stored)) {
                    continue;
                }
                Map<String, Object> fields = new LinkedHashMap<>();
                stored.forEach((name, value) -> {
                    if (value != null) {
                        fields.put(String.valueOf(name), value);
                    }
                });
                PolicyAnswer answer = new PolicyAnswer(fields, string(item.get(REASON)));
                answers.put(String.valueOf(entry.getKey()),
                        new Stored(answer, number(item.get("rev")), number(item.get("catalog")),
                                instant(item.get("savedAt"))));
            }
            return Map.copyOf(answers);
        }

        private static void putIfPresent(Map<String, Object> item, String name, @Nullable String value) {
            if (value != null) {
                item.put(name, value);
            }
        }

        private static @Nullable String string(@Nullable Object value) {
            return value == null ? null : String.valueOf(value);
        }

        private static @Nullable Instant instant(@Nullable Object value) {
            return value instanceof String text ? Instant.parse(text) : null;
        }

        private static int number(@Nullable Object value) {
            return value instanceof Number number ? number.intValue() : 1;
        }
    }
}
