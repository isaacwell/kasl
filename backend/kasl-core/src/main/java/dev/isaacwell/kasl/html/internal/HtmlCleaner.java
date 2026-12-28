package dev.isaacwell.kasl.html.internal;

import dev.isaacwell.kasl.html.HtmlIssue;
import dev.isaacwell.kasl.html.VideoProvider;
import dev.isaacwell.kasl.html.VideoProviders;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jspecify.annotations.Nullable;

/**
 * 본문 HTML을 허용 목록으로 <b>다시 만든다</b>.
 *
 * <p>
 * 들어온 HTML에서 나쁜 것을 지우는 방식이 아니다. jsoup으로 읽은 문서 트리를 따라가며 허용한 태그와 속성만으로 새 트리({@link HtmlNode})를 만든다. 그래서 입력에 있던 태그 이름, 속성
 * 이름, 속성 값은 허용 목록의 검사를 통과한 것만 결과에 닿는다({@code style}·{@code id}·{@code class}·이벤트 속성·모르는 태그는 결과에 쓸 길이 없다).
 *
 * <p>
 * 글자는 버리지 않는다. 모르는 태그는 벗겨 내고 안의 글자를 문단으로 남긴다. 통째로 버리는 것은 화면에 보이지 않던 것뿐이다: 스크립트·스타일·{@code iframe}, 숨긴 요소, 워드의 지운
 * 글자({@code del}). 구조 규칙(블록이 올 수 있는 자리, 표의 모양, 칸 안에 올 수 있는 것)도 여기서 맞춘다. 에디터가 낸 저장본은 이 변환을 거쳐도 글자 하나 달라지지 않는다.
 */
public final class HtmlCleaner {

    /** 이보다 깊이 겹친 요소는 글자만 남긴다(끝없이 겹친 입력으로 스택을 넘치게 하지 못하게). */
    private static final int MAX_DEPTH = 60;

    private static final Pattern LANG = Pattern.compile("[a-zA-Z]{2,3}(-[a-zA-Z0-9]{2,8})*");

    private static final Pattern SPAN = Pattern.compile("[1-9][0-9]{0,2}");

    /** 표 하나의 행 수 상한. 넘으면 저장을 거부한다. */
    public static final int MAX_TABLE_ROWS = 200;

    /** 표 하나의 열 수 상한(병합을 푼 격자의 폭). */
    public static final int MAX_TABLE_COLUMNS = 50;

    /** 표 하나의 칸({@code th}, {@code td}) 수 상한. */
    public static final int MAX_TABLE_CELLS = 2000;

    private static final Pattern START = Pattern.compile("[0-9]{1,4}");

    private static final Pattern HREF = Pattern.compile("(?i)(https?://|mailto:|tel:|/(?![/\\\\])|#)[^\\s\\p{Cntrl}]*");

    private static final Pattern FILE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private static final Pattern HIDDEN_STYLE = Pattern.compile("(?i)(display\\s*:\\s*none|mso-hide\\s*:\\s*all)");

    private static final Pattern NORMAL_WEIGHT = Pattern.compile("(?i)font-weight\\s*:\\s*(normal|400)");

    private static final Pattern WHITESPACE = Pattern.compile("[ \\t\\n\\r\\f]+");

    private static final Pattern LINE_END = Pattern.compile("\\r\\n?|\\f");

    private static final Pattern EDGE_WHITESPACE = Pattern.compile("^[ \\t\\n]+|[ \\t\\n]+$");

    /** 안의 내용까지 버리는 태그: 실행되거나, 화면에 보이지 않던 것. */
    private static final Set<String> DROPPED = Set.of("script", "style", "iframe", "object", "embed", "noscript",
            "template", "svg", "math", "head", "title", "meta", "link", "base", "textarea", "select", "option",
            "button", "input", "audio", "video", "canvas", "map", "frame", "frameset", "noframes", "noembed", "xmp",
            "plaintext", "applet", "del", "datalist", "dialog", "source", "track", "param", "area", "colgroup", "col");

    private static final Set<String> HEADINGS = Set.of("h1", "h2", "h3", "h4", "h5", "h6");

    private static final String FILE_ATTRIBUTE = "data-kasl-file";

    private static final String COLOR_ATTRIBUTE = "data-kasl-color";

    private static final String TABLE_TITLE = "data-kasl-table-title";

    private static final String TABLE_SUMMARY = "data-kasl-table-summary";

    private static final String VIDEO = "data-kasl-video";

    private static final String VIDEO_ID = "data-video-id";

    private static final String CAPTIONS = "data-captions";

