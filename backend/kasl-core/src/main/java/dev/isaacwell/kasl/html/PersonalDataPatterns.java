package dev.isaacwell.kasl.html;

import dev.isaacwell.kasl.core.ModuleApi;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/**
 * 글에서 개인정보 패턴을 찾는다. AI 공급자로 보내기 전의 검사와 댓글의 개인정보 경고(비회원 글이 전화번호 등을 담으면 승인 대기로)가 함께 쓴다. 외부 서비스를 부르지 않는다.
 *
 * <p>
 * 패턴 검사라 모든 개인정보를 찾지는 못한다(이름, 주소 등은 찾지 못한다). 찾은 값 자체는 어디에도 남기지 않고 종류만 돌려준다.
 *
 * <p>
 * 글 그대로와 <b>꾸밈을 걷어 낸 글</b>을 둘 다 검사한다: 본문 HTML에서 번호가 태그 사이에 쪼개져 있거나({@code <span>900101</span>-…}), 엔티티·전각 숫자·다른 붙임표(–,
 * —, ‐)로 적혀 있어도 찾는다. 걷어 내는 순서는 주석과 태그 제거 → 엔티티 해석 → NFKC 정규화 → 보이지 않는 글자 제거 → 붙임표 통일이다. 문단·표의 칸 같은 블록 요소의 경계는 공백으로 바꿔
 * 서로 다른 칸의 숫자를 한 번호로 이어 붙이지 않는다.
 */
