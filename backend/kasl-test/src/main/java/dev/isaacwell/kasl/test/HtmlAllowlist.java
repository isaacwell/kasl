package dev.isaacwell.kasl.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * 본문 저장본이 허용 목록과 구조 규칙을 지키는지 보는 검사.
 *
 * <p>
 * 정화기의 구현과 <b>따로 쓴</b> 검사다. 프론트의 기준 구현({@code packages/kasl/src/editor/allowlist.ts}의 {@code checkAllowlist})을 그대로 옮겼다.
 * 정화기가 낸 결과와 기능이 저장한 본문을 이 검사에 넣어, 규칙을 벗어난 것이 저장되지 않는지 확인한다.
 */
public final class HtmlAllowlist {

    private static final Pattern LANG = Pattern.compile("(?i)[a-z]{2,3}(-[a-z0-9]{2,8})*");

    private static final Pattern SPAN = Pattern.compile("[1-9][0-9]{0,2}");

    private static final Pattern HREF = Pattern.compile("(?i)(https?://|mailto:|tel:|/(?!/)|#).*", Pattern.DOTALL);

    private static final Pattern FILE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private static final Pattern EMPTY = Pattern.compile("");

    private static final Map<String, Pattern> LANG_ONLY = Map.of("lang", LANG);

    private static final Map<String, Pattern> CELL = Map.of("colspan", SPAN, "rowspan", SPAN);

    private static final Map<String, Map<String, Pattern>> ALLOWLIST = Map.ofEntries(Map.entry("p", LANG_ONLY),
            Map.entry("h2", LANG_ONLY), Map.entry("h3", LANG_ONLY), Map.entry("h4", LANG_ONLY),
            Map.entry("blockquote", LANG_ONLY), Map.entry("ul", LANG_ONLY),
            Map.entry("ol", Map.of("lang", LANG, "start", Pattern.compile("[0-9]{1,4}"))), Map.entry("li", Map.of()),
            Map.entry("br", Map.of()), Map.entry("hr", Map.of()), Map.entry("strong", Map.of()),
            Map.entry("em", Map.of()),
            Map.entry("a",
                    Map.of("href", HREF, "target", Pattern.compile("_blank"), "rel",
                            Pattern.compile("noopener noreferrer"))),
            Map.entry("span",
                    Map.of("lang", LANG, "data-kasl-color", Pattern.compile("#[0-9a-f]{6}"), "data-kasl-table-title",
                            EMPTY, "data-kasl-table-summary", EMPTY)),
            Map.entry("table", Map.of()), Map.entry("caption", Map.of()), Map.entry("tbody", Map.of()),
            Map.entry("tr", Map.of()), Map.entry("th", CELL), Map.entry("td", CELL),
            Map.entry("img", Map.of("data-kasl-file", FILE_ID)),
            Map.entry("div",
                    Map.of("data-kasl-video", Pattern.compile("[a-z][a-z0-9]{1,31}"), "data-video-id",
                            Pattern.compile("[A-Za-z0-9_-]{1,64}"), "data-captions", Pattern.compile("true|false"),
                            "data-title", Pattern.compile("(?s).{1,200}"), "data-sound",
                            Pattern.compile("speech|music|none"), "data-description",
                            Pattern.compile("none-needed|talking-head|in-audio|separate"), "data-described-video",
                            Pattern.compile("[a-z][a-z0-9]{1,31}"), "data-described-id",
                            Pattern.compile("[A-Za-z0-9_-]{1,64}"), "data-described-captions",
                            Pattern.compile("true|false"))));

    private static final Map<String, Set<String>> PARENT = Map.of("caption", Set.of("table"), "tbody", Set.of("table"),
            "tr", Set.of("tbody"), "th", Set.of("tr"), "td", Set.of("tr"), "li", Set.of("ul", "ol"));

    private static final Set<String> INLINE = Set.of("strong", "em", "a", "br");