    /** 동영상의 제목. 공개 화면의 {@code iframe} 제목이 된다 (KWCAG 6.4.2, 제작기법 "iframe 제목"). */
    private static final String VIDEO_TITLE = "data-title";

    /** 동영상의 소리: {@code speech}(말소리가 있음), {@code music}(음악·효과음만), {@code none}(소리 없음). */
    private static final String SOUND = "data-sound";

    /** 화면 해설: {@code none-needed}, {@code talking-head}, {@code in-audio}, {@code separate} (WCAG 1.2.5). */
    private static final String DESCRIPTION = "data-description";

    /** 화면 해설판의 출처. 본 동영상과 같은 출처 목록({@link VideoProviders})에서만 받는다. */
    private static final String DESCRIBED_VIDEO = "data-described-video";

    private static final String DESCRIBED_ID = "data-described-id";

    /** 화면 해설판의 자막을 확인했는지. */
    private static final String DESCRIBED_CAPTIONS = "data-described-captions";

    /** 동영상 제목의 상한(글자 수). */
    public static final int MAX_VIDEO_TITLE = 200;

    private static final Set<String> SOUNDS = Set.of("speech", "music", "none");

    /** 소리마다 고를 수 있는 화면 해설. 소리 없는 동영상은 대본이 화면 설명이라 고르지 않는다 (1.2.1). */
    private static final Map<String, Set<String>> DESCRIPTIONS = Map.of("speech",
            Set.of("none-needed", "talking-head", "in-audio", "separate"), "music", Set.of("in-audio", "separate"));

    private final VideoProviders videoProviders;

    private final String lightBackground;

    /**
     * @param videoProviders
     *            허용하는 동영상 출처
     * @param lightBackground
     *            밝은 테마의 본문 배경({@code #rrggbb}). 글자 색의 대비를 이 값과 비교한다
     */
    public HtmlCleaner(VideoProviders videoProviders, String lightBackground) {
        this.videoProviders = videoProviders;
        this.lightBackground = lightBackground.toLowerCase(Locale.ROOT);
        if (!ColorContrast.isHex(this.lightBackground)) {
            throw new IllegalArgumentException("본문 배경색은 #rrggbb 형식이어야 합니다: " + lightBackground);
        }
    }

    /**
     * 정화한 노드와 찾은 문제.
     */
    public record Cleaned(List<HtmlNode> nodes, Map<HtmlIssue, Integer> issues, List<String> fileIds,
            int droppedImages) {
    }

    /**
     * HTML을 허용 목록으로 다시 만든다.
     */
    public Cleaned clean(String html) {
        Document document = Jsoup.parseBodyFragment(html);
        Run run = new Run();
        List<HtmlNode> nodes = blocks(document.body()
                .childNodes(), false, false, run, 0);
        // 끝의 빈 문단은 뗀다(에디터가 커서를 둘 자리로 붙이는 것이다).
        while (!nodes.isEmpty() && emptyParagraph(nodes.get(nodes.size() - 1))) {
            nodes.remove(nodes.size() - 1);
        }
        return new Cleaned(nodes, run.issues, List.copyOf(run.fileIds), run.droppedImages);
    }

    private static boolean emptyParagraph(HtmlNode node) {
        return node instanceof HtmlElement element && element.tag()
                .equals("p")
                && element.children()
                        .isEmpty();
    }

    /** 한 번의 정화에서 모으는 값. */
    private static final class Run {

        private final Map<HtmlIssue, Integer> issues = new EnumMap<>(HtmlIssue.class);

        private final Set<String> fileIds = new LinkedHashSet<>();

        private int droppedImages;

        private void issue(HtmlIssue issue) {
            issues.merge(issue, 1, Integer::sum);
        }
    }

    // ---- 블록 ----

