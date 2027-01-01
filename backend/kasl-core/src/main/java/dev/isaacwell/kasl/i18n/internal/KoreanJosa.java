package dev.isaacwell.kasl.i18n.internal;

import java.text.AttributedCharacterIterator;
import java.text.CharacterIterator;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 한국어 문구의 조사 고르기. 문구는 값을 미리 모르므로 {@code {0}을(를)}처럼 두 조사를 함께 적고, 값을 끼워 넣을 때 값의 끝 글자를 보고 하나만 남긴다. 판정할 수 없는 값(기호, 이모지, 빈
 * 값, 한글·숫자·영문이 아닌 글자, 애매한 영어 끝소리)이면 적은 표기를 그대로 둔다.
 *
 * <p>
 * 프론트의 {@code @isaacwell/kasl} {@code src/i18n/josa.ts}와 같은 규칙이다. 한쪽을 고치면 다른 쪽도 고친다. 두 쪽 테스트가 같은 사례 표
 * ({@code frontend/packages/kasl/test/fixtures/korean-josa.json})를 읽는다.
 */
public final class KoreanJosa {

    /** 값의 끝소리. */
    enum Ending {
        /** 받침 없음 */
        NONE,
        /** ㄹ 받침 ({@code (으)로}가 "로"가 된다) */
        RIEUL,
        /** ㄹ이 아닌 받침 */
        OTHER
    }

    /** 짝 조사: 짝마다 (받침이 있을 때, 없을 때) 두 글자. */
    private static final String PAIRS = "을를이가은는과와아야";

    /** 자리 표시와 조사 사이에 올 수 있는 문구의 닫는 글자({@code "{0}"을(를)}의 따옴표). */
    private static final String CLOSERS = "\"'”’」』》〉)\\]";

    /**
     * 조사 표기: 짝 조사 {@code 을(를)}·{@code 를(을)}·{@code (은)는} 형식과 {@code (으)로}·{@code (이)나}처럼 괄호 글자를 붙이거나 빼는 형식. 그룹 1은 앞의 닫는
     * 글자, 2·3은 {@code X(Y)}, 4·5는 {@code (X)Y}.
     */
    private static final String MARKER = "([" + CLOSERS + "]*)(?:([" + PAIRS + "])\\(([" + PAIRS + "])\\)|\\(([" + PAIRS
            + "으])\\)([가-힣]))";

    private static final Pattern MARKER_PATTERN = Pattern.compile(MARKER);

    /** 자리 표시({@code {0}}, {@code {0,number}} 등) 바로 뒤의 조사 표기. 문구에 조사 표기가 있는지 볼 때 쓴다. */
    private static final Pattern AFTER_PLACEHOLDER = Pattern.compile("\\}" + MARKER);

    /**
     * 값의 끝에서 건너뛰는 글자: 공백(줄 바꿈 없는 공백 포함), 문장 부호, 닫는 따옴표·괄호. 대괄호({@code ]})는 건너뛰지 않아 판정하지 않는다: 처리방침 초안의
     * {@code [작성 필요: …]}처럼 사람이 나중에 바꿔 쓸 자리이므로 두 조사를 그대로 둔다.
     */
    private static final String TRAILING = " \t\n\r\u00a0.,!?;:…·\"'”’」』》〉)}>";

    /** 0~9의 한국어 읽기(영, 일, 이, 삼, 사, 오, 육, 칠, 팔, 구)의 끝소리. */
    private static final Ending[] DIGITS = {Ending.OTHER, Ending.RIEUL, Ending.NONE, Ending.OTHER, Ending.NONE,
            Ending.NONE, Ending.OTHER, Ending.RIEUL, Ending.RIEUL, Ending.NONE};

    /** 끝의 0이 1~3개일 때 읽기 단위(십, 백, 천)의 끝소리. */
    private static final Ending[] SMALL_UNITS = {Ending.OTHER, Ending.OTHER, Ending.OTHER};

    /** 끝의 0이 4개씩 늘 때 읽기 단위(만, 억, 조, 경)의 끝소리. */
    private static final Ending[] LARGE_UNITS = {Ending.OTHER, Ending.OTHER, Ending.NONE, Ending.OTHER};

    private KoreanJosa() {
    }

    /** 문구(MessageFormat 형식)에 자리 표시 바로 뒤의 조사 표기가 있는가. 없으면 값을 끼워 넣을 때 조사를 고르지 않는다. */
    public static boolean hasMarker(String pattern) {
        return AFTER_PLACEHOLDER.matcher(pattern)
                .find();
    }

