package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyNumberedSection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jspecify.annotations.Nullable;
import org.springframework.web.util.HtmlUtils;

/**
 * 공개 처리방침·아동용 개인정보 안내의 자동 목차.
 *
 * <p>
 * 작성지침(2026.4.) 16쪽·90~92쪽은 "제목, 서문, 목차, 본문"의 순서로 공개하고 목차를 누르면 그 항목으로 이동하게 하라고 권한다. 본문의 제목(h2, 그 아래의 h3)에 id를 붙이고, 첫 제목
 * 바로 앞(서문 다음)에 목차를 넣는다. 서버가 출력본에 넣으므로 첫 HTML(검색엔진, JS 없이 보는 방문자)과 화면(공개 API의 {@code renderedHtml})이 같은 목차와 id를 쓰고, 사이트가
 * 화면을 바꿔도 본문을 그리면 목차가 함께 나온다.
 *
 * <p>
 * id 규칙: {@code sec-} 뒤에 제목의 글자로 만든 이름. 앞의 번호("1.", "제3조", "Ⅱ.", "①", "가.")는 떼어 버전이 바뀌어 번호가 밀려도 같은 제목이면 같은 주소가 되게 한다.
 * 글자·숫자(한글 포함) 밖의 글자는 "-"로 바꾸고, 소문자로, 40글자까지 자른다. 이름이 빈 제목(번호나 기호뿐)은 {@code sec-}와 목차의 순번이다. 같은 id가 또 나오면 {@code -2},
 * {@code -3}을 붙인다. 글자가 없는 제목은 목차에 넣지 않고 id도 붙이지 않는다. 목차에 들어갈 제목이 둘보다 적으면 목차를 넣지 않고 본문을 그대로 돌려준다.
 */
public final class PolicyContents {

    /** id의 앞 글자. 화면의 다른 id(본문 영역 {@code main} 등)와 겹치지 않게 한다. */
    public static final String ID_PREFIX = "sec-";

    /** id의 이름 부분의 최대 글자 수(코드 포인트). 아주 긴 제목도 주소가 지나치게 길지 않게 한다. */
    public static final int MAX_SLUG_LENGTH = 40;

    /** 목차를 넣는 최소 제목 수. 제목이 하나뿐이면 목차가 이동을 돕지 못한다. */
    public static final int MIN_ENTRIES = 2;

    /** 목차 이름표(접기 단추 {@code <summary>})의 id. 목차는 한 화면에 하나다. */
    public static final String LABEL_ID = "kasl-toc-label";

    private static final Pattern SPACES = Pattern.compile("[\\s\\u00a0]+");

    /** 앞의 번호: "1.", "1.2", "1)", "(1)", "제3조", "제2장", "Ⅱ.", "IV.", "①", "가.", "가)" */
    private static final Pattern LEADING_NUMBER = Pattern.compile(
            "^(?:제\\s*\\d+\\s*[조장절항]|\\(\\d+\\)|\\d+(?:\\.\\d+)*[.)]?|[ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩⅪⅫ]+[.)]?|[IVX]+[.)]|[①-⑳]|[가-하][.)])\\s*");

    private static final Pattern NOT_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    private PolicyContents() {
    }

    /**
     * 출력본에 제목 id와 목차를 넣는다.
     *
     * @param renderedHtml
     *            {@code HtmlBodies.render}의 출력본
     * @param label
     *            목차의 이름(그 화면의 언어, 예: "목차")
     * @return 목차를 넣은 출력본. 목차에 넣을 제목이 {@link #MIN_ENTRIES}보다 적으면 받은 글 그대로
     */
    public static RenderedHtml withContents(RenderedHtml renderedHtml, String label) {
        Document document = Jsoup.parseBodyFragment(renderedHtml.value());
        document.outputSettings()
                .prettyPrint(false);
        Element body = document.body();
        List<Element> headings = new ArrayList<>();
        for (Element heading : body.select("h2, h3")) {
            if (!text(heading).isEmpty()) {
                headings.add(heading);
            }
        }
        if (headings.size() < MIN_ENTRIES) {
            return renderedHtml;
        }
        Set<String> used = new HashSet<>();
        for (Element element : body.select("[id]")) {
            used.add(element.id());
        }
        used.add(LABEL_ID);
        // 펼친 채로 둔다: 작성지침은 본문 앞에 목차를 "기재"하라고 하고, JS 없이도 열려 있어야 한다. 방문자는 접을 수 있다
        Element nav = new Element("nav").attr("data-kasl-toc", "")
                .attr("aria-labelledby", LABEL_ID);
        Element details = nav.appendElement("details")
                .attr("open", "");
        details.appendElement("summary")
                .attr("id", LABEL_ID)
                .text(label);
        Element list = details.appendElement("ol");
        @Nullable
        Element lastTop = null;
        int order = 0;
        for (Element heading : headings) {
            order++;
            String id = unique(idOf(text(heading), order), used);
            heading.attr("id", id);
            boolean sub = heading.normalName()
                    .equals("h3");
            // h3은 앞의 h2 항목 아래 목록에 둔다. 첫 h2 앞의 h3은 바깥 목록의 항목이다
            Element parent = list;
            if (sub && lastTop != null) {
                Element nested = lastTop.lastElementChild();
                parent = nested != null && nested.normalName()
                        .equals("ol") ? nested : lastTop.appendElement("ol");
            }
            Element item = parent.appendElement("li");
            item.appendElement("a")
                    .attr("href", "#" + id)
                    .text(text(heading));
            if (!sub) {
                lastTop = item;
            }
        }
        topLevel(headings.getFirst(), body).before(nav);
        return RenderedHtml.ofSanitized(body.html());
    }