    /**
     * 블록이 오는 자리(문서 맨 위, 인용, 목록 항목, 표의 칸)의 자식들을 정화한다.
     *
     * @param cell
     *            표의 칸 안인지. 칸 안에는 문단, 목록, 이미지만 온다
     * @param inTable
     *            표 안인지. 표 안의 표는 풀어서 문단으로 넣는다
     */
    private List<HtmlNode> blocks(List<Node> nodes, boolean cell, boolean inTable, Run run, int depth) {
        List<HtmlNode> out = new ArrayList<>();
        Paragraph loose = new Paragraph("p", ColorContrast.TEXT);
        for (Node node : nodes) {
            if (node instanceof TextNode text) {
                String value = collapse(text.getWholeText());
                if (!value.isBlank() || !loose.isEmpty()) {
                    loose.addText(value);
                }
                continue;
            }
            if (!(node instanceof Element element)) {
                continue;
            }
            String tag = element.normalName();
            if (DROPPED.contains(tag) || hidden(element)) {
                continue;
            }
            if (depth >= MAX_DEPTH) {
                loose.addText(collapse(element.text()));
                continue;
            }
            if (tag.equals("img")) {
                flush(loose, out);
                HtmlElement image = image(element, run);
                if (image != null) {
                    out.add(image);
                }
            } else if (tag.equals("p") || HEADINGS.contains(tag)) {
                flush(loose, out);
                textBlock(cell ? "p" : headingTag(tag), element, out, run, depth);
            } else if (tag.equals("ul") || tag.equals("ol")) {
                flush(loose, out);
                HtmlElement list = list(element, cell, inTable, run, depth);
                if (list != null) {
                    out.add(list);
                }
            } else if (tag.equals("blockquote") && !cell) {
                flush(loose, out);
                HtmlElement quote = new HtmlElement("blockquote");
                copyLang(element, quote);
                quote.children()
                        .addAll(blocks(element.childNodes(), false, inTable, run, depth + 1));
                if (!quote.children()
                        .isEmpty()) {
                    out.add(quote);
                }
            } else if (tag.equals("hr")) {
                flush(loose, out);
                if (!cell) {
                    out.add(new HtmlElement("hr"));
                }
            } else if (tag.equals("table") && !cell && !inTable) {
                flush(loose, out);
                HtmlElement table = table(element, run, depth);
                if (table != null) {
                    out.add(table);
                }
            } else if (tag.equals("div") && element.hasAttr(VIDEO)) {
                flush(loose, out);
                out.add(video(element, cell, run));
            } else if (tag.equals("br")) {
                // 문단 밖의 줄바꿈은 문단을 나눈다.
                flush(loose, out);
            } else if (element.isBlock()) {
                // 모르는 블록(div, section, 표 안의 표 …)은 벗기고 안의 것을 이 자리에 둔다.
                flush(loose, out);
                out.addAll(blocks(element.childNodes(), cell, inTable, run, depth + 1));
            } else {
                inline(element, loose.current(), loose, run, depth + 1, false);
            }
        }
        flush(loose, out);
        return out;
    }

    private static String headingTag(String tag) {
        return switch (tag) {
            case "h1", "h2" -> "h2";
            case "h3" -> "h3";
            case "p" -> "p";
            default -> "h4";
        };
    }

    private static void flush(Paragraph paragraph, List<HtmlNode> out) {
        paragraph.finish(out, false);
    }

    private void textBlock(String tag, Element source, List<HtmlNode> out, Run run, int depth) {
        double threshold = tag.equals("h2") || tag.equals("h3") ? ColorContrast.LARGE_TEXT : ColorContrast.TEXT;
        Paragraph paragraph = new Paragraph(tag, threshold);
        copyLang(source, paragraph.element);
        for (Node child : source.childNodes()) {
            inline(child, paragraph.current(), paragraph, run, depth + 1, false);
        }
        paragraph.finish(out, true);
    }

    /**
     * 글자가 놓이는 블록 하나(문단이나 제목)를 짓는 중간 상태. 문단 안에서 만난 이미지는 문단 뒤로 뺀다(이미지는 블록이다).
     */
    private static final class Paragraph {

        private final String tag;

        private final double threshold;

        private HtmlElement element;

        private final List<HtmlElement> hoisted = new ArrayList<>();

        private Paragraph(String tag, double threshold) {
            this.tag = tag;
            this.threshold = threshold;
            this.element = new HtmlElement(tag);
        }

        private HtmlElement current() {
            return element;
        }

        private boolean isEmpty() {
            return element.children()
                    .isEmpty() && hoisted.isEmpty();
        }

        private void addText(String text) {
            appendText(element, text);
        }

        /**
         * 지은 블록을 내보내고 비운다.
         *
         * @param keepEmpty
         *            글자가 없어도 내보낼지. 입력에 있던 빈 문단은 남기고, 흩어진 글자를 모으던 문단은 비었으면 버린다
         */
        private void finish(List<HtmlNode> out, boolean keepEmpty) {
            trimEdges(element);
            if (keepEmpty || !element.children()
                    .isEmpty()) {
                // 이미지만 있던 문단은 이미지로 바뀐다.
                if (!(element.children()
                        .isEmpty() && !hoisted.isEmpty())) {
                    out.add(element);
                }
            }
            out.addAll(hoisted);
            hoisted.clear();
            element = new HtmlElement(tag);
        }
    }

    // ---- 글자 꾸밈 ----

