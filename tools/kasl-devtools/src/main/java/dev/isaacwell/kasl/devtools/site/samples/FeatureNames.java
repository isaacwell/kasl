package dev.isaacwell.kasl.devtools.site.samples;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.newsite.SiteQuestions;

/**
 * 기능 이름의 형태들. 기능 이름은 소문자와 붙임표다({@code staff-member}). 견본({@code example-post})의 이름이 코드에 나타나는 형태마다 새 이름의 같은 형태가 있다.
 *
 * @param kebab
 *            기능 이름, 문구 키·주소·폴더({@code staff-member}, {@code site.staff-member.title}, {@code /staff-members})
 * @param snake
 *            테이블과 스키마 변경 파일({@code staff_member}, {@code V4__staff_member.sql})
 * @param pascal
 *            클래스·타입({@code StaffMember}, {@code StaffMemberService})
 * @param camel
 *            변수·함수({@code staffMember}, {@code staffMemberPath})
 * @param flat
 *            자바 패키지({@code staffmember})
 * @param screaming
 *            상수({@code STAFF_MEMBER}, {@code STAFF_MEMBERS_PATH})
 */
public record FeatureNames(String kebab, String snake, String pascal, String camel, String flat, String screaming) {

    /** 기능 이름의 모양: 소문자로 시작하고, 낱말은 붙임표 하나로 잇는다. */
    static final Pattern NAME = Pattern.compile("[a-z][a-z0-9]*(-[a-z0-9]+)*");

    /** 테이블·제약 이름이 PostgreSQL의 이름 길이(63바이트) 안에 들게 한다. */
    static final int MAX_LENGTH = 40;

    /** 자바 예약어(생성기의 목록)에 더해 패키지 이름으로 쓸 수 없는 낱말: 사이트 코드가 쓰지 않는 내부 패키지 이름이다. */
    private static final Set<String> JAVA_EXTRA = Set.of("internal");

    /**
     * 생성기의 예약어 목록({@code SiteQuestions.RESERVED_WORDS})에서 YAML만의 낱말. 기능 이름은 YAML 값으로 쓰이지 않으므로 자바 예약어로 보지 않는다.
     */
    private static final Set<String> YAML_ONLY = Set.of("yes", "no", "on", "off");

    /** 자바스크립트·타입스크립트의 예약어와 전역 값(변수·함수 이름으로 쓸 수 없거나 가린다). 카멜 형태와 글자 그대로 비교한다. */
    static final Set<String> JS_RESERVED = Set.of("arguments", "await", "break", "case", "catch", "class", "const",
            "continue", "debugger", "default", "delete", "do", "else", "enum", "eval", "export", "extends", "false",
            "finally", "for", "function", "if", "implements", "import", "in", "Infinity", "instanceof", "interface",
            "let", "NaN", "new", "null", "package", "private", "protected", "public", "return", "static", "super",
            "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "with", "yield");

    /** 기능 이름에서 형태들을 만든다. 쓸 수 없는 이름이면 사용법 오류다. */
    public static FeatureNames of(String kebab) {
        if (!NAME.matcher(kebab)
                .matches()) {
            throw DevToolException.usage("기능 이름은 소문자로 시작하고 소문자·숫자를 붙임표로 이은 것입니다(예: notice, staff-member): " + kebab);
        }
        if (kebab.length() > MAX_LENGTH) {
            throw DevToolException.usage("기능 이름이 너무 깁니다(" + MAX_LENGTH + "자까지): " + kebab);
        }
        if (kebab.contains("example")) {
            throw DevToolException.usage("기능 이름에는 샘플의 이름(example)을 사용할 수 없습니다: " + kebab);
        }
        FeatureNames names = derive(kebab);
        for (String form : List.of(names.flat(), names.camel())) {
            if ((SiteQuestions.RESERVED_WORDS.contains(form) && !YAML_ONLY.contains(form))
                    || JAVA_EXTRA.contains(form)) {
                throw DevToolException
                        .usage("Java에서 특별한 뜻으로 사용하는 단어(class, true, null 등)는 패키지·변수 이름으로 사용할 수 없습니다. 다른 이름을 입력하세요("
                                + form + "): " + kebab);
            }
        }
        if (JS_RESERVED.contains(names.camel())) {
            throw DevToolException
                    .usage("JavaScript에서 특별한 뜻으로 사용하는 단어(class, true, null 등)는 변수·함수 이름으로 사용할 수 없습니다. 다른 이름을 입력하세요("
                            + names.camel() + "): " + kebab);
        }
        return names;
    }

    /** 검사 없이 형태들을 만든다(견본의 이름). */
    static FeatureNames derive(String kebab) {
        String[] words = kebab.split("-", -1);
        StringBuilder pascal = new StringBuilder();
        for (String word : words) {
            pascal.append(Character.toUpperCase(word.charAt(0)))
                    .append(word.substring(1));
        }
        String camel = Character.toLowerCase(pascal.charAt(0)) + pascal.substring(1);
        String snake = kebab.replace('-', '_');
        return new FeatureNames(kebab, snake, pascal.toString(), camel, kebab.replace("-", ""),
                snake.toUpperCase(Locale.ROOT));
    }
}
