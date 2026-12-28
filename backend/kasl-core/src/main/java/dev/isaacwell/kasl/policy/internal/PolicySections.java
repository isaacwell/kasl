package dev.isaacwell.kasl.policy.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/**
 * 처리방침 본문을 항목(제목(h2))으로 나눈다. 미리보기와 편집기의 "이 항목 다시 만들기"가 쓴다.
 *
 * <p>
 * 항목은 제목에서 다음 제목 앞까지다. 첫 제목 앞의 문단(머리말)은 제목이 빈 글자인 항목이다. 항목은 제목의 글자(태그를 떼고 공백을 하나로 모은 것)로 찾는다: 사람이 본문을 고쳐도 제목을 그대로 두면 같은
 * 항목이다. 같은 제목이 둘이면 앞의 것이다. 템플릿의 항목과는 번호("제18조", "3.")를 뗀 제목으로도 맞춘다({@link #match}): 관리자가 조를 더해 번호를 고쳐도 같은 항목이다.
 *
 * <p>
 * 요약값({@link #hash})은 항목의 글자만 본다(태그와 공백의 차이는 무시). 초안을 템플릿으로 만들거나 항목을 다시 만들 때 그 항목의 요약값을 버전에 적어 두고, 지금 본문의 요약값과 다르면 "직접
 * 고친 항목"으로 본다.
 */
public final class PolicySections {

    /** 머리말(첫 제목 앞)의 제목. */
    public static final String PREAMBLE = "";