    private static final String TEXT_BLOCKS = "p, h2, h3, h4, caption";

    private static final Set<String> BLOCK_PARENT = Set.of("body", "blockquote", "li", "td", "th");

    private static final Set<String> BLOCK = Set.of("p", "h2", "h3", "h4", "blockquote", "ul", "ol", "hr", "table",
            "img", "div");

    private HtmlAllowlist() {
    }

    /**
     * 저장본을 검사한다.
     *
     * @return 위반 목록(개발자용 짧은 글). 비어 있으면 통과
     */
    public static List<String> violations(String html) {
        Document document = Jsoup.parseBodyFragment(html);
        List<String> violations = new ArrayList<>();
        for (Element element : document.body()
                .select("*")) {
            if (element.normalName()
                    .equals("body")) {
                continue;
            }
            String tag = element.normalName();
            Map<String, Pattern> rules = ALLOWLIST.get(tag);
            if (rules == null) {
                violations.add("tag <" + tag + ">");
                continue;
            }
            for (Attribute attribute : element.attributes()) {
                Pattern rule = rules.get(attribute.getKey());
                if (rule == null) {
                    violations.add("attribute <" + tag + " " + attribute.getKey() + ">");
                } else if (!rule.matcher(attribute.getValue())
                        .matches()) {
                    violations.add("value <" + tag + " " + attribute.getKey() + "=\"" + attribute.getValue() + "\">");
                }
            }
            Element parent = element.parent();
            String parentTag = parent == null ? "" : parent.normalName();
            Set<String> parents = PARENT.get(tag);
            if (parents != null && !parents.contains(parentTag)) {
                violations.add("parent <" + tag + "> in <" + parentTag + ">");
            }
            if (BLOCK.contains(tag) && !BLOCK_PARENT.contains(parentTag)) {
                violations.add("parent <" + tag + "> in <" + parentTag + ">");
            }
            if (INLINE.contains(tag) && element.closest(TEXT_BLOCKS) == null) {
                violations.add("inline <" + tag + "> outside a text block");
            }
            if (tag.equals("span")) {
                boolean tableText = element.hasAttr("data-kasl-table-title")
                        || element.hasAttr("data-kasl-table-summary");
                if (tableText != parentTag.equals("caption")) {
                    violations.add("span/caption mismatch");
                }
                if (element.attributes()
                        .size() != 1) {
                    violations.add("span needs exactly one attribute");
                }
            }
            if (tag.equals("table")) {
                checkTable(element, violations);
            }
            if (tag.equals("div")) {
                if (!element.hasAttr("data-kasl-video") || !element.hasAttr("data-video-id")
                        || !element.hasAttr("data-captions")) {
                    violations.add("div is not a video");
                }
                if (!element.children()
                        .isEmpty()) {
                    violations.add("video transcript must be plain text");
                }
            }
            if (tag.equals("img") && !element.hasAttr("data-kasl-file")) {
                violations.add("img without file id");
            }
            if (tag.equals("a")) {
                if (!element.hasAttr("href")) {
                    violations.add("a without href");
                }
                if (element.hasAttr("target") != element.hasAttr("rel")) {
                    violations.add("a target/rel must come together");
                }
            }
        }
        return violations;
    }

    private static void checkTable(Element table, List<String> violations) {
        if (table.parents()
                .stream()
                .anyMatch(ancestor -> ancestor.normalName()
                        .equals("td")
                        || ancestor.normalName()
                                .equals("th"))) {
            violations.add("nested table");
        }
        List<Element> titles = table.select("> caption > [data-kasl-table-title]");
        if (titles.size() != 1 || titles.get(0)
                .text()
                .isBlank()) {
            violations.add("table without title");
        }
        if (table.selectFirst("th") == null) {
            violations.add("table without th");
        }
        if (table.select("> tbody")
                .size() != 1) {
            violations.add("table needs one tbody");
        }
    }
}
