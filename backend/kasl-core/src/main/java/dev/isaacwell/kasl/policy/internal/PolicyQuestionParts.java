package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Definition;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * 질문 정의를 만드는 도우미: 칸 종류마다의 칸과 문서마다의 질문을 만든다. 질문 목록은 문서 종류·호 범위별 파일({@link PrivacyPolicyQuestions},
 * {@link InternalPlanQuestionsA}, {@link InternalPlanQuestionsB}, {@link ChildPrivacyQuestions},
 * {@link TermsQuestions})에 나눠 두고 {@link PolicyQuestions#QUESTIONS}가 차례로 잇는다. 이 클래스는 {@link PolicyQuestions}의 정적 값에 기대지
 * 않는다(목록 파일이 먼저 초기화돼도 비지 않게).
 */
public final class PolicyQuestionParts {

    /** 선택지: 없음(두지 않음, 하지 않음). */
    public static final String NONE = "none";

    /** 선택지: 그 밖에(직접 입력). 고르면 {@code <칸>-other} 글 칸이 함께 나타난다. */
    static final String OTHER = "other";

    /** "그 밖에"에 적은 글의 칸 이름 접미어. */
    static final String OTHER_SUFFIX = "-other";

    /** 표의 행이 있는 답의 선택지와 칸 이름. */
    static final String ROWS = "rows";

    /** 선택지 하나를 고르는 칸의 이름. */
    public static final String CHOICE = "choice";

    /** 글 상자의 칸 이름. */
    static final String TEXT = "text";

    /** 한 줄 글 칸의 최대 길이. */
    static final int MAX_LINE = 200;

    /** 긴 글 칸(글 상자)의 최대 길이. */
    static final int MAX_TEXT = 1000;

    public static final String PRIVACY = "privacy.";

    public static final String CHILD = "child.";

    public static final String PLAN = "plan.";

    public static final String TERMS = "terms.";

    /** 칸 종류. */
    public static final String KIND_TEXT = "text";

    /** 되풀이 목록의 칸에 적는 다른 사이트의 주소({@code https}만). */
    static final String KIND_URL = "url";

    /** 되풀이 목록의 칸에서 고르는 수탁자. 선택지는 수탁자 질문의 답과 시스템이 아는 수탁자다({@link PolicyTrustees}). */
    static final String KIND_TRUSTEE = "trustee";

    static final String KIND_CHOICE = "choice";

    public static final String KIND_CHECKS = "checks";

    static final String KIND_SELECT = "select";

    /** 0 이상의 정수. 값은 숫자로만 된 글로 보관한다. */
    static final String KIND_NUMBER = "number";

    public static final String KIND_ROWS = "rows";

    /**
     * 처리 근거의 선택지(「개인정보 보호법」 제15조 ① 1~7호 가운데 공공기관만의 3호를 뺀 것). 5호·7호는 급박하거나 긴급한 경우에만 인정되는 근거라 화면이 안내하고, 법의 빈틈인 질문이라 사유를 꼭
     * 받는다. 법령 이름을 적는 선택지는 {@code text} 칸이 함께 나타난다.
     */
    static final List<Option> BASIS = List.of(new Option("consent", false), new Option("law", true),
            new Option("contract", false), new Option("vital-interest", false),
            new Option("legitimate-interest", false), new Option("public-safety", false));

    static final List<Option> NONE_OR_TEXT = List.of(new Option(NONE, false), new Option(TEXT, true));

    private PolicyQuestionParts() {
    }

    /**
     * 생성기가 없는 질문의 선택지: 고르면 글 칸이 나타나는지.
     *
     * @param id
     *            선택지 이름
     * @param needsText
     *            고르면 글 칸이 나타나는지
     */
    record Option(String id, boolean needsText) {
    }

    // ---- 칸 ----

    /** 한 줄 글(200자). */
    static Field text(String id) {
        return new Field(id, KIND_TEXT, List.of(), true, null, MAX_LINE, List.of());
    }

    /** 길이를 따로 정한 한 줄 글. 문장이 들어가는 칸에 쓴다. */
    static Field text(String id, int max) {
        return new Field(id, KIND_TEXT, List.of(), true, null, max, List.of());
    }

    /** 다른 사이트의 페이지 주소(200자). 처리방침에 링크로 들어간다. */
    static Field url(String id) {
        return new Field(id, KIND_URL, List.of(), true, null, MAX_LINE, List.of());
    }

    /** 위탁 항목의 수탁자 가운데 하나. 값은 업체 이름이다. */
    static Field trustee(String id) {
        return new Field(id, KIND_TRUSTEE, List.of(), true, null, MAX_LINE, List.of());
    }

    /** 긴 글(1,000자). 여러 칸으로 나누지 않은 글 상자만 쓴다. */
    static Field longText(String id) {
        return new Field(id, KIND_TEXT, List.of(), true, null, MAX_TEXT, List.of());
    }

    /** 정수({@code max}까지). 가장 작은 수는 {@link TermsQuestions#minimum}이 정한다. */
    static Field number(String id, int max) {
        return new Field(id, KIND_NUMBER, List.of(), true, null, max, List.of());
    }

    /** 하나만 고르는 라디오. */
    static Field choice(String id, String... options) {
        return new Field(id, KIND_CHOICE, List.of(options), true, null, 0, List.of());
    }

    /** 여러 개 고르는 체크박스(하나 이상). */
    static Field checks(String id, String... options) {
        return new Field(id, KIND_CHECKS, List.of(options), true, null, 0, List.of());
    }

    /** 선택 상자(달, 주기처럼 이름만으로 뜻이 분명한 것). 어떤 경우에 고르는지 설명이 필요하면 {@code choice}를 쓴다. */
    static Field select(String id, String... options) {
        return new Field(id, KIND_SELECT, List.of(options), true, null, 0, List.of());
    }

    /**
     * 되풀이 목록(한 행 이상). 칸은 {@code text}·{@code url}·{@code trustee}·{@code choice}·{@code select}만 쓰고, 보이는
     * 조건({@code when})은 같은 행의 칸을 본다.
     */
    static Field rows(String id, Field... columns) {
        return new Field(id, KIND_ROWS, List.of(), true, null, 0, List.of(columns));
    }

    /** 생성기가 없는 선택 질문: 선택지와, 글이 필요한 선택지를 고르면 나타나는 글 칸. */
    static List<Field> legacyChoice(List<Option> options) {
        List<Field> fields = new ArrayList<>();
        fields.add(choice(CHOICE, options.stream()
                .map(Option::id)
                .toArray(String[]::new)));
        String[] withText = options.stream()
                .filter(Option::needsText)
                .map(Option::id)
                .toArray(String[]::new);
        if (withText.length > 0) {
            fields.add(longText(TEXT).when(CHOICE, withText));
        }
        return List.copyOf(fields);
    }

    /** 생성기가 없는 글 질문: 글 상자 하나. */
    static List<Field> legacyText() {
        return List.of(longText(TEXT));
    }

    /** 수탁자: "수탁자 없음"이나 이름·업무의 행. 아동용 안내의 수탁자는 이름 없이 맡긴 일만 적어도 된다(작성지침 142쪽 예시). */
    static List<Field> trusteeRows(boolean nameRequired) {
        Field name = text("name");
        return List.of(choice(CHOICE, NONE, ROWS),
                rows(ROWS, nameRequired ? name : name.optional(), text("task")).when(CHOICE, ROWS));
    }

    // ---- 질문 ----

    static Definition privacy(String id, boolean lawGap, List<Field> fields, String... keys) {
        return new Definition(id, 1, lawGap, fields, Map.of(PolicyKind.PRIVACY_POLICY, Stream.of(keys)
                .map(key -> PRIVACY + key)
                .toList()), null, List.of(), 1, null);
    }

    static Definition shared(String id, boolean lawGap, List<Field> fields, Map<PolicyKind, List<String>> keys) {
        return new Definition(id, 1, lawGap, fields, new EnumMap<>(keys), null, List.of(), 1, null);
    }

    static Definition plan(String id, List<Field> fields, String... keys) {
        return new Definition(id, 1, false, fields, Map.of(PolicyKind.INTERNAL_PLAN, List.of(keys)), null,
                List.of(), 1, null);
    }

    static Definition terms(String id, List<Field> fields, String... keys) {
        return new Definition(id, 1, false, fields, Map.of(PolicyKind.TERMS, List.of(keys)), null, List.of(),
                1, null);
    }

    /** 아동용 안내의 질문. 처리방침의 질문에서 미리 채우는 파생 질문이면 {@code from}이 있다. */
    static Definition child(String id, List<Field> fields, @Nullable String from, String... keys) {
        return new Definition(id, 1, false, fields, Map.of(PolicyKind.CHILD_PRIVACY, List.of(keys)), from,
                List.of(), 1, null);
    }
}