    private static final Pattern H2 = Pattern.compile("<h2[^>]*>(.*?)</h2>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    private static final Pattern SPACES = Pattern.compile("[\\s\\u00a0]+");

    /** 제목 앞의 번호: 이용약관의 "제18조", 내부 관리계획의 "3.". */
    private static final Pattern NUMBER = Pattern.compile("^\\s*(제\\s*\\d+\\s*조(?:\\s*의\\s*\\d+)?|\\d+\\.)\\s*");

    /** 본문이 가리키는 조의 번호("제17조", "제44조의2"). */
    private static final Pattern ARTICLE = Pattern.compile("제\\s*\\d+\\s*조(?:\\s*의\\s*\\d+)?");

    private PolicySections() {
    }

    /**
     * 항목 하나: 제목과 본문 안의 위치.
     *
     * @param heading
     *            제목의 글자. 머리말이면 빈 글자
     * @param start
     *            시작 위치(제목 태그의 시작)
     * @param end
     *            끝 위치(다음 제목의 시작이나 본문의 끝)
     * @param html
     *            항목의 HTML(제목 포함)
     */
    public record Section(String heading, int start, int end, String html) {
    }

    /** 본문의 항목들(본문 차례). 머리말은 글자가 있을 때만 넣는다. */
    public static List<Section> split(String html) {
        List<Section> sections = new ArrayList<>();
        Matcher matcher = H2.matcher(html);
        List<Integer> heads = new ArrayList<>();
        List<String> headings = new ArrayList<>();
        while (matcher.find()) {
            heads.add(matcher.start());
            headings.add(text(matcher.group(1)));
        }
        int first = heads.isEmpty() ? html.length() : heads.get(0);
        String preamble = html.substring(0, first);
        if (!text(preamble).isEmpty()) {
            sections.add(new Section(PREAMBLE, 0, first, preamble));
        }
        for (int i = 0; i < heads.size(); i++) {
            int start = heads.get(i);
            int end = i + 1 < heads.size() ? heads.get(i + 1) : html.length();
            sections.add(new Section(headings.get(i), start, end, html.substring(start, end)));
        }
        return sections;
    }

    /**
     * 템플릿의 항목마다 본문에서 같은 항목을 찾는다: 제목이 같은 것을 먼저 맞추고, 남은 것은 번호를 뗀 제목으로 맞춘다. 본문의 항목 하나는 템플릿의 항목 하나에만 맞춘다.
     *
     * @return 템플릿 항목의 자리 → 본문 항목의 자리. 본문에 없는 항목은 빠진다
     */
    public static SortedMap<Integer, Integer> match(List<Section> template, List<Section> body) {
        SortedMap<Integer, Integer> matches = new TreeMap<>();
        Set<Integer> used = new HashSet<>();
        for (UnaryOperator<String> name : List.<UnaryOperator<String>>of(UnaryOperator.identity(),
                PolicySections::title)) {
            for (int i = 0; i < template.size(); i++) {
                for (int j = 0; j < body.size() && !matches.containsKey(i); j++) {
                    if (!used.contains(j) && name.apply(template.get(i)
                            .heading())
                            .equals(name.apply(body.get(j)
                                    .heading()))) {
                        matches.put(i, j);
                        used.add(j);
                    }
                }
            }
        }
        return matches;
    }

    /**
     * 본문에 없는 템플릿 항목을 넣을 자리: 템플릿에서 앞에 있는 항목 가운데 본문에 있는 가장 가까운 것의 바로 뒤. 앞의 항목이 하나도 없으면 뒤에 있는 가장 가까운 항목의 앞, 맞는 항목이 없으면 끝.
     *
     * @return 이 자리의 본문 항목 앞에 넣는다(본문 항목 수와 같으면 끝)
     */
    public static int position(int missing, SortedMap<Integer, Integer> matches, int bodySize) {
        SortedMap<Integer, Integer> before = matches.headMap(missing);
        if (!before.isEmpty()) {
            return Objects.requireNonNull(before.get(before.lastKey())) + 1;
        }
        SortedMap<Integer, Integer> after = matches.tailMap(missing);
        return after.isEmpty() ? bodySize : Objects.requireNonNull(after.get(after.firstKey()));
    }

    /** 제목에서 번호와 그것을 감싼 괄호를 뗀 것. 번호만 있는 제목은 그대로 둔다. */
    public static String title(String heading) {
        String rest = NUMBER.matcher(heading)
                .replaceFirst("");
        if (rest.length() == heading.length()) {
            return heading;
        }
        String title = rest.startsWith("(") && rest.endsWith(")") ? rest.substring(1, rest.length() - 1) : rest;
        return title.isBlank() ? heading : title.strip();
    }

    /** 제목 앞의 번호("제18조", "3."). 공백은 뺀다. 번호가 없으면 빈 글자. */
    public static String number(String heading) {
        Matcher matcher = NUMBER.matcher(heading);
        return matcher.find()
                ? SPACES.matcher(matcher.group(1))
                        .replaceAll("")
                : "";
    }

    /** 제목이 "3."처럼 숫자로 시작하는 항목의 그 숫자. */
    public static Optional<Integer> item(Section section) {
        String number = number(section.heading());
        return number.matches("[0-9]{1,3}\\.")
                ? Optional.of(Integer.valueOf(number.substring(0, number.length() - 1)))
                : Optional.empty();
    }

    /** 제목을 뺀 항목의 본문. */
    public static String body(Section section) {
        Matcher matcher = H2.matcher(section.html());
        return matcher.find()
                ? section.html()
                        .substring(matcher.end())
                : section.html();
    }

    /** 템플릿 항목의 제목을 본문에서 쓰는 번호로 바꾼 HTML. 번호가 같거나 어느 한쪽에 없으면 그대로다. 본문 문장 속의 번호는 바꾸지 않는다. */
    public static String withNumberOf(Section template, String heading) {
        String number = number(heading);
        if (number.isEmpty() || number(template.heading()).isEmpty() || number.equals(number(template.heading()))) {
            return template.html();
        }
        Matcher matcher = H2.matcher(template.html());
        if (!matcher.find()) {
            return template.html();
        }
        String inner = matcher.group(1);
        Matcher old = NUMBER.matcher(inner);
        if (!old.find()) {
            return template.html();
        }
        // 번호만 바꾼다: 번호 뒤의 공백("3. 제목")은 템플릿의 것을 지킨다
        String renumbered = inner.substring(0, old.start(1)) + number + inner.substring(old.end(1));
        return template.html()
                .substring(0, matcher.start(1)) + renumbered
                + template.html()
                        .substring(matcher.end(1));
    }

    /** 그 제목의 항목. 같은 제목이 둘이면 앞의 것. */
    public static Optional<Section> find(String html, String heading) {
        return split(html).stream()
                .filter(section -> section.heading()
                        .equals(heading))
                .findFirst();
    }

    /**
     * 본문의 항목이 템플릿의 항목과 하나씩 같은 차례로 맞고, 글은 조의 번호 말고는 같으며, 관리자가 고친 항목이 없는지. 참이면 본문을 템플릿으로 바꿔도 번호만 달라진다.
     *
     * @param generated
     *            도우미가 만든 항목의 요약값(제목 → 요약값). 지금 본문의 요약값과 다르면 관리자가 고친 항목이다
     */
    public static boolean differsOnlyInNumbers(List<Section> template, List<Section> body,
            Map<String, String> generated) {
        if (template.size() != body.size()) {
            return false;
        }
        for (int i = 0; i < template.size(); i++) {
            Section section = body.get(i);
            String hash = hash(section.html());
            boolean untouched = hash.equals(generated.get(section.heading())) || hash.equals(hash(template.get(i)
                    .html()));
            if (!untouched || !withoutNumbers(section).equals(withoutNumbers(template.get(i)))) {
                return false;
            }
        }
        return true;
    }

    private static String withoutNumbers(Section section) {
        String heading = NUMBER.matcher(section.heading())
                .replaceFirst("");
        return heading + "\n" + ARTICLE.matcher(text(body(section)))
                .replaceAll("제조");
    }

    /** 항목을 다른 HTML로 바꾼 본문. */
    public static String replace(String html, Section section, String replacement) {
        return html.substring(0, section.start()) + replacement + html.substring(section.end());
    }

    /** 항목마다의 요약값(제목 → 요약값). */
    public static Map<String, String> hashes(String html) {
        Map<String, String> hashes = new LinkedHashMap<>();
        for (Section section : split(html)) {
            hashes.putIfAbsent(section.heading(), hash(section.html()));
        }
        return hashes;
    }

    /** 항목의 글자의 요약값(SHA-256 앞 16자리). 태그와 공백의 차이는 무시한다. */
    public static String hash(String sectionHtml) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of()
                    .formatHex(sha.digest(text(sectionHtml).getBytes(StandardCharsets.UTF_8)))
                    .substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    /** 태그를 떼고 글자 참조를 풀어 공백을 하나로 모은 글자. */
    static String text(String html) {
        return SPACES.matcher(HtmlUtils.htmlUnescape(TAG.matcher(html)
                .replaceAll(" ")))
                .replaceAll(" ")
                .strip();
    }
}
