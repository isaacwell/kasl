package dev.isaacwell.kasl.newsite;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

/**
 * 새 사이트의 질문 하나({@link SiteQuestions#all}). 값만 있어 화면으로 보내기 쉽다.
 *
 * <p>
 * 명령줄과 웹 생성기가 같은 질문을 쓴다. 그래서 명령줄에만 맞는 말(Enter, 답변 파일, {@code --yes}, "이 PC")은 여기에 넣지 않고 명령줄 출력({@link QuestionText})이
 * 붙인다. 설명은 다른 질문을 {@link #label}의 번호("질문 4", "질문 1/4")로, 선택지를 값("yes면")으로 가리킨다. 그래서 화면에는 번호와 선택지의 값도 함께 보인다.
 *
 * @param name
 *            답 이름({@code --set}과 답변 파일의 이름)
 * @param label
 *            묶음과 번호(예: {@code 기관의 법적 성격 4/7}). 묶음에 들지 않은 질문은 null
 * @param title
 *            제목. 앞의 답에 따라 바뀌면 {@link #titleRules}에도 있다
 * @param hint
 *            제목 옆에 붙이는 짧은 글(예: 범위와 권장값). 없으면 null
 * @param sections
 *            묻는 이유와 판단 기준 등의 설명. 보일 순서대로다
 * @param input
 *            답의 형식과 선택지
 * @param defaultAnswer
 *            기본 답(권장값이나 제안하는 글). {@code {이름}}은 그 질문의 답으로 바꾼다({@link #defaultValue}). 없으면 null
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
 */
public record SiteQuestion(String name, @Nullable String label, String title, @Nullable String hint,
        List<Section> sections, Input input, @Nullable String defaultAnswer, boolean required, boolean secret,
        @Nullable SkipRule skipRule, List<TitleRule> titleRules) {

    private static final Pattern REFERENCE = Pattern.compile("\\{([a-z_]+)}");

    /** 목록을 고칠 수 없게 복사한다. */
    public SiteQuestion {
        sections = List.copyOf(sections);
        titleRules = List.copyOf(titleRules);
    }

    /**
     * 앞의 답을 넣은 기본 답. 기본 답이 없거나, 기본 답을 만들 앞의 답이 아직 없으면 null.
     *
     * @param answers
     *            지금까지의 답(이름 → 값)
     */
    public @Nullable String defaultValue(Map<String, String> answers) {
        if (defaultAnswer == null) {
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
                return new SiteQuestion(name, label, rule.title(), hint, sections, input, defaultAnswer, required,
                        secret, skipRule, titleRules);
            }
        }
        return this;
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

        private static final List<String> EFFECTS = List.of("이 답으로 바뀌는 것", "개발에 미치는 것", "나중에 바꿀 수 있습니다");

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
         *            단위(해, 달, 날)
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
     *            규칙을 사람에게 알리는 글(예: {@code 질문 4가 no면 묻지 않고 no입니다}). 없으면 null
     * @param notice
     *            묻지 않고 넘어갈 때 그 까닭을 알리는 글. 알릴 것이 없으면 null
     */
    public record SkipRule(String question, String answer, @Nullable String value, @Nullable String condition,
            @Nullable String notice) {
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
        private List<Section> sections = List.of();
        private @Nullable String defaultAnswer;
        private boolean required = true;
        private boolean secret;
        private @Nullable SkipRule skipRule;
        private final List<TitleRule> titleRules = new ArrayList<>();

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
            return new SiteQuestion(name, label, title, hint, sections, input, defaultAnswer, required, secret,
                    skipRule, titleRules);
        }
    }
}