    /**
     * 문구에 값을 끼워 넣고 값마다 바로 뒤의 조사 표기를 고른다. 값의 자리는 {@link MessageFormat#formatToCharacterIterator}의 속성으로 안다.
     */
    public static String format(MessageFormat format, Object[] arguments) {
        AttributedCharacterIterator iterator = format.formatToCharacterIterator(arguments);
        StringBuilder text = new StringBuilder(iterator.getEndIndex());
        for (char c = iterator.first(); c != CharacterIterator.DONE; c = iterator.next()) {
            text.append(c);
        }
        List<int[]> values = new ArrayList<>();
        int index = iterator.getBeginIndex();
        while (index < iterator.getEndIndex()) {
            iterator.setIndex(index);
            int limit = iterator.getRunLimit(MessageFormat.Field.ARGUMENT);
            if (iterator.getAttribute(MessageFormat.Field.ARGUMENT) != null) {
                values.add(new int[]{index, limit});
            }
            index = limit;
        }
        return attach(text.toString(), values);
    }

    /**
     * 글 안의 자리 표시 낱말({@code token})을 모두 {@code replacement}로 바꾸고, 바로 뒤의 조사 표기를 {@code value}의 끝소리로 고른다. 처리방침 초안이 본문의 운영
     * 주체 이름에 쓴다: 이름을 HTML로 이스케이프해 넣어도 조사는 원래 이름으로 고른다.
     *
     * @param text
     *            자리 표시 낱말이 든 글
     * @param token
     *            바꿀 낱말
     * @param value
     *            조사를 고를 값(판정할 수 없으면 두 조사를 그대로 둔다)
     * @param replacement
     *            글에 넣을 값
     */
    public static String substitute(String text, String token, String value, String replacement) {
        StringBuilder built = new StringBuilder(text.length());
        List<Integer> ends = new ArrayList<>();
        int from = 0;
        int found = text.indexOf(token);
        while (found >= 0) {
            built.append(text, from, found)
                    .append(replacement);
            ends.add(built.length());
            from = found + token.length();
            found = text.indexOf(token, from);
        }
        built.append(text, from, text.length());
        String joined = built.toString();
        StringBuilder result = new StringBuilder(joined.length());
        Matcher matcher = MARKER_PATTERN.matcher(joined);
        int copied = 0;
        for (int end : ends) {
            if (end < copied || !matcher.region(end, joined.length())
                    .lookingAt()) {
                continue;
            }
            String josa = choose(value, matcher);
            if (josa == null) {
                continue;
            }
            result.append(joined, copied, end)
                    .append(matcher.group(1))
                    .append(josa);
            copied = matcher.end();
        }
        return result.append(joined, copied, joined.length())
                .toString();
    }

    /**
     * 값을 끼워 넣은 글에서 값마다 바로 뒤의 조사 표기를 고른다.
     *
     * @param text
     *            값을 끼워 넣은 글
     * @param values
     *            값의 자리({@code [시작, 끝)}), 앞에서부터 차례로
     */
    private static String attach(String text, List<int[]> values) {
        StringBuilder result = new StringBuilder(text.length());
        Matcher matcher = MARKER_PATTERN.matcher(text);
        int copied = 0;
        for (int[] value : values) {
            int end = value[1];
            if (end < copied || !matcher.region(end, text.length())
                    .lookingAt()) {
                continue;
            }
            String josa = choose(text.substring(value[0], end), matcher);
            if (josa == null) {
                continue;
            }
            result.append(text, copied, end)
                    .append(matcher.group(1))
                    .append(josa);
            copied = matcher.end();
        }
        return result.append(text, copied, text.length())
                .toString();
    }

    private static @Nullable String choose(String value, Matcher marker) {
        String first;
        String second;
        boolean optional;
        if (marker.group(2) != null) {
            first = marker.group(2);
            second = marker.group(3);
            optional = false;
        } else {
            first = marker.group(4);
            second = marker.group(5);
            optional = true;
        }
        int pair = pairOf(first.charAt(0), second.charAt(0));
        boolean addable = optional && (first.equals("으") || first.equals("이"));
        if (pair < 0 && !addable) {
            return null;
        }
        Ending ending = ending(value);
        if (ending == null) {
            return null;
        }
        if (pair >= 0) {
            return String.valueOf(PAIRS.charAt(pair + (ending == Ending.NONE ? 1 : 0)));
        }
        // (으)로: 받침이 없거나 ㄹ 받침이면 "로". (이)나: 받침이 없으면 "나"
        boolean add = first.equals("으") ? ending == Ending.OTHER : ending != Ending.NONE;
        return add ? first + second : second;
    }

    /** 두 글자가 한 짝이면 그 짝의 첫 자리(받침이 있을 때 글자)의 위치, 아니면 -1. */
    private static int pairOf(char first, char second) {
        for (int index = 0; index < PAIRS.length(); index += 2) {
            char batchim = PAIRS.charAt(index);
            char open = PAIRS.charAt(index + 1);
            if ((first == batchim && second == open) || (first == open && second == batchim)) {
                return index;
            }
        }
        return -1;
    }

