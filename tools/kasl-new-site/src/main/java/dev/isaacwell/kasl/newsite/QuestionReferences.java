package dev.isaacwell.kasl.newsite;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.newsite.SiteQuestion.Choice;

/**
 * 질문의 글에서 다른 질문이나 선택지를 가리키는 자리 표시를 읽는 사람이 보는 이름으로 바꾼다.
 *
 * <p>
 * 글을 쓰는 곳({@link LegalQuestionTexts}, {@link SiteQuestions})에서는 {@code {question:이름}}으로 질문을, {@code {choice:값}}으로 그 질문의
 * 선택지를, {@code {choice:이름:값}}으로 다른 질문의 선택지를 가리킨다. 명령줄에서는 번호와 값을 입력하고 웹 화면에서는 선택지의 이름만 보이므로, 값이나 번호를 글에 그대로 적으면 한쪽에서 무엇을
 * 가리키는지 알 수 없다. 없는 질문이나 값을 가리키면 {@link IllegalStateException}이라 질문 목록을 읽을 때 바로 드러난다.
 *
 * <p>
 * 바꾼 이름의 끝 글자가 저마다 달라 뒤에 붙는 조사가 갈릴 수 있다. 그래서 글에서는 {@code {question:…}에서}, {@code {choice:…}라고 답하면}처럼 어느 것에나 맞는 말을 붙인다.
 */
enum QuestionReferences {

    /** 명령줄에서 물을 때: 화면에 보이는 번호({@code 질문 4})와 입력하는 값({@code yes}). */
    PROMPT {
        @Override
        String question(SiteQuestion question) {
            String label = question.label();
            if (label == null) {
                return question.name();
            }
            Matcher numbered = LEGAL_NUMBER.matcher(label);
            return numbered.matches() ? "질문 " + numbered.group(1) : "질문 [" + label + "]";
        }

        @Override
        String choice(Choice choice) {
            return choice.value();
        }
    },

    /** 명령줄의 오류: {@code --set}과 답변 파일에 적는 이름과 값. */
    SETTING {
        @Override
        String question(SiteQuestion question) {
            return question.name();
        }

        @Override
        String choice(Choice choice) {
            return choice.value();
        }
    },

    /** 웹 화면: 질문의 제목과 선택지의 이름. */
    SCREEN {
        @Override
        String question(SiteQuestion question) {
            return "\"" + question.title() + "\" 질문";
        }

        @Override
        String choice(Choice choice) {
            return "\"" + choice.label() + "\"";
        }
    };

    private static final Pattern REFERENCE = Pattern.compile("\\{(question|choice):([^{}]+)}");

    /** 번호로 부르는 질문(운영 주체의 법적 성격 일곱 질문). */
    private static final Pattern LEGAL_NUMBER = Pattern.compile("운영 주체의 법적 성격 ([1-7])/7");

    abstract String question(SiteQuestion question);

    abstract String choice(Choice choice);

    /** 질문의 모든 글에서 자리 표시를 바꾼다. */
    SiteQuestion replace(SiteQuestion question, List<SiteQuestion> questions) {
        return question.mapTexts(text -> replace(text, question.name(), questions));
    }

    /**
     * 글의 자리 표시를 바꾼다.
     *
     * @param owner
     *            글이 있는 질문의 이름. {@code {choice:값}}은 이 질문의 선택지다
     * @param questions
     *            모든 질문
     * @throws IllegalStateException
     *             없는 질문이나 값을 가리킬 때
     */
    String replace(String text, String owner, List<SiteQuestion> questions) {
        Matcher references = REFERENCE.matcher(text);
        StringBuilder replaced = new StringBuilder();
        while (references.find()) {
            String target = references.group(2);
            String value;
            if (references.group(1)
                    .equals("question")) {
                value = question(find(target, text, questions));
            } else {
                int separator = target.indexOf(':');
                SiteQuestion source = find(separator < 0 ? owner : target.substring(0, separator), text, questions);
                value = choice(find(source, target.substring(separator + 1), text));
            }
            references.appendReplacement(replaced, Matcher.quoteReplacement(value));
        }
        return references.appendTail(replaced)
                .toString();
    }

    private static SiteQuestion find(String name, String text, List<SiteQuestion> questions) {
        for (SiteQuestion question : questions) {
            if (question.name()
                    .equals(name)) {
                return question;
            }
        }
        throw new IllegalStateException("글의 자리 표시가 없는 질문을 가리킵니다: " + name + " (" + text + ")");
    }

    private static Choice find(SiteQuestion question, String value, String text) {
        for (Choice choice : question.input()
                .choices()) {
            if (choice.value()
                    .equals(value)) {
                return choice;
            }
        }
        throw new IllegalStateException(
                "글의 자리 표시가 없는 선택지를 가리킵니다: " + question.name() + "의 " + value + " (" + text + ")");
    }
}