    private void inline(Node node, HtmlElement target, Paragraph paragraph, Run run, int depth, boolean inLink) {
        if (node instanceof TextNode text) {
            appendText(target, collapse(text.getWholeText()));
            return;
        }
        if (!(node instanceof Element element)) {
            return;
        }
        String tag = element.normalName();
        if (DROPPED.contains(tag) || hidden(element)) {
            return;
        }
        if (depth >= MAX_DEPTH) {
            appendText(target, collapse(element.text()));
            return;
        }
        if (tag.equals("br")) {
            target.add(new HtmlElement("br"));
            return;
        }
        if (tag.equals("img")) {
            HtmlElement image = image(element, run);
            if (image != null) {
                paragraph.hoisted.add(image);
            }
            return;
        }
        HtmlElement wrapper = null;
        boolean link = inLink;
        if (tag.equals("strong") || (tag.equals("b") && !NORMAL_WEIGHT.matcher(element.attr("style"))
                .find())) {
            wrapper = new HtmlElement("strong");
        } else if (tag.equals("em") || tag.equals("i")) {
            wrapper = new HtmlElement("em");
        } else if (tag.equals("a") && !inLink) {
            wrapper = link(element);
            link = wrapper != null;
        } else if (tag.equals("span")) {
            wrapper = span(element, paragraph.threshold, run);
        }
        HtmlElement into = wrapper == null ? target : innermost(wrapper);
        if (wrapper == null && element.isBlock() && !target.children()
                .isEmpty()) {
            // 글자 사이에 낀 블록은 벗기되 앞뒤 글자가 붙지 않게 한 칸 띈다.
            appendText(target, " ");
        }
        for (Node child : element.childNodes()) {
            inline(child, into, paragraph, run, depth + 1, link);
        }
        if (wrapper != null && !innermost(wrapper).children()
                .isEmpty()) {
            target.add(wrapper);
        }
    }

    private static HtmlElement innermost(HtmlElement wrapper) {
        HtmlElement current = wrapper;
        while (current.children()
                .size() == 1
                && current.children()
                        .get(0) instanceof HtmlElement nested
                && nested.tag()
                        .equals("span")
                && current.tag()
                        .equals("span")
                && current.attribute("lang") != null && nested.attribute(COLOR_ATTRIBUTE) != null) {
            current = nested;
        }
        return current;
    }

    private static @Nullable HtmlElement link(Element source) {
        String href = source.attr("href")
                .strip();
        if (!HREF.matcher(href)
                .matches()) {
            return null;
        }
        boolean newWindow = source.attr("target")
                .equals("_blank");
        HtmlElement link = new HtmlElement("a");
        for (Attribute attribute : source.attributes()) {
            String name = attribute.getKey()
                    .toLowerCase(Locale.ROOT);
            if (name.equals("href")) {
                link.attribute("href", href);
            } else if (name.equals("target") && newWindow) {
                link.attribute("target", "_blank");
            } else if (name.equals("rel") && newWindow) {
                link.attribute("rel", "noopener noreferrer");
            }
        }
        if (newWindow && link.attribute("rel") == null) {
            // 새 창 링크에는 언제나 rel을 붙인다(연 창이 이 창을 조종하지 못하게).
            link.attribute("rel", "noopener noreferrer");
        }
        return link;
    }

    /**
     * {@code span}은 언어 표시나 글자 색 가운데 하나만 갖는다. 둘 다 있으면 언어를 바깥에, 색을 안에 둔다. 어느 것도 아니면 벗긴다.
     */
    private @Nullable HtmlElement span(Element source, double threshold, Run run) {
        HtmlElement language = null;
        String lang = source.attr("lang");
        if (LANG.matcher(lang)
                .matches()) {
            language = new HtmlElement("span").attribute("lang", lang);
        }
        HtmlElement colored = null;
        if (source.hasAttr(COLOR_ATTRIBUTE)) {
            String color = source.attr(COLOR_ATTRIBUTE);
            if (ColorContrast.isHex(color)) {
                if (ColorContrast.contrast(color, lightBackground) >= threshold) {
                    colored = new HtmlElement("span").attribute(COLOR_ATTRIBUTE, color);
                } else {
                    run.issue(HtmlIssue.LOW_CONTRAST_COLOR);
                }
            }
        }
        if (language != null && colored != null) {
            return language.add(colored);
        }
        return language != null ? language : colored;
    }

    // ---- 목록 ----

