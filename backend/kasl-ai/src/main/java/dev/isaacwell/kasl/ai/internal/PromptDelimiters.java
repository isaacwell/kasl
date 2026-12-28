package dev.isaacwell.kasl.ai.internal;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 프롬프트에서 자료를 싸는 구분 태그({@code <input>}, {@code <question>}, {@code <tool-events>}, {@code <tool-result>})의 도우미.
 *
 * <p>
 * 자료(사용자가 쓴 글, 도구 결과)가 구분 태그를 지어 넣어 구분을 끝내거나 새 구분을 열어 지시처럼 이어 쓰지 못하게, 태그의 여는 꺾쇠를 HTML 엔티티(lt)로 바꿔 쓴다. 작업(게이트웨이)과
 * 대화(챗봇)가 같은 규칙을 쓰도록 한 곳에 둔다.
 *
 * <p>
 * 모델은 글자를 너그럽게 읽으므로 비교하는 쪽도 너그럽다:
 * <ul>
 * <li>네 이름의 <b>여는 태그와 닫는 태그</b>를 모두 바꾼다. 어느 태그로 싼 자료든 같다({@code <question>} 안의 {@code <tool-result>}도 바뀐다).
 * <li>대소문자를 가리지 않는다.
 * <li>꺾쇠·빗금·이름 사이의 빈칸은 유니코드 빈칸(줄바꿈, U+00A0, U+3000 등)까지 본다.
 * <li>글자 사이에 낀 폭 없는 문자와 글의 방향을 바꾸는 문자(U+00AD, U+180E, U+200B~200F, U+202A~202E, U+2060~2064, U+2066~2069, U+FEFF)는 없는
 * 것으로 보고 비교한다.
 * <li>전각 형태({@code ＜／ｑｕｅｓｔｉｏｎ＞}의 꺾쇠·빗금·글자·줄표)과 닮은 기호(작은 꺾쇠 U+FE64, 나눗셈 빗금 U+2215, 분수 빗금 U+2044, 줄표 U+2010·U+2011)도 같은
 * 글자로 본다.
 * </ul>
 * 원문은 지우지 않는다: 꺾쇠 한 글자만 HTML 엔티티(lt)로 바뀌고 나머지(사이에 낀 글자 포함)는 그대로 남는다. 태그 이름 뒤는 보지 않는다({@code </input-other},
 * {@code <inputs>}도 바뀐다: 넓게 막는 쪽이 안전하고, 바뀐 글도 사람과 모델이 같은 뜻으로 읽는다).
 */
final class PromptDelimiters {

    /** 자료를 싸는 데 쓰는 태그의 이름 전부. 새 구분 태그를 쓰면 여기에 더한다. */
    static final List<String> TAGS = List.of("input", "question", "tool-events", "tool-result");

    /** 없는 것으로 보고 비교하는 글자: 폭 없는 문자와 글의 방향을 바꾸는 문자. */
    private static final String IGNORED = "[\\u00AD\\u180E\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\u2066-\\u2069\\uFEFF]";

    /** 꺾쇠·빗금·이름 사이에 올 수 있는 것: 유니코드 빈칸과 없는 것으로 보는 글자. */
    private static final String GAP = "(?:\\s|" + IGNORED + ")*";

    private static final String LESS_THAN = "[<\\uFF1C\\uFE64]";

    private static final String SLASH = "[/\\uFF0F\\u2215\\u2044]";

    private static final String HYPHEN = "[-\\uFF0D\\u2010\\u2011]";

    private static final Pattern TAG = Pattern.compile(
            LESS_THAN + "(?=" + GAP + "(?:" + SLASH + GAP + ")?(?:" + names() + "))",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private PromptDelimiters() {
    }

    /**
     * 글 안의 구분 태그(네 이름의 여는 태그와 닫는 태그, 위의 변형 포함)의 여는 꺾쇠를 HTML 엔티티(lt)로 바꾼다.
     *
     * @param text
     *            자료
     */
    static String neutralize(String text) {
        return TAG.matcher(text)
                .replaceAll("&lt;");
    }

    private static String names() {
        StringBuilder alternatives = new StringBuilder();
        for (String tag : TAGS) {
            if (!alternatives.isEmpty()) {
                alternatives.append('|');
            }
            for (int index = 0; index < tag.length(); index++) {
                char letter = tag.charAt(index);
                if (index > 0) {
                    alternatives.append(IGNORED)
                            .append('*');
                }
                alternatives.append(letter == '-' ? HYPHEN : letter(letter));
            }
        }
        return alternatives.toString();
    }

    /** 영문 한 글자와 그 전각 형태(대문자·소문자). 반각의 대소문자는 정규식의 선택 사항이 맡는다. */
    private static String letter(char letter) {
        if (letter < 'a' || letter > 'z') {
            throw new IllegalStateException("구분 태그의 이름은 영문 소문자와 줄표로 적으세요: " + letter);
        }
        int offset = letter - 'a';
        return String.format(Locale.ROOT, "[%c\\u%04X\\u%04X]", letter, 0xFF41 + offset, 0xFF21 + offset);
    }
}
