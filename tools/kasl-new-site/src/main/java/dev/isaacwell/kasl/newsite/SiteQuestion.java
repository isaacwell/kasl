package dev.isaacwell.kasl.newsite;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 새 사이트의 질문 하나({@link SiteQuestions#all}). 값만 있어 화면으로 보내기 쉽다.
 *
 * <p>
 * 명령줄과 웹 생성기가 같은 질문을 쓴다. 그래서 명령줄에만 맞는 말(Enter, 답변 파일, {@code --yes}, "이 PC")은 여기에 넣지 않고 명령줄 출력({@link QuestionText})이
 * 붙인다. {@link SiteQuestions#all}·{@link SiteQuestions#asked}가 주는 질문의 글은 다른 질문을 제목으로, 선택지를 {@link Choice#label}로 가리킨다.
 * 화면이 번호나 선택지의 값을 보이지 않아도 된다(명령줄은 번호와 값으로 바꿔 보인다, {@link QuestionReferences}).
 *
 * @param name
 *            답 이름({@code --set}과 답변 파일의 이름)
 * @param label
 *            묶음과 번호(예: {@code 운영 주체의 법적 성격 4/7}). 묶음에 들지 않은 질문은 null
 * @param title
 *            제목. 앞의 답에 따라 바뀌면 {@link #titleRules}에도 있다
 * @param hint
 *            질문 바로 아래(또는 옆)에 늘 보이는 짧은 글. 무엇을 묻는지의 한 줄 설명이나 범위와 권장값이다. 없으면 null
 * @param notice
 *            답하기 전에 알아야 하는 안내(예: 지원하지 않는 운영 주체와 그 까닭). 접지 않고 보인다. 없으면 null
 * @param sections
 *            묻는 이유와 판단 기준 등의 설명. 보일 순서대로다
 * @param input
 *            답의 형식과 선택지
 * @param defaultAnswer
 *            기본 답(권장값이나 제안하는 글). {@code {이름}}은 그 질문의 답으로 바꾸고 {@link #defaultRule}에도 맞아야 하므로 바로 쓰지 않고
 *            {@link #defaultValue}로 읽는다. 없으면 null
 * @param defaultRule
 *            기본 답이 맞는 조건. 늘 맞으면 null
 * @param reasonExamples
 *            이유를 적는 질문에 보일 예시. 미리 채우지 않는다: 사람이 고르거나 적는다. 없으면 빈 목록
 * @param required
 *            물었을 때 사람이 꼭 답해야 하는가. 기본 답이 있어도 참일 수 있다: 보관 기간과 그 이유는 제안을 사람이 보고 정해야 설정 파일과 처리방침에 들어간다. 거짓이면 답하지 않아도 기본 답을
 *            쓴다
 * @param secret
 *            짐작하기 어려워야 하는 값인가(관리자 주소, 첫 관리자 아이디). 답하지 않으면 무작위로 만든다({@link SiteInit#randomAdminPath},
 *            {@link SiteInit#randomAdminUsername})
 * @param skipRule
 *            앞의 답에 따라 묻지 않는 규칙. 늘 묻는 질문은 null
 * @param titleRules
 *            앞의 답에 따라 제목을 바꾸는 규칙
 * @param document
 *            질문에 나오는 말을 자세히 설명하는 KASL 문서의 위치. 없으면 null
 */
public record SiteQuestion(String name, @Nullable String label, String title, @Nullable String hint,
        @Nullable Section notice, List<Section> sections, Input input, @Nullable String defaultAnswer,
        @Nullable DefaultRule defaultRule, List<ReasonExample> reasonExamples, boolean required, boolean secret,
        @Nullable SkipRule skipRule, List<TitleRule> titleRules, @Nullable Document document) {

    private static final Pattern REFERENCE = Pattern.compile("\\{([a-z_]+)}");

    /** 목록을 고칠 수 없게 복사한다. */
    public SiteQuestion {
        sections = List.copyOf(sections);
        reasonExamples = List.copyOf(reasonExamples);
        titleRules = List.copyOf(titleRules);
    }

    /**
     * 앞의 답을 넣은 기본 답. 기본 답이 없거나, 앞의 답이 {@link #defaultRule}에 맞지 않거나, 기본 답을 만들 앞의 답이 아직 없으면 null.
     *
     * @param answers
     *            지금까지의 답(이름 → 값)
     */
    public @Nullable String defaultValue(Map<String, String> answers) {
        if (defaultAnswer == null) {
            return null;
        }
        if (defaultRule != null && !defaultRule.answer()
                .equals(answers.get(defaultRule.question()))) {
            return null;
        }
        Matcher references = REFERENCE.matcher(defaultAnswer);
        StringBuilder value = new StringBuilder();
        while (references.find()) {
            String answer = answers.get(references.group(1));
            if (answer == null) {
                return null;
            }
            references.appendReplacement(value, Matcher.quoteReplacement(answer));
        }
        return references.appendTail(value)
                .toString();
    }

    /** 앞의 답에 맞는 제목으로 바꾼 질문. */
    SiteQuestion titled(Map<String, String> answers) {
        for (TitleRule rule : titleRules) {
            if (rule.answer()
                    .equals(answers.get(rule.question()))) {
                return new SiteQuestion(name, label, rule.title(), hint, notice, sections, input, defaultAnswer,
                        defaultRule, reasonExamples, required, secret, skipRule, titleRules, document);
            }
        }
        return this;
    }

    /** 고른 기간(개월)에 맞는 이유의 예시만 남긴 질문. */
    SiteQuestion withReasonsFor(int months) {
        List<ReasonExample> fitting = reasonExamples.stream()
                .filter(example -> example.months() <= months)
                .toList();
        return new SiteQuestion(name, label, title, hint, notice, sections, input, defaultAnswer, defaultRule, fitting,
                required, secret, skipRule, titleRules, document);
    }

    /** 다른 질문과 선택지를 가리킬 수 있는 글을 모두 바꾼 질문. 제목·선택지의 이름은 가리켜지는 쪽이라 바꾸지 않는다. */
    SiteQuestion mapTexts(UnaryOperator<String> edit) {
        return new SiteQuestion(name, label, title, hint == null ? null : edit.apply(hint),
                notice == null ? null : notice.mapTexts(edit), sections.stream()
                        .map(section -> section.mapTexts(edit))
                        .toList(),
                mapInput(edit), defaultAnswer, defaultRule, reasonExamples, required, secret,
                skipRule == null ? null : skipRule.mapTexts(edit), titleRules, document);
    }

    private Input mapInput(UnaryOperator<String> edit) {
        return switch (input) {
            case Input.Text text -> new Input.Text(edit.apply(text.format()), text.maxLength());
            case Input.Amount amount ->
                new Input.Amount(amount.min(), amount.max(), amount.unit(), mapChoices(amount.choices(), edit));
            case Input.Choose choose -> new Input.Choose(mapChoices(choose.choices(), edit), choose.multiple());
        };
    }

    private static List<Choice> mapChoices(List<Choice> choices, UnaryOperator<String> edit) {
        return choices.stream()
                .map(choice -> new Choice(choice.value(), choice.label(),
                        choice.description() == null ? null : edit.apply(choice.description()), choice.exclusive()))
                .toList();
    }

    /**
     * 설명의 한 절.
     *
     * @param kind
     *            절의 쓰임
     * @param heading
     *            절의 제목(예: {@code 왜 묻나요?}). 없으면 null
     * @param paragraphs
     *            절의 글
     */
    public record Section(Kind kind, @Nullable String heading, List<Paragraph> paragraphs) {

        /** 묻는 이유의 제목. */
        static final String WHY = "왜 묻나요?";

        private static final List<String> EFFECTS = List.of("이 답변으로 변경되는 것", "개발에 미치는 것", "나중에 변경할 수 있습니다");

        /** 절의 쓰임. 화면이 이유를 먼저 보이고 나머지를 접는 데 쓴다. */
        public enum Kind {
            /** 묻는 이유. */
            WHY,
            /** 무엇을 묻는지와 고르는 기준. */
            GUIDE,
            /** 이 답으로 바뀌는 것과 나중에 바꾸는 방법. */
            EFFECT
        }

        /** 목록을 고칠 수 없게 복사한다. */
        public Section {
            paragraphs = List.copyOf(paragraphs);
        }

        /**
         * 코드에 적은 설명을 절로 나눈다. {@code # 제목}이 절을 시작한다({@code #}만 있으면 제목 없는 절). {@code - }가 새 문단을 시작하고 그 앞의 빈칸 둘이 깊이 하나다.
         * 다른 줄은 앞 문단을 잇는다.
         */
        static List<Section> parse(String text) {
            List<Section> sections = new ArrayList<>();
            String heading = null;
            List<Paragraph> paragraphs = new ArrayList<>();
            for (String line : text.lines()
                    .toList()) {
                if (line.startsWith("#")) {
                    add(sections, heading, paragraphs);
                    heading = line.length() > 2 ? line.substring(2) : null;
                    paragraphs = new ArrayList<>();
                    continue;
                }
                String body = line.strip();
                if (body.startsWith("- ")) {
                    paragraphs.add(new Paragraph(line.indexOf('-') / 2, body.substring(2)));
                } else if (paragraphs.isEmpty()) {
                    paragraphs.add(new Paragraph(0, body));
                } else {
                    Paragraph last = paragraphs.removeLast();
                    paragraphs.add(new Paragraph(last.depth(), last.text() + " " + body));
                }
            }
            add(sections, heading, paragraphs);
            return sections;
        }

        Section mapTexts(UnaryOperator<String> edit) {
            return new Section(kind, heading == null ? null : edit.apply(heading), paragraphs.stream()
                    .map(paragraph -> new Paragraph(paragraph.depth(), edit.apply(paragraph.text())))
                    .toList());
        }

        private static void add(List<Section> sections, @Nullable String heading, List<Paragraph> paragraphs) {
            if (paragraphs.isEmpty()) {
                return;
            }
            Kind kind = Kind.GUIDE;
            if (heading != null) {
                kind = WHY.equals(heading) ? Kind.WHY : EFFECTS.contains(heading) ? Kind.EFFECT : Kind.GUIDE;
            }
            sections.add(new Section(kind, heading, paragraphs));
        }
    }

    /**
     * 설명의 한 문단. 줄 바꿈이 없다.
     *
     * @param depth
     *            목록의 깊이. 0이면 목록이 아닌 글이다
     * @param text
     *            글. 목록의 번호({@code ①}, {@code 1.}, {@code 가.})도 들어 있다
     */
    public record Paragraph(int depth, String text) {
    }

    /** 답의 형식. */
    public sealed interface Input {

        /** 고를 수 있는 값. 선택지가 없으면 빈 목록. */
        List<Choice> choices();

        /** 값의 가장 긴 길이(글자). */
        int maxLength();

        /**
         * 한 줄의 글을 적는다.
         *
         * @param format
         *            받는 형식을 사람에게 알리는 글
         * @param maxLength
         *            가장 긴 길이(글자)
         */
        record Text(String format, int maxLength) implements Input {

            @Override
            public List<Choice> choices() {
                return List.of();
            }
        }

        /**
         * 정수를 적는다.
         *
         * @param unit
         *            숫자 바로 뒤에 붙일 수 있는 단위(년, 개월, 일)
         * @param choices
         *            정수 대신 고를 수 있는 값
         */
        record Amount(int min, int max, String unit, List<Choice> choices) implements Input {

            /** 목록을 고칠 수 없게 복사한다. */
            public Amount {
                choices = List.copyOf(choices);
            }

            @Override
            public int maxLength() {
                int longest = String.valueOf(max)
                        .length();
                for (Choice choice : choices) {
                    longest = Math.max(longest, choice.value()
                            .length());
                }
                return longest;
            }
        }

        /**
         * 선택지에서 고른다.
         *
         * @param multiple
         *            여럿을 고를 수 있는가. 여럿이면 값을 쉼표로 이어 답 하나로 만든다({@code goods,service})
         */
        record Choose(List<Choice> choices, boolean multiple) implements Input {

            /** 목록을 고칠 수 없게 복사한다. */
            public Choose {
                choices = List.copyOf(choices);
            }

            @Override
            public int maxLength() {
                int longest = 0;
                int all = -1;
                for (Choice choice : choices) {
                    int length = choice.value()
                            .length();
                    longest = Math.max(longest, length);
                    all += length + 1;
                }
                return multiple ? all : longest;
            }
        }
    }

    /**
     * 선택지 하나.
     *
     * @param value
     *            답으로 보내는 값
     * @param label
     *            사람이 읽는 이름
     * @param description
     *            선택지만의 긴 설명. 없으면 null
     * @param exclusive
     *            여럿을 고르는 질문에서 다른 선택지와 함께 고를 수 없는가(해당 없음)
     */
    public record Choice(String value, String label, @Nullable String description, boolean exclusive) {

        Choice(String value, String label) {
            this(value, label, null, false);
        }

        Choice(String value, String label, @Nullable String description) {
            this(value, label, description, false);
        }
    }

    /**
     * 앞의 답에 따라 묻지 않는 규칙: {@code question}의 답이 {@code answer}면 묻지 않는다.
     *
     * @param question
     *            보는 질문의 이름. 답이 없으면 그 질문의 기본 답으로 본다
     * @param answer
     *            묻지 않게 하는 답
     * @param value
     *            묻지 않을 때 정해지는 값. null이면 이 이름의 값을 받지 않는다
     * @param condition
     *            규칙을 사람에게 알리는 글(예: {@code 권장 인프라를 쓰면 묻지 않고 60일입니다}). 없으면 null
     * @param notice
     *            묻지 않고 넘어갈 때 그 까닭을 알리는 글. 알릴 것이 없으면 null
     */
    public record SkipRule(String question, String answer, @Nullable String value, @Nullable String condition,
            @Nullable String notice) {

        SkipRule mapTexts(UnaryOperator<String> edit) {
            return new SkipRule(question, answer, value, condition == null ? null : edit.apply(condition),
                    notice == null ? null : edit.apply(notice));
        }
    }

    /**
     * 기본 답이 맞는 조건: {@code question}의 답이 {@code answer}일 때만 기본 답을 준다. 다른 답에는 사실과 다른 글이 되는 제안에 쓴다.
     *
     * @param question
     *            보는 질문의 이름
     * @param answer
     *            기본 답을 주는 답
     */
    public record DefaultRule(String question, String answer) {
    }

    /**
     * 보관 기간을 그렇게 정한 이유의 예시. 처리방침에 그대로 실릴 수 있는 문장이다.
     *
     * @param months
     *            이 이유가 맞는 가장 짧은 기간(개월). 고른 기간이 이보다 짧으면 보이지 않는다
     * @param basis
     *            근거 조문
     * @param reason
     *            이유 문장. 그대로 답으로 쓸 수 있다
     */
    public record ReasonExample(int months, String basis, String reason) {
    }

    /**
     * KASL 문서의 위치.
     *
     * @param path
     *            KASL 저장소에서의 경로(예: {@code docs/environment/README.md})
     * @param heading
     *            그 문서의 제목 글자. 제목으로 가는 주소는 문서를 보이는 쪽이 만든다
     */
    public record Document(String path, String heading) {
    }

    /** 앞의 답에 따라 제목을 바꾸는 규칙: {@code question}의 답이 {@code answer}면 {@code title}이 제목이다. */
    public record TitleRule(String question, String answer, String title) {
    }

    /** 질문 만들기를 시작한다. */
    static Builder of(String name, String title, Input input) {
        return new Builder(name, title, input);
    }

    /** 정한 것만 적는 만들기. 적지 않으면 기본 답이 없어 꼭 답해야 하고, 늘 묻는 질문이다. */
    static final class Builder {

        private final String name;
        private final String title;
        private final Input input;
        private @Nullable String label;
        private @Nullable String hint;
        private @Nullable Section notice;
        private List<Section> sections = List.of();
        private @Nullable String defaultAnswer;
        private @Nullable DefaultRule defaultRule;
        private List<ReasonExample> reasonExamples = List.of();
        private boolean required = true;
        private boolean secret;
        private @Nullable SkipRule skipRule;
        private final List<TitleRule> titleRules = new ArrayList<>();
        private @Nullable Document document;

        private Builder(String name, String title, Input input) {
            this.name = name;
            this.title = title;
            this.input = input;
        }

        Builder label(String value) {
            label = value;
            return this;
        }

        Builder hint(String value) {
            hint = value;
            return this;
        }

        /** 설명. 형식은 {@link Section#parse}. */
        Builder about(String text) {
            sections = Section.parse(text);
            return this;
        }

        /** 답하기 전에 보일 안내. 형식은 {@link Section#parse}이고 절은 하나다. */
        Builder notice(String text) {
            notice = Section.parse(text)
                    .getFirst();
            return this;
        }

        /** 답하지 않으면 쓰는 기본 답. */
        Builder defaultAnswer(String value) {
            defaultAnswer = value;
            required = false;
            return this;
        }

        /** 사람이 보고 정해야 하는 제안. 답하지 않으면 빠진 답이다. */
        Builder proposal(String value) {
            defaultAnswer = value;
            return this;
        }

        /** {@code question}의 답이 {@code answer}일 때만 내는 제안. */
        Builder proposalWhen(String question, String answer, String value) {
            defaultRule = new DefaultRule(question, answer);
            return proposal(value);
        }

        Builder reasonExamples(List<ReasonExample> examples) {
            reasonExamples = examples;
            return this;
        }

        Builder document(String path, String heading) {
            document = new Document(path, heading);
            return this;
        }

        /** 답하지 않으면 무작위로 만드는 값. */
        Builder secret() {
            secret = true;
            required = false;
            return this;
        }

        Builder skip(SkipRule rule) {
            skipRule = rule;
            return this;
        }

        Builder titleWhen(String question, String answer, String value) {
            titleRules.add(new TitleRule(question, answer, value));
            return this;
        }

        SiteQuestion build() {
            return new SiteQuestion(name, label, title, hint, notice, sections, input, defaultAnswer, defaultRule,
                    reasonExamples, required, secret, skipRule, titleRules, document);
        }
    }
}