    private @Nullable HtmlElement list(Element source, boolean cell, boolean inTable, Run run, int depth) {
        HtmlElement list = new HtmlElement(source.normalName());
        for (Attribute attribute : source.attributes()) {
            String name = attribute.getKey()
                    .toLowerCase(Locale.ROOT);
            if (name.equals("lang") && LANG.matcher(attribute.getValue())
                    .matches()) {
                list.attribute("lang", attribute.getValue());
            } else if (name.equals("start") && list.tag()
                    .equals("ol")
                    && START.matcher(attribute.getValue())
                            .matches()) {
                list.attribute("start", attribute.getValue());
            }
        }
        List<Node> stray = new ArrayList<>();
        for (Node child : source.childNodes()) {
            if (child instanceof Element element && element.normalName()
                    .equals("li")) {
                addItem(list, stray, cell, inTable, run, depth);
                stray = new ArrayList<>();
                addItem(list, element.childNodes(), cell, inTable, run, depth);
            } else {
                // 항목 밖에 놓인 것(워드가 목록 안에 바로 넣은 하위 목록 등)은 항목으로 감싼다.
                stray.add(child);
            }
        }
        addItem(list, stray, cell, inTable, run, depth);
        return list.children()
                .isEmpty() ? null : list;
    }

    private void addItem(HtmlElement list, List<Node> content, boolean cell, boolean inTable, Run run, int depth) {
        if (content.isEmpty()) {
            return;
        }
        List<HtmlNode> children = blocks(content, cell, inTable, run, depth + 1);
        if (children.isEmpty()) {
            if (content.stream()
                    .noneMatch(node -> node instanceof Element)) {
                // 항목 사이의 빈칸일 뿐이다.
                return;
            }
            children = List.of(new HtmlElement("p"));
        }
        HtmlElement item = new HtmlElement("li");
        item.children()
                .addAll(children);
        list.add(item);
    }

    // ---- 표 ----