    /**
     * 출력본 앞에 글자 문단 하나를 둔다(이용약관의 버전 번호).
     *
     * @param text
     *            문단의 글자. 여기서 이스케이프한다
     */
    public static RenderedHtml withLeadingText(String text, RenderedHtml renderedHtml) {
        return RenderedHtml.ofSanitized("<p>" + HtmlUtils.htmlEscape(text) + "</p>" + renderedHtml.value());
    }

    /**
     * 출력본을 제목의 번호({@code 3. 개인정보취급자의 역할})마다 나눈다. 번호가 없는 제목은 빠지고, 같은 번호가 둘이면 앞의 것이다. 출력본을 제목의 태그 앞에서만 자르므로 정화한 것이 되살아나지
     * 않는다(속성 값의 꺾쇠는 출력할 때 이스케이프한다).
     */
    public static Map<Integer, PolicyNumberedSection> numberedSections(RenderedHtml renderedHtml) {
        Map<Integer, PolicyNumberedSection> sections = new HashMap<>();
        for (PolicySections.Section section : PolicySections.split(renderedHtml.value())) {
            PolicySections.item(section)
                    .ifPresent(number -> sections.putIfAbsent(number, new PolicyNumberedSection(PolicySections.title(
                            section.heading()), RenderedHtml.ofSanitized(PolicySections.body(section)))));
        }
        return sections;
    }

    /**
     * 제목의 글자로 만든 id(겹침 처리 전).
     *
     * @param heading
     *            제목의 글자(공백을 하나로 모은 것)
     * @param order
     *            목차에서의 순번(1부터). 이름이 비면 이것을 쓴다
     */
    public static String idOf(String heading, int order) {
        String text = SPACES.matcher(heading)
                .replaceAll(" ")
                .strip();
        String stripped = LEADING_NUMBER.matcher(text)
                .replaceFirst("");
        String slug = NOT_WORD.matcher(stripped.toLowerCase(Locale.ROOT))
                .replaceAll("-");
        slug = trimDashes(slug);
        if (slug.codePointCount(0, slug.length()) > MAX_SLUG_LENGTH) {
            slug = trimDashes(slug.substring(0, slug.offsetByCodePoints(0, MAX_SLUG_LENGTH)));
        }
        return ID_PREFIX + (slug.isEmpty() ? Integer.toString(order) : slug);
    }

    private static String unique(String id, Set<String> used) {
        String candidate = id;
        for (int suffix = 2; used.contains(candidate); suffix++) {
            candidate = id + "-" + suffix;
        }
        used.add(candidate);
        return candidate;
    }

    private static String trimDashes(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '-') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '-') {
            end--;
        }
        return value.substring(start, end);
    }

    private static String text(Element heading) {
        return SPACES.matcher(heading.text())
                .replaceAll(" ")
                .strip();
    }

    /** 본문 바로 아래의 조상(제목이 다른 요소 안에 있으면 그 요소 앞에 목차를 넣는다). */
    private static Node topLevel(Element element, Element body) {
        Element current = element;
        Element parent = current.parent();
        while (parent != null && !parent.normalName()
                .equals(body.normalName())) {
            current = parent;
            parent = current.parent();
        }
        return current;
    }
}
