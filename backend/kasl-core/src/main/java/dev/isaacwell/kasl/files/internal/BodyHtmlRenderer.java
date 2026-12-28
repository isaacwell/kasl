package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.html.VideoProvider;
import dev.isaacwell.kasl.html.VideoProviders;
import dev.isaacwell.kasl.html.internal.ColorContrast;
import dev.isaacwell.kasl.html.internal.HtmlCleaner;
import dev.isaacwell.kasl.html.internal.HtmlElement;
import dev.isaacwell.kasl.html.internal.HtmlNode;
import dev.isaacwell.kasl.html.internal.HtmlWriter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 본문 출력 함수의 구현. 설명은 {@code HtmlBodies.render}에 있다.
 *
 * <p>
 * 저장본을 정화기로 다시 읽어 노드 트리로 만든 뒤, 이미지·글자 색·표·새 창 링크·동영상 노드를 화면용으로 바꿔 쓴다. 여기서 더하는 속성({@code src}, {@code style},
 * {@code id}, {@code headers} 등)의 값은 모두 서버가 만든 것이다: 주소는 저장 경로에서, 색은 {@code #rrggbb}로 검증된 값에서, {@code id}는 소유자와 순번에서
 * 나온다.
 */
public class BodyHtmlRenderer {

    /** 회원이 쓴 글의 바깥 링크에 붙이는 값. */
    private static final String MEMBER_REL = "ugc nofollow noopener";

    private final HtmlCleaner cleaner;

    private final FileRepository repository;

    private final MediaUrls mediaUrls;

    private final ImageSlots slots;

    private final VideoProviders videoProviders;

    private final MessageSource messages;

    private final boolean darkMode;

    private final String darkBackground;

    /**
     * @param darkMode
     *            공개 화면의 다크 모드를 켠 사이트인지. 켰으면 어두운 테마용 글자 색도 낸다
     * @param darkBackground
     *            어두운 테마의 본문 배경
     */
    public BodyHtmlRenderer(HtmlCleaner cleaner, FileRepository repository, MediaUrls mediaUrls, ImageSlots slots,
            VideoProviders videoProviders, MessageSource messages, boolean darkMode, String darkBackground) {
        this.cleaner = cleaner;
        this.repository = repository;
        this.mediaUrls = mediaUrls;
        this.slots = slots;
        this.videoProviders = videoProviders;
        this.messages = messages;
        this.darkMode = darkMode;
        this.darkBackground = darkBackground.toLowerCase(Locale.ROOT);
    }

    /** 출력본을 보는 사람. */
    public enum Audience {

        /** 공개 화면: 공개된 이미지만 공개 주소로. */
        PUBLIC,

        /** 관리자 미리보기: 모든 이미지를 서명된 임시 주소로. */
        PREVIEW,

        /** 회원이 쓴 글을 보는 사람: 공개된 이미지는 공개 주소로, 비공개는 서명된 임시 주소로. 바깥 링크에 {@code ugc}를 붙인다. */
        MEMBER
    }

    /**
     * 저장본을 글자만의 글로 바꾼다({@code HtmlBodies.reviewText}, {@code HtmlBodies.exposureText}).
     *
     * @param locale
     *            붙이는 말의 언어. {@code null}이면 붙이는 말과 주소 없이 쓴 사람의 글자만
     */
    public String text(Owner owner, String role, String storedHtml, @Nullable Locale locale) {
        if (storedHtml.isBlank()) {
            return "";
        }
        Map<String, FileLink> links = new HashMap<>();
        for (FileLink link : repository.links(owner, role)) {
            links.put(link.file()
                    .id(), link);
        }
        return new BodyTextWriter(links, videoProviders, messages, locale).write(cleaner.clean(storedHtml)
                .nodes());
    }

    /** 저장본을 정화해 화면용으로 다시 지은 출력본({@code HtmlBodies.render} 등). */
    public RenderedHtml render(Owner owner, String role, String storedHtml, Locale locale, Audience audience) {
        if (storedHtml.isBlank()) {
            return RenderedHtml.empty();
        }
        HtmlCleaner.Cleaned cleaned = cleaner.clean(storedHtml);
        Map<String, FileLink> links = new HashMap<>();
        for (FileLink link : repository.links(owner, role)) {
            links.put(link.file()
                    .id(), link);
        }
        Pass pass = new Pass(owner, locale, audience, links, repository.variantsByPublicIds(links.keySet()));
        return RenderedHtml.ofSanitized(HtmlWriter.write(pass.transform(cleaned.nodes(), ColorContrast.TEXT)));
    }

    /** 출력 한 번의 상태. */
    private final class Pass {

        private final Owner owner;

        private final Locale locale;

        private final Audience audience;

        private final Map<String, FileLink> links;

        private final Map<String, List<FileVariant>> variants;

        private int tables;

        /** 이 글의 표들에 쓴 {@code headers}의 id 수. */
        private int headerReferences;

        private int videos;

        private int untitledVideos;

        private Pass(Owner owner, Locale locale, Audience audience, Map<String, FileLink> links,
                Map<String, List<FileVariant>> variants) {
            this.owner = owner;
            this.locale = locale;
            this.audience = audience;
            this.links = links;
            this.variants = variants;
        }

        private List<HtmlNode> transform(List<HtmlNode> nodes, double threshold) {
            List<HtmlNode> out = new ArrayList<>();
            for (HtmlNode node : nodes) {
                if (node instanceof HtmlElement element) {
                    out.addAll(transform(element, threshold));
                } else {
                    out.add(node);
                }
            }
            return out;
        }

        private List<HtmlNode> transform(HtmlElement element, double threshold) {
            String tag = element.tag();
            if (tag.equals("img")) {
                return image(element);
            }
            if (tag.equals("div")) {
                return List.of(video(element));
            }
            double inner = tag.equals("h2") || tag.equals("h3") ? ColorContrast.LARGE_TEXT : threshold;
            HtmlElement copy = new HtmlElement(tag);
            copy.attributes()
                    .putAll(element.attributes());
            copy.children()
                    .addAll(transform(element.children(), inner));
            String color = element.attribute("data-kasl-color");
            if (tag.equals("span") && color != null) {
                String style = "--kasl-text-light:" + color;
                if (darkMode) {
                    style += ";--kasl-text-dark:" + ColorContrast.adjustForDark(color, inner, darkBackground);
                }
                copy.attribute("style", style);
            } else if (tag.equals("a")) {
                markExternal(copy);
                if ("_blank".equals(element.attribute("target"))) {
                    copy.add(new HtmlElement("span").attribute("data-kasl-new-window", "")
                            .text(" (" + message("kasl.html.new-window") + ")"));
                }
            } else if (tag.equals("table")) {
                tables++;
                headerReferences += tableHeaders(copy, "kasl-" + owner.type() + "-" + owner.id() + "-t" + tables,
                        MAX_HEADERS_PER_BODY - headerReferences);
            }
            return List.of(copy);
        }

        /**
         * 회원이 쓴 글의 바깥 링크({@code http(s)})에 {@code rel="ugc nofollow noopener"}를 붙인다: 검색 엔진이 사이트의 추천으로 세지 않아 광고 글로 검색
         * 순위를 올릴 수 없다. 새 창 링크의 {@code noreferrer}는 그대로 둔다.
         */
        private void markExternal(HtmlElement link) {
            String href = link.attribute("href");
            if (audience != Audience.MEMBER || href == null || !href.regionMatches(true, 0, "http", 0, 4)) {
                return;
            }
            link.attribute("rel", link.attribute("rel") == null ? MEMBER_REL : MEMBER_REL + " noreferrer");
        }

        // ---- 이미지 ----

        private List<HtmlNode> image(HtmlElement element) {
            FileLink link = links.get(element.attribute("data-kasl-file"));
            if (link == null) {
                return List.of();
            }
            StoredFile file = link.file();
            Integer width = file.width();
            Integer height = file.height();
            if (file.kind() != FileKind.IMAGE || file.quarantined() || width == null || height == null) {
                return List.of();
            }
            boolean described = link.altState() == AltState.DESCRIBED || link.altState() == AltState.DECORATIVE;
            if (audience == Audience.PUBLIC && (!described || file.visibility() != FileVisibility.PUBLIC)) {
                return List.of();
            }
            boolean signed = audience == Audience.PREVIEW || file.visibility() != FileVisibility.PUBLIC;
            List<Candidate> candidates = new ArrayList<>();
            for (FileVariant variant : variants.getOrDefault(file.id(), List.of())) {
                if (!variant.name()
                        .isEmpty()
                        && variant.name()
                                .chars()
                                .allMatch(Character::isDigit)) {
                    candidates.add(new Candidate(variant.width(), url(variant.storageKey(), signed)));
                }
            }
            candidates.add(new Candidate(width, url(file.storageKey(), signed)));
            candidates.sort(Comparator.comparingInt(Candidate::width));
            int displayWidth = slots.find(ImageSlots.CONTENT)
                    .map(slot -> slot.displayWidth())
                    .orElse(width);
            Candidate fallback = candidates.get(candidates.size() - 1);
            for (Candidate candidate : candidates) {
                if (candidate.width() >= displayWidth) {
                    fallback = candidate;
                    break;
                }
            }
            StringBuilder srcset = new StringBuilder();
            for (Candidate candidate : candidates) {
                if (!srcset.isEmpty()) {
                    srcset.append(", ");
                }
                srcset.append(candidate.url())
                        .append(' ')
                        .append(candidate.width())
                        .append('w');
            }
            String alt = link.altState() == AltState.DESCRIBED && link.altText() != null ? link.altText() : "";
            HtmlElement image = new HtmlElement("img").attribute("src", fallback.url())
                    .attribute("srcset", srcset.toString())
                    .attribute("sizes", "(min-width: " + displayWidth + "px) " + displayWidth + "px, 100vw")
                    .attribute("width", Integer.toString(width))
                    .attribute("height", Integer.toString(height))
                    .attribute("alt", alt)
                    .attribute("loading", "lazy")
                    .attribute("decoding", "async");
            List<HtmlNode> out = new ArrayList<>();
            out.add(image);
            String longDescription = link.longDescription();
            if (longDescription != null && !longDescription.isBlank()) {
                HtmlElement details = new HtmlElement("details").attribute("data-kasl-long-description", "");
                details.add(new HtmlElement("summary").text(message("kasl.html.long-description")));
                for (String line : longDescription.lines()
                        .toList()) {
                    if (!line.isBlank()) {
                        details.add(new HtmlElement("p").text(line.strip()));
                    }
                }
                out.add(details);
            }
            return out;
        }

        private String url(String storageKey, boolean signed) {
            return signed
                    ? mediaUrls.signedUrl(storageKey)
                            .url()
                    : mediaUrls.url(storageKey);
        }

        // ---- 동영상 ----

        private HtmlElement video(HtmlElement element) {
            videos++;
            HtmlElement copy = new HtmlElement("div");
            copy.attributes()
                    .putAll(element.attributes());
            String videoId = element.attribute("data-video-id");
            String title = element.attribute("data-title");
            String transcript = element.textContent()
                    .strip();
            String transcriptId = "kasl-" + owner.type() + "-" + owner.id() + "-v" + videos + "-transcript";
            Optional<VideoProvider> provider = videoProviders
                    .find(String.valueOf(element.attribute("data-kasl-video")));
            if (provider.isPresent() && videoId != null && VideoProvider.isVideoId(videoId)) {
                // 제목이 없는 옛 저장본은 "YouTube 동영상 1"처럼 순번으로 구별한다. 다시 저장할 때는 제목을 받는다
                String frameTitle = title;
                if (frameTitle == null || frameTitle.isBlank()) {
                    untitledVideos++;
                    frameTitle = message("kasl.html.video-title", provider.get()
                            .label(), untitledVideos);
                }
                HtmlElement frame = new HtmlElement("iframe").attribute("src", provider.get()
                        .embedUrl(videoId))
                        .attribute("title", frameTitle)
                        .attribute("loading", "lazy")
                        .attribute("referrerpolicy", "strict-origin-when-cross-origin")
                        .attribute("allowfullscreen", "");
                if ("talking-head".equals(element.attribute("data-description")) && !transcript.isEmpty()) {
                    // 한 사람만 말하는 동영상(talking-head)은 대본이 화면의 설명이다. 동영상에서 바로 읽을 수 있게 잇는다 (WCAG 기법 G203)
                    frame.attribute("aria-describedby", transcriptId);
                }
                copy.add(frame);
                HtmlElement described = describedLink(element, frameTitle);
                if (described != null) {
                    copy.add(described);
                }
            }
            if ("music".equals(element.attribute("data-sound"))) {
                copy.add(new HtmlElement("p").attribute("data-kasl-video-note", "")
                        .text(message("kasl.html.video-music-only")));
            }
            if (!transcript.isEmpty()) {
                // 대본은 동영상 바로 아래에 둔다 (KWCAG 5.2.1).
                copy.add(transcript(transcript).attribute("id", transcriptId));
            }
            return copy;
        }

        /** 화면 해설판({@code separate})으로 가는 링크. {@code iframe} 바로 뒤, 대본 앞에 둔다. 같은 창에서 연다. */
        private @Nullable HtmlElement describedLink(HtmlElement element, String title) {
            if (!"separate".equals(element.attribute("data-description"))) {
                return null;
            }
            String describedId = element.attribute("data-described-id");
            Optional<VideoProvider> provider = videoProviders
                    .find(String.valueOf(element.attribute("data-described-video")));
            if (provider.isEmpty() || describedId == null || !VideoProvider.isVideoId(describedId)) {
                return null;
            }
            HtmlElement link = new HtmlElement("a").attribute("href", provider.get()
                    .embedUrl(describedId))
                    .text(message("kasl.html.video-described-link", title));
            markExternal(link);
            return new HtmlElement("p").attribute("data-kasl-described-version", "")
                    .add(link);
        }

        /** 여러 줄 대본: 빈 줄로 나뉜 덩어리는 문단으로, 그 안의 줄바꿈은 줄 나눔으로 낸다. 맨 앞에 "동영상 대본"이라는 이름표를 둔다. */
        private HtmlElement transcript(String transcript) {
            // 이름표가 없으면 본문의 인용문처럼 보인다
            HtmlElement block = new HtmlElement("div").attribute("data-kasl-transcript", "")
                    .add(new HtmlElement("p").add(new HtmlElement("strong").text(message(
                            "kasl.html.video-transcript"))));
            for (String part : transcript.split("\\n[ \\t]*(\\n[ \\t]*)+", -1)) {
                HtmlElement paragraph = new HtmlElement("p");
                String[] lines = part.strip()
                        .split("\\n", -1);
                for (int index = 0; index < lines.length; index++) {
                    if (index > 0) {
                        paragraph.add(new HtmlElement("br"));
                    }
                    paragraph.text(lines[index].strip());
                }
                block.add(paragraph);
            }
            return block;
        }

        private String message(String key, Object... arguments) {
            String found = messages.getMessage(key, arguments, key, locale);
            return found == null ? key : found;
        }
    }

    private record Candidate(int width, String url) {
    }

    // ---- 표의 제목 칸 연결 ----

    /** 내용 칸 하나의 {@code headers}에 적는 제목 칸 id의 상한. 넘는 칸이 있는 표는 {@code scope}만 쓴다. */
    static final int MAX_HEADERS_PER_CELL = 12;

    /**
     * 글 하나의 {@code headers}에 적는 제목 칸 id를 모두 합친 수의 상한. 넘게 만드는 표는 {@code scope}만 쓴다. 표를 여럿 넣은 글의 출력이 저장본의 수십 배로 커지지 않게
     * 한다. 가장 큰 표(칸 2,000개)의 칸마다 제목 칸이 5개씩 걸려도 들어간다.
     */
    static final int MAX_HEADERS_PER_BODY = 10_000;

    /** 표 하나에서 병합한 칸이 차지할 수 있는 자리 수의 상한(행 상한 × 열 상한). */
    private static final int MAX_OCCUPIED = HtmlCleaner.MAX_TABLE_ROWS * HtmlCleaner.MAX_TABLE_COLUMNS;

    private record Cell(HtmlElement element, int row, int column, int rowSpan, int columnSpan) {

        private boolean header() {
            return element.tag()
                    .equals("th");
        }
    }

    /**
     * 병합한 칸이 있는 표는 제목 칸에 {@code id}, 내용 칸에 {@code headers}를 넣는다(위쪽에서 같은 열에 걸친 제목 칸과 왼쪽에서 같은 행에 걸친 제목 칸). 병합이 없는 표는 제목
     * 칸에 {@code scope}만 넣는다 (KWCAG 5.3.1).
     *
     * @param budget
     *            {@code headers}에 더 적을 수 있는 id의 수. 이 표가 이보다 많이 쓰면 {@code scope}만 넣는다
     * @return {@code headers}에 적은 id의 수
     */
    static int tableHeaders(HtmlElement table, String idPrefix, int budget) {
        List<Cell> cells = new ArrayList<>();
        Set<Long> occupied = new HashSet<>();
        boolean merged = false;
        // 정화 단계가 표의 크기와 병합 값을 상한 안으로 맞춘다. 그 전에 저장된 본문이 상한을 넘으면 여기서 그만둔다:
        // 병합한 칸이 차지하는 자리를 하나씩 세므로 큰 병합 값을 그대로 따라가면 메모리를 다 쓴다
        boolean tooLarge = false;
        int rowIndex = 0;
        for (HtmlNode section : table.children()) {
            if (!(section instanceof HtmlElement body) || !body.tag()
                    .equals("tbody")) {
                continue;
            }
            for (HtmlNode rowNode : body.children()) {
                if (!(rowNode instanceof HtmlElement row)) {
                    continue;
                }
                int column = 0;
                for (HtmlNode cellNode : row.children()) {
                    if (!(cellNode instanceof HtmlElement cell)) {
                        continue;
                    }
                    while (occupied.contains(key(rowIndex, column))) {
                        column++;
                    }
                    int rowSpan = span(cell.attribute("rowspan"), HtmlCleaner.MAX_TABLE_ROWS);
                    int columnSpan = span(cell.attribute("colspan"), HtmlCleaner.MAX_TABLE_COLUMNS);
                    merged = merged || rowSpan > 1 || columnSpan > 1;
                    cells.add(new Cell(cell, rowIndex, column, rowSpan, columnSpan));
                    tooLarge = tooLarge || cells.size() > HtmlCleaner.MAX_TABLE_CELLS
                            || occupied.size() + (long) rowSpan * columnSpan > MAX_OCCUPIED;
                    if (!tooLarge) {
                        for (int r = 0; r < rowSpan; r++) {
                            for (int c = 0; c < columnSpan; c++) {
                                occupied.add(key(rowIndex + r, column + c));
                            }
                        }
                    }
                    column += columnSpan;
                }
                rowIndex++;
            }
        }
        if (!merged || tooLarge) {
            scopeOnly(cells);
            return 0;
        }
        // 먼저 칸마다 걸리는 제목 칸을 모은다. 한 칸에라도 상한보다 많이 걸리면 이 표는 headers를 쓰지 않는다:
        // 제목 칸이 많은 표에서 칸마다 id를 줄줄이 적으면 출력이 칸 수의 제곱으로 커지고, 그렇게 긴 headers는 읽어 주는 데도 쓸모가 없다
        List<Cell> headerCells = new ArrayList<>();
        for (Cell cell : cells) {
            if (cell.header()) {
                headerCells.add(cell);
            }
        }
        List<Cell> linkedCells = new ArrayList<>();
        List<List<Integer>> linkedHeaders = new ArrayList<>();
        boolean tooManyHeaders = false;
        int references = 0;
        for (Cell cell : cells) {
            if (cell.header() || tooManyHeaders) {
                continue;
            }
            List<Integer> headers = new ArrayList<>();
            for (int index = 0; index < headerCells.size() && headers.size() <= MAX_HEADERS_PER_CELL; index++) {
                Cell header = headerCells.get(index);
                boolean above = header.row() + header.rowSpan() <= cell.row()
                        && overlaps(header.column(), header.columnSpan(), cell.column(), cell.columnSpan());
                boolean left = header.column() + header.columnSpan() <= cell.column()
                        && overlaps(header.row(), header.rowSpan(), cell.row(), cell.rowSpan());
                if (above || left) {
                    headers.add(index + 1);
                }
            }
            references += headers.size();
            tooManyHeaders = headers.size() > MAX_HEADERS_PER_CELL || references > budget;
            linkedCells.add(cell);
            linkedHeaders.add(headers);
        }
        if (tooManyHeaders) {
            scopeOnly(cells);
            return 0;
        }
        for (int index = 0; index < headerCells.size(); index++) {
            headerCells.get(index)
                    .element()
                    .attribute("id", idPrefix + "-h" + (index + 1));
        }
        for (int index = 0; index < linkedCells.size(); index++) {
            if (!linkedHeaders.get(index)
                    .isEmpty()) {
                List<String> ids = new ArrayList<>();
                for (Integer sequence : linkedHeaders.get(index)) {
                    ids.add(idPrefix + "-h" + sequence);
                }
                linkedCells.get(index)
                        .element()
                        .attribute("headers", String.join(" ", ids));
            }
        }
        return references;
    }

    /** 제목 칸에 {@code scope}만 붙인다(병합이 없는 표, 상한을 넘는 표). */
    private static void scopeOnly(List<Cell> cells) {
        for (Cell cell : cells) {
            if (cell.header()) {
                cell.element()
                        .attribute("scope", cell.row() == 0 ? "col" : "row");
            }
        }
    }

    private static boolean overlaps(int startA, int lengthA, int startB, int lengthB) {
        return startA < startB + lengthB && startB < startA + lengthA;
    }

    private static long key(int row, int column) {
        return ((long) row << 20) | column;
    }

    private static int span(@Nullable String value, int max) {
        if (value == null) {
            return 1;
        }
        try {
            return Math.max(1, Math.min(max, Integer.parseInt(value)));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