    private @Nullable HtmlElement table(Element source, Run run, int depth) {
        String title = "";
        String summary = "";
        List<Element> rows = new ArrayList<>();
        for (Element child : source.children()) {
            String tag = child.normalName();
            if (tag.equals("caption")) {
                Element summarySpan = child.selectFirst("[" + TABLE_SUMMARY + "]");
                Element titleSpan = child.selectFirst("[" + TABLE_TITLE + "]");
                if (summarySpan != null) {
                    summary = label(summarySpan);
                }
                if (titleSpan != null) {
                    title = label(titleSpan);
                } else {
                    Element copy = child.clone();
                    copy.select("[" + TABLE_SUMMARY + "]")
                            .remove();
                    title = label(copy);
                }
            } else if (tag.equals("thead") || tag.equals("tbody") || tag.equals("tfoot")) {
                for (Element row : child.children()) {
                    if (row.normalName()
                            .equals("tr")) {
                        rows.add(row);
                    }
                }
            } else if (tag.equals("tr")) {
                rows.add(child);
            }
        }
        HtmlElement body = new HtmlElement("tbody");
        boolean hasHeader = false;
        // 행 병합한 칸과 그 칸이 걸친 원본 행의 범위. 칸 없는 행을 버릴 때 그 행에 걸친 칸의 병합 값을 줄인다
        List<SpanningCell> spanning = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            Element row = rows.get(rowIndex);
            HtmlElement cleanRow = new HtmlElement("tr");
            for (Element cell : row.children()) {
                String tag = cell.normalName();
                if (!tag.equals("th") && !tag.equals("td")) {
                    continue;
                }
                HtmlElement cleanCell = new HtmlElement(tag);
                for (Attribute attribute : cell.attributes()) {
                    String name = attribute.getKey()
                            .toLowerCase(Locale.ROOT);
                    if ((name.equals("colspan") || name.equals("rowspan")) && SPAN.matcher(attribute.getValue())
                            .matches()) {
                        cleanCell.attribute(name, attribute.getValue());
                    }
                }
                List<HtmlNode> content = blocks(cell.childNodes(), true, true, run, depth + 1);
                if (content.isEmpty()) {
                    content = List.of(new HtmlElement("p"));
                }
                cleanCell.children()
                        .addAll(content);
                cleanRow.add(cleanCell);
                hasHeader = hasHeader || tag.equals("th");
                int rowSpan = spanOf(cleanCell, "rowspan");
                if (rowSpan > 1) {
                    spanning.add(new SpanningCell(cleanCell, rowIndex, rowIndex + rowSpan));
                }
            }
            if (!cleanRow.children()
                    .isEmpty()) {
                body.add(cleanRow);
                continue;
            }
            // 칸 없는 행(워드·한글의 표: 위 칸들이 모두 걸친 행)은 버린다. 그 행에 걸친 칸의 행 병합을 하나씩 줄여야
            // 다음 행의 칸이 옆으로 밀리지 않는다
            for (SpanningCell cell : spanning) {
                if (cell.firstRow() < rowIndex && rowIndex < cell.endRow()) {
                    writeSpan(cell.element(), "rowspan", spanOf(cell.element(), "rowspan") - 1);
                }
            }
        }
        if (body.children()
                .isEmpty()) {
            return null;
        }
        if (title.isEmpty()) {
            run.issue(HtmlIssue.TABLE_WITHOUT_TITLE);
        }
        if (!hasHeader) {
            run.issue(HtmlIssue.TABLE_WITHOUT_HEADER);
        }
        if (!fitSpans(body)) {
            run.issue(HtmlIssue.TABLE_TOO_LARGE);
        }
        HtmlElement caption = new HtmlElement("caption");
        caption.add(new HtmlElement("span").attribute(TABLE_TITLE, "")
                .text(title));
        if (!summary.isEmpty()) {
            caption.add(new HtmlElement("span").attribute(TABLE_SUMMARY, "")
                    .text(summary));
        }
        return new HtmlElement("table").add(caption)
                .add(body);
    }

    /**
     * 표의 병합 값을 표의 크기에 맞춘다. 행 병합은 남은 행 수까지로 자르고, 열 병합은 열 상한까지로 자른다. 출력 단계가 병합한 칸이 차지하는 자리를 하나씩 세므로, 표보다 큰 병합 값을 그대로 두면 칸
     * 몇 개로 메모리를 다 쓰게 할 수 있다.
     *
     * @return 표가 상한 안이면 {@code true}. 행·열·칸 수가 상한을 넘거나 열 병합을 상한 때문에 잘랐으면 {@code false}
     */
    private static boolean fitSpans(HtmlElement body) {
        List<HtmlElement> rows = new ArrayList<>();
        int cellCount = 0;
        for (HtmlNode node : body.children()) {
            if (node instanceof HtmlElement row) {
                rows.add(row);
                cellCount += row.children()
                        .size();
            }
        }
        boolean fits = rows.size() <= MAX_TABLE_ROWS && cellCount <= MAX_TABLE_CELLS;
        // 열마다 "아래로 몇 행 더 차지하는지". 상한을 넘는 표도 병합 값은 자른다(검사할 행과 칸만 상한까지 본다)
        int[] carried = new int[MAX_TABLE_COLUMNS];
        int rowCount = Math.min(rows.size(), MAX_TABLE_ROWS);
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            int column = 0;
            for (HtmlNode node : rows.get(rowIndex)
                    .children()) {
                if (!(node instanceof HtmlElement cell)) {
                    continue;
                }
                while (column < MAX_TABLE_COLUMNS && carried[column] > 0) {
                    column++;
                }
                int rowSpan = Math.min(spanOf(cell, "rowspan"), Math.max(1, rowCount - rowIndex));
                int columnSpan = spanOf(cell, "colspan");
                if (column + columnSpan > MAX_TABLE_COLUMNS) {
                    fits = false;
                    columnSpan = Math.max(1, MAX_TABLE_COLUMNS - column);
                }
                writeSpan(cell, "rowspan", rowSpan);
                writeSpan(cell, "colspan", columnSpan);
                for (int offset = 0; offset < columnSpan && column + offset < MAX_TABLE_COLUMNS; offset++) {
                    carried[column + offset] = rowSpan;
                }
                column += columnSpan;
            }
            for (int index = 0; index < carried.length; index++) {
                if (carried[index] > 0) {
                    carried[index]--;
                }
            }
        }
        return fits;
    }

    /** 행 병합한 칸과 그 칸이 걸친 원본 행의 범위({@code firstRow} 이상 {@code endRow} 미만). */
    private record SpanningCell(HtmlElement element, int firstRow, int endRow) {
    }

    private static int spanOf(HtmlElement cell, String name) {
        String value = cell.attribute(name);
        return value == null ? 1 : Integer.parseInt(value);
    }

    /** 병합 값을 적는다. 1이면 속성을 두지 않는다(에디터의 저장본과 같은 모양). */
    private static void writeSpan(HtmlElement cell, String name, int value) {
        if (value <= 1) {
            cell.attributes()
                    .remove(name);
        } else {
            cell.attribute(name, Integer.toString(value));
        }
    }

    // ---- 이미지, 동영상 ----

    private static @Nullable HtmlElement image(Element source, Run run) {
        String fileId = source.attr(FILE_ATTRIBUTE);
        if (!FILE_ID.matcher(fileId)
                .matches()) {
            run.droppedImages++;
            return null;
        }
        run.fileIds.add(fileId);
        return new HtmlElement("img").attribute(FILE_ATTRIBUTE, fileId);
    }

    private HtmlElement video(Element source, boolean cell, Run run) {
        String transcript = transcript(source);
        String provider = source.attr(VIDEO);
        String videoId = source.attr(VIDEO_ID);
        String captions = source.attr(CAPTIONS);
        boolean wellFormed = VideoProvider.isProviderId(provider) && VideoProvider.isVideoId(videoId)
                && (captions.equals("true") || captions.equals("false"));
        boolean allowed = wellFormed && videoProviders.find(provider)
                .isPresent();
        if (cell) {
            // 표 칸 안의 동영상은 저장을 막는다(출처·모양과 관계없이). 에디터는 동영상을 표 뒤로 옮긴다. 조용히 빼면 동영상이 사라진 줄 모른다.
            run.issue(HtmlIssue.VIDEO_IN_TABLE_CELL);
        } else if (!allowed && wellFormed) {
            run.issue(HtmlIssue.VIDEO_NOT_ALLOWED);
        }
        if (!allowed || cell) {
            // 동영상은 빼고 대본은 글자로 남긴다.
            HtmlElement paragraph = new HtmlElement("p");
            if (!transcript.isEmpty()) {
                paragraph.text(collapse(transcript));
            }
            return paragraph;
        }
        HtmlElement video = new HtmlElement("div").attribute(VIDEO, provider)
                .attribute(VIDEO_ID, videoId);
        // 제목. 한 줄 글자로 맞춘다. 없거나 너무 길면 지어내지 않고 알린다
        String title = stripTrailingSpaces(stripLeadingSpaces(collapse(source.attr(VIDEO_TITLE))));
        if (title.isEmpty()) {
            run.issue(HtmlIssue.VIDEO_WITHOUT_TITLE);
        } else if (title.codePointCount(0, title.length()) > MAX_VIDEO_TITLE) {
            run.issue(HtmlIssue.VIDEO_TITLE_TOO_LONG);
        }
        if (!title.isEmpty()) {
            video.attribute(VIDEO_TITLE, title);
        }
        // 소리와 자막·대본 (WCAG 1.2.1·1.2.2, KWCAG 5.2.1)
        String sound = source.attr(SOUND);
        if (SOUNDS.contains(sound)) {
            video.attribute(SOUND, sound);
        } else {
            run.issue(HtmlIssue.VIDEO_WITHOUT_SOUND_CHOICE);
        }
        video.attribute(CAPTIONS, captions);
        if (sound.equals("speech") && !captions.equals("true")) {
            run.issue(HtmlIssue.VIDEO_WITHOUT_CAPTIONS);
        }
        // 화면 해설 (WCAG 1.2.5). 소리 없는 동영상은 대본이 화면 설명이라 고르지 않는다: 온 값은 쓰지 않는다
        String description = source.attr(DESCRIPTION);
        Set<String> choices = DESCRIPTIONS.get(sound);
        if (choices != null) {
            if (choices.contains(description)) {
                video.attribute(DESCRIPTION, description);
                if (description.equals("separate")) {
                    describedVersion(source, video, provider, videoId, run);
                }
            } else {
                run.issue(HtmlIssue.VIDEO_WITHOUT_DESCRIPTION_CHOICE);
            }
        }
        // 대본(화면 설명)이 있어야 하는 것: 음악·효과음만 있거나 소리가 없는 동영상, 한 사람이 화면을 보고 말하기만 하는 동영상(talking-head)
        boolean talkingHead = choices != null && description.equals("talking-head");
        boolean needsTranscript = sound.equals("music") || sound.equals("none") || talkingHead;
        if (needsTranscript && transcript.isEmpty()) {
            run.issue(HtmlIssue.VIDEO_WITHOUT_TRANSCRIPT);
        }
        if (!transcript.isEmpty()) {
            video.text(transcript);
        }
        return video;
    }

    /**
     * 화면 해설을 넣은 별도의 동영상({@code separate}). 본 동영상과 같은 출처 목록에서 출처 + id로 받는다. 본 동영상과 같은 영상이면 해설이 소리에 들어 있다는
     * 선택지({@code in-audio})를 골라야 하므로 문제로 알린다.
     */
    private void describedVersion(Element source, HtmlElement video, String provider, String videoId, Run run) {
        String describedProvider = source.attr(DESCRIBED_VIDEO);
        String describedId = source.attr(DESCRIBED_ID);
        boolean valid = VideoProvider.isProviderId(describedProvider) && VideoProvider.isVideoId(describedId)
                && videoProviders.find(describedProvider)
                        .isPresent();
        if (!valid) {
            run.issue(HtmlIssue.VIDEO_DESCRIBED_VERSION_INVALID);
            return;
        }
        if (describedProvider.equals(provider) && describedId.equals(videoId)) {
            run.issue(HtmlIssue.VIDEO_DESCRIBED_VERSION_SAME);
        }
        video.attribute(DESCRIBED_VIDEO, describedProvider)
                .attribute(DESCRIBED_ID, describedId);
        String describedCaptions = source.attr(DESCRIBED_CAPTIONS);
        video.attribute(DESCRIBED_CAPTIONS, describedCaptions.equals("true") ? "true" : "false");
        if (!describedCaptions.equals("true")) {
            run.issue(HtmlIssue.VIDEO_DESCRIBED_WITHOUT_CAPTIONS);
        }
    }

    // ---- 도우미 ----

    private static void copyLang(Element source, HtmlElement target) {
        String lang = source.attr("lang");
        if (LANG.matcher(lang)
                .matches()) {
            target.attribute("lang", lang);
        }
    }

    /**
     * 표 제목·요약처럼 한 줄로 쓰는 글자. 이어진 빈칸과 줄바꿈은 한 칸으로, 앞뒤의 빈칸은 뗀다. 줄바꿈 없는 공백(U+00A0)은 문단에서와 같이 사용자가 넣은 글자라 그대로 둔다
     * ({@code Element.text()}는 이것까지 보통 칸으로 바꾸므로 쓰지 않는다).
     */
    private static String label(Element source) {
        return stripTrailingSpaces(stripLeadingSpaces(collapse(source.wholeText())));
    }

    /**
     * 동영상의 대본. 여러 줄을 받는 입력란에서 온 글자라 <b>줄바꿈과 빈칸을 그대로 둔다</b>(줄 나눔이 대본의 구조다). 줄 끝 글자만 {@code \n}으로 맞추고 앞뒤의 빈칸과 빈 줄을 뗀다. 안에
     * 태그가 있었으면 글자만 남는다.
     */
    private static String transcript(Element source) {
        String text = LINE_END.matcher(source.wholeText())
                .replaceAll("\n");
        return EDGE_WHITESPACE.matcher(text)
                .replaceAll("");
    }

    private static boolean hidden(Element element) {
        return element.hasAttr("hidden") || HIDDEN_STYLE.matcher(element.attr("style"))
                .find();
    }

    private static String collapse(String text) {
        return WHITESPACE.matcher(text)
                .replaceAll(" ");
    }

    /** 글자를 붙인다. 바로 앞이 글자면 하나로 잇고, 빈칸이 겹치면 하나만 둔다. */
    private static void appendText(HtmlElement target, String text) {
        if (text.isEmpty()) {
            return;
        }
        List<HtmlNode> children = target.children();
        if (!children.isEmpty() && children.get(children.size() - 1) instanceof HtmlText previous) {
            String joined = previous.text()
                    .endsWith(" ") && text.startsWith(" ")
                            ? previous.text() + text.substring(1)
                            : previous.text() + text;
            children.set(children.size() - 1, new HtmlText(joined));
        } else {
            children.add(new HtmlText(text));
        }
    }

    /** 블록의 처음과 끝에 놓인 빈칸을 뗀다(화면에서도 보이지 않는 빈칸이다). */
    private static void trimEdges(HtmlElement block) {
        List<HtmlNode> children = block.children();
        if (!children.isEmpty() && children.get(0) instanceof HtmlText first) {
            String stripped = stripLeadingSpaces(first.text());
            if (stripped.isEmpty()) {
                children.remove(0);
            } else {
                children.set(0, new HtmlText(stripped));
            }
        }
        if (!children.isEmpty() && children.get(children.size() - 1) instanceof HtmlText last) {
            String stripped = stripTrailingSpaces(last.text());
            if (stripped.isEmpty()) {
                children.remove(children.size() - 1);
            } else {
                children.set(children.size() - 1, new HtmlText(stripped));
            }
        }
    }

    // 줄바꿈 없는 공백(U+00A0)은 사용자가 넣은 빈칸이라 떼지 않는다. String.strip()은 쓰지 않는다.
    private static String stripLeadingSpaces(String text) {
        int start = 0;
        while (start < text.length() && text.charAt(start) == ' ') {
            start++;
        }
        return text.substring(start);
    }

    private static String stripTrailingSpaces(String text) {
        int end = text.length();
        while (end > 0 && text.charAt(end - 1) == ' ') {
            end--;
        }
        return text.substring(0, end);
    }
}