    /** 값의 마지막 의미 있는 글자로 끝소리를 판정한다. 판정할 수 없으면 {@code null}. */
    static @Nullable Ending ending(String value) {
        int end = value.length();
        while (end > 0 && TRAILING.indexOf(value.charAt(end - 1)) >= 0) {
            end--;
        }
        if (end == 0) {
            return null;
        }
        char last = value.charAt(end - 1);
        if (last >= '가' && last <= '힣') {
            int jong = (last - '가') % 28;
            return jong == 0 ? Ending.NONE : jong == 8 ? Ending.RIEUL : Ending.OTHER;
        }
        if (last >= '0' && last <= '9') {
            return numberEnding(value, end);
        }
        if (isLatin(last)) {
            return latinEnding(value, end);
        }
        return null;
    }

    /** 숫자: 마지막 자리의 읽기. 정수의 끝이 0이면 읽기 단위(십, 백, 천, 만, 억, 조, 경)로. */
    private static @Nullable Ending numberEnding(String value, int end) {
        int start = end;
        while (start > 0) {
            char c = value.charAt(start - 1);
            if ((c >= '0' && c <= '9') || c == ',' || c == '.') {
                start--;
            } else {
                break;
            }
        }
        String number = value.substring(start, end);
        if (number.indexOf('.') >= 0) {
            // 소수와 점으로 나눈 번호(IP 주소, 버전 번호)는 끝자리를 하나씩 읽는다
            return DIGITS[number.charAt(number.length() - 1) - '0'];
        }
        String digits = number.replace(",", "");
        int zeros = 0;
        while (zeros < digits.length() && digits.charAt(digits.length() - 1 - zeros) == '0') {
            zeros++;
        }
        if (zeros == 0 || zeros == digits.length()) {
            return DIGITS[digits.charAt(digits.length() - 1) - '0'];
        }
        if (zeros < 4) {
            return SMALL_UNITS[zeros - 1];
        }
        int group = zeros / 4;
        return group <= LARGE_UNITS.length ? LARGE_UNITS[group - 1] : null;
    }

    private static boolean isLatin(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /** 영문: 약어(낱자, 짧은 대문자, 모음 없는 글자, 파일 확장자)는 끝 글자의 알파벳 이름으로, 그 밖은 끝소리의 영어 발음 근사로. */
    private static @Nullable Ending latinEnding(String value, int end) {
        int start = end;
        while (start > 0 && isLatin(value.charAt(start - 1))) {
            start--;
        }
        String word = value.substring(start, end);
        boolean upper = word.equals(word.toUpperCase(Locale.ROOT));
        String lower = word.toLowerCase(Locale.ROOT);
        boolean vowel = lower.chars()
                .anyMatch(c -> "aeiouy".indexOf(c) >= 0);
        boolean extension = start > 0 && value.charAt(start - 1) == '.' && word.length() <= 4;
        if (word.length() == 1 || (upper && word.length() <= 4) || !vowel || extension) {
            return letterName(lower.charAt(lower.length() - 1));
        }
        return wordEnding(lower);
    }

    /** 알파벳 이름: 엘(L)·알(R)은 ㄹ 받침, 엠(M)·엔(N)은 받침, 그 밖(에이, 비, 씨, …)은 받침 없음. */
    private static Ending letterName(char letter) {
        return switch (letter) {
            case 'l', 'r' -> Ending.RIEUL;
            case 'm', 'n' -> Ending.OTHER;
            default -> Ending.NONE;
        };
    }

    /** 영어 낱말의 끝소리 근사. 외래어 표기가 갈리는 끝(t, b, k, j, q 등)은 판정하지 않는다. */
    private static @Nullable Ending wordEnding(String word) {
        int length = word.length();
        char last = word.charAt(length - 1);
        char before = word.charAt(length - 2);
        if (word.endsWith("ng") || last == 'm' || last == 'n' || word.endsWith("me") || word.endsWith("ne")) {
            return Ending.OTHER; // 팀, 플랜, 링, 홈, 폰
        }
        if (last == 'l' || word.endsWith("le")) {
            return Ending.RIEUL; // 메일, 파일, 애플
        }
        if (word.endsWith("ck") || last == 'c') {
            return Ending.OTHER; // 클릭, 매직
        }
        if (last == 'p') {
            // 앱, 그룹은 받침, 헬프, 램프는 받침 없음
            return "aeiouyp".indexOf(before) >= 0 ? Ending.OTHER : Ending.NONE;
        }
        if ("aeiouywrsxzfhdgv".indexOf(last) >= 0) {
            return Ending.NONE; // 서버, 뉴스, 코드, 블로그, 페이지
        }
        return null;
    }
}