@ModuleApi
public final class PersonalDataPatterns {

    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);

    /** 글을 나누는 요소: 경계를 공백으로 본다. */
    private static final Pattern BLOCK_TAG = Pattern
            .compile("(?i)</?(?:p|div|br|hr|li|ul|ol|dl|dt|dd|tr|td|th|table|thead"
                    + "|tbody|tfoot|caption|h[1-6]|blockquote|pre|section|article|header|footer|figure|figcaption|img)\\b[^>]*>");

    /** 줄을 나누는 요소: 줄 단위로 보는 검사({@link #normalizeLines})가 줄바꿈으로 바꾼다. 표의 칸은 같은 줄이다. */
    private static final Pattern ROW_TAG = Pattern
            .compile("(?i)</?(?:p|div|br|hr|li|dt|dd|tr|h[1-6]|blockquote|pre|section|article|header|footer|figure"
                    + "|figcaption|caption|table|thead|tbody|tfoot|ul|ol|dl)\\b[^>]*>");

    /** 그 밖의 태그(글자 꾸밈): 경계 없이 걷어 낸다. */
    private static final Pattern TAG = Pattern.compile("</?[A-Za-z][^>]*>");

    /** 보이지 않는 글자(폭 없는 공백, 연결 문자, 부드러운 붙임표 등). */
    private static final Pattern INVISIBLE = Pattern.compile("\\p{Cf}");

    /** 붙임표로 쓰이는 글자들(–, —, ‐, − 등). */
    private static final Pattern DASH = Pattern.compile("[\\p{Pd}\\u2212]");

    private static final String NOT_DIGIT_BEFORE = "(?<![0-9])";

    private static final String NOT_DIGIT_AFTER = "(?![0-9])";

    /**
     * 주민·외국인등록번호의 앞뒤를 나누는 자리: 공백 하나, 또는 앞뒤에 공백이 하나씩 있어도 되는 붙임표. 표의 칸 경계는 공백 둘이 되므로({@link #BLOCK_TAG}) 붙임표만 든 칸을 사이에 둔
     * 두 숫자는 이어 붙이지 않는다.
     */
    private static final String REGISTRATION_SEPARATOR = "(?:\\s|[ \\t]?-[ \\t]?)?";

    /** 순서가 우선순위다: 앞의 패턴이 잡은 자리는 뒤의 패턴이 다시 잡지 않는다. */
    private static final List<Rule> RULES = List.of(
            new Rule(PersonalDataKind.RESIDENT_NUMBER, Pattern.compile(NOT_DIGIT_BEFORE
                    + "[0-9]{2}(0[1-9]|1[0-2])(0[1-9]|[12][0-9]|3[01])" + REGISTRATION_SEPARATOR + "[1-4][0-9]{6}"
                    + NOT_DIGIT_AFTER), false),
            new Rule(PersonalDataKind.FOREIGNER_NUMBER, Pattern.compile(NOT_DIGIT_BEFORE
                    + "[0-9]{2}(0[1-9]|1[0-2])(0[1-9]|[12][0-9]|3[01])" + REGISTRATION_SEPARATOR + "[5-8][0-9]{6}"
                    + NOT_DIGIT_AFTER), false),
            new Rule(PersonalDataKind.DRIVER_LICENSE,
                    Pattern.compile(NOT_DIGIT_BEFORE + "[0-9]{2}-[0-9]{2}-[0-9]{6}-[0-9]{2}" + NOT_DIGIT_AFTER), false),
            // 4-4-4-4(3)과 아메리칸 익스프레스의 4-6-5(15자리)
            new Rule(PersonalDataKind.CARD_NUMBER,
                    Pattern.compile(NOT_DIGIT_BEFORE + "(?:[0-9]{4}([-\\s]?[0-9]{4}){2}[-\\s]?[0-9]{3,4}"
                            + "|[0-9]{4}[-\\s]?[0-9]{6}[-\\s]?[0-9]{5})" + NOT_DIGIT_AFTER),
                    true),
            new Rule(PersonalDataKind.PASSPORT_NUMBER,
                    Pattern.compile("(?<![A-Za-z0-9])([MSRODG][0-9]{8}|[MSRODG][0-9]{3}[A-Z][0-9]{4})(?![A-Za-z0-9])"),
                    false),
            new Rule(PersonalDataKind.PHONE, Pattern.compile("(?<![0-9+])(\\+82[-.\\s]?1[016789]|01[016789])"
                    + "[-.\\s]?[0-9]{3,4}[-.\\s]?[0-9]{4}" + NOT_DIGIT_AFTER), false),
            new Rule(PersonalDataKind.PHONE, Pattern.compile(
                    NOT_DIGIT_BEFORE + "0(2|[3-6][1-5]|70)[-.)\\s]\\s?[0-9]{3,4}[-.\\s][0-9]{4}" + NOT_DIGIT_AFTER),
                    false),
            new Rule(PersonalDataKind.EMAIL,
                    Pattern.compile("[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9-]{1,63}(\\.[A-Za-z0-9-]{1,63}){1,5}"), false));

    /**
     * 글에서 찾은 개인정보의 종류.
     */
    public Set<PersonalDataKind> find(String text) {
        Set<PersonalDataKind> kinds = EnumSet.noneOf(PersonalDataKind.class);
        for (Found found : matches(text)) {
            kinds.add(found.kind());
        }
        String plain = normalize(text);
        if (!plain.equals(text)) {
            for (Found found : matches(plain)) {
                kinds.add(found.kind());
            }
        }
        return kinds;
    }

    /**
     * 검사용으로 꾸밈을 걷어 낸 글: 태그와 주석을 지우고, 엔티티를 풀고, NFKC로 정규화하고(전각 숫자 → 숫자), 보이지 않는 글자를 지우고, 붙임표를 {@code -}로 통일한다.
     */
    public static String normalize(String text) {
        String plain = stripTags(text);
        String unescaped = HtmlUtils.htmlUnescape(plain);
        if (!unescaped.equals(plain)) {
            // 엔티티로 적은 태그(&lt;b&gt;)가 풀려 나왔을 수 있다.
            plain = stripTags(unescaped);
        }
        plain = Normalizer.normalize(plain, Normalizer.Form.NFKC);
        plain = INVISIBLE.matcher(plain)
                .replaceAll("");
        return DASH.matcher(plain)
                .replaceAll("-");
    }

    /**
     * {@link #normalize}와 같되 문단·표의 행·목록 항목 같은 줄의 경계를 줄바꿈({@code \n})으로 남긴다. 같은 종류가 여러 줄에 되풀이되는지(명단) 보는 검사가 쓴다.
     */
    public static String normalizeLines(String text) {
        if (text.indexOf('<') < 0) {
            return normalize(text);
        }
        String marked = ROW_TAG.matcher(COMMENT.matcher(text)
                .replaceAll(""))
                .replaceAll("\n");
        return normalize(marked);
    }

    /**
     * 글에서 패턴이 맞은 자리를 찾는다. 꾸밈을 걷어 내지 않고 받은 글 그대로 본다(먼저 {@link #normalize}나 {@link #normalizeLines}로 걷어 내고 부른다). 앞의 패턴이
     * 잡은 자리는 뒤의 패턴이 다시 잡지 않는다. 카드번호는 검증 숫자(Luhn)가 맞는 것만 나온다.
     *
     * <p>
     * 후보일 뿐이다: 노출 예방의 검사기({@code exposure.ExposureDetector})가 형식 검증과 문맥으로 한 번 더 확인한다.
     */
    public List<Match> locate(String text) {
        List<Match> located = new ArrayList<>();
        for (Found found : matches(text)) {
            located.add(new Match(found.kind(), found.start(), found.end()));
        }
        return located;
    }

    /**
     * 패턴이 맞은 자리 하나.
     *
     * @param kind
     *            종류
     * @param start
     *            시작 위치(포함)
     * @param end
     *            끝 위치(포함하지 않음)
     */
    public record Match(PersonalDataKind kind, int start, int end) {
    }

    private static String stripTags(String text) {
        if (text.indexOf('<') < 0) {
            return text;
        }
        String stripped = COMMENT.matcher(text)
                .replaceAll("");
        stripped = BLOCK_TAG.matcher(stripped)
                .replaceAll(" ");
        return TAG.matcher(stripped)
                .replaceAll("");
    }

    /**
     * 찾은 자리를 {@code [PHONE]} 같은 자리 글자로 바꾼 글.
     *
     * <p>
     * 글 그대로에서 가린 뒤에도 꾸밈을 걷어 낸 글에 개인정보가 남아 있으면(태그 사이에 쪼개진 번호, 전각 숫자 등) <b>걷어 낸 글</b>에서 가려 돌려준다: 꾸밈을 잃더라도 번호를 내보내지 않는다.
     */
    public String mask(String text) {
        String masked = maskMatches(text);
        String plain = normalize(masked);
        if (plain.equals(masked) || matches(plain).isEmpty()) {
            return masked;
        }
        return maskMatches(plain);
    }

    private static String maskMatches(String text) {
        List<Found> found = matches(text);
        if (found.isEmpty()) {
            return text;
        }
        StringBuilder masked = new StringBuilder(text.length());
        int position = 0;
        for (Found match : found) {
            masked.append(text, position, match.start())
                    .append('[')
                    .append(match.kind()
                            .name())
                    .append(']');
            position = match.end();
        }
        masked.append(text, position, text.length());
        return masked.toString();
    }

    /** 잡은 자리는 시작 위치로 정렬해 두고 겹침을 이웃 둘만 보아 가린다(후보가 많은 긴 글에서도 후보 수에 거의 비례한다). */
    private static List<Found> matches(String text) {
        NavigableMap<Integer, Found> found = new TreeMap<>();
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern()
                    .matcher(text);
            while (matcher.find()) {
                if (rule.luhn() && !luhnValid(matcher.group())) {
                    continue;
                }
                if (!overlaps(found, matcher.start(), matcher.end())) {
                    found.put(matcher.start(), new Found(rule.kind(), matcher.start(), matcher.end()));
                }
            }
        }
        return new ArrayList<>(found.values());
    }

    /** 이미 잡은 자리(서로 겹치지 않는다)와 겹치는지: 시작이 같거나 앞인 것과 뒤인 것 하나씩만 보면 된다. */
    private static boolean overlaps(NavigableMap<Integer, Found> found, int start, int end) {
        Map.Entry<Integer, Found> before = found.floorEntry(start);
        if (before != null && before.getValue()
                .end() > start) {
            return true;
        }
        Map.Entry<Integer, Found> after = found.higherEntry(start);
        return after != null && after.getKey() < end;
    }

    /** 카드번호의 검증 숫자(Luhn). 날짜나 일련번호 같은 긴 숫자를 카드번호로 잘못 잡지 않게 한다. */
    private static boolean luhnValid(String value) {
        int sum = 0;
        boolean doubled = false;
        for (int index = value.length() - 1; index >= 0; index--) {
            char character = value.charAt(index);
            if (character < '0' || character > '9') {
                continue;
            }
            int digit = character - '0';
            if (doubled) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubled = !doubled;
        }
        return sum % 10 == 0;
    }

    private record Rule(PersonalDataKind kind, Pattern pattern, boolean luhn) {
    }

    private record Found(PersonalDataKind kind, int start, int end) {
    }
}
