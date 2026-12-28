package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.html.VideoProvider;
import dev.isaacwell.kasl.html.VideoProviders;
import dev.isaacwell.kasl.html.internal.HtmlElement;
import dev.isaacwell.kasl.html.internal.HtmlNode;
import dev.isaacwell.kasl.html.internal.HtmlText;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 정화한 본문을 글자만의 글로 쓴다. 블록마다 한 줄이고, 목록·인용·표의 구조는 글자로 남긴다.
 */
final class BodyTextWriter {

    private final Map<String, FileLink> links;

    private final VideoProviders videoProviders;

    private final MessageSource messages;

    private final @Nullable Locale locale;

    /**
     * @param links
     *            본문의 이미지 연결(파일 id → 연결)
     * @param locale
     *            붙이는 말의 언어. {@code null}이면 붙이는 말과 주소를 쓰지 않는다. 연락처 링크({@code mailto:}, {@code tel:})의 값은 쓴 사람이 적은 개인정보일
     *            수 있어 쓴다
     */
    BodyTextWriter(Map<String, FileLink> links, VideoProviders videoProviders, MessageSource messages,
            @Nullable Locale locale) {
        this.links = links;
        this.videoProviders = videoProviders;
        this.messages = messages;
        this.locale = locale;
    }

    String write(List<HtmlNode> nodes) {
        return String.join("\n", blocks(nodes));
    }

    private List<String> blocks(List<HtmlNode> nodes) {
        List<String> lines = new ArrayList<>();
        for (HtmlNode node : nodes) {
            if (node instanceof HtmlElement element) {
                lines.addAll(block(element));
            } else if (node instanceof HtmlText text) {
                lines.addAll(lines(text.text()));
            }
        }
        return lines;
    }

    private List<String> block(HtmlElement element) {
        return switch (element.tag()) {
            case "ul", "ol" -> list(element);
            case "blockquote" -> marked(blocks(element.children()), "> ", "> ");
            case "table" -> table(element);
            case "img" -> image(element);
            case "div" -> video(element);
            case "hr" -> List.of();
            default -> lines(inline(element));
        };
    }

    private List<String> list(HtmlElement list) {
        List<String> lines = new ArrayList<>();
        boolean ordered = list.tag()
                .equals("ol");
        // 정화기는 숫자인 start만 남긴다
        String start = list.attribute("start");
        int number = start == null ? 1 : Integer.parseInt(start);
        for (HtmlNode node : list.children()) {
            if (node instanceof HtmlElement item) {
                lines.addAll(marked(blocks(item.children()), ordered ? number + ". " : "- ", "  "));
                number++;
            }
        }
        return lines;
    }

    /** 붙이는 말을 쓰지 않을 때는 목록·인용의 표시도 쓰지 않는다. */
    private List<String> marked(List<String> lines, String first, String rest) {
        if (locale == null) {
            return lines;
        }
        List<String> marked = new ArrayList<>();
        for (String line : lines) {
            marked.add((marked.isEmpty() ? first : rest) + line);
        }
        return marked;
    }

    private List<String> table(HtmlElement table) {
        List<String> lines = new ArrayList<>();
        for (HtmlNode part : table.children()) {
            if (!(part instanceof HtmlElement section)) {
                continue;
            }
            if (section.tag()
                    .equals("caption")) {
                List<String> caption = new ArrayList<>();
                for (HtmlNode node : section.children()) {
                    if (node instanceof HtmlElement text) {
                        caption.add(text.textContent());
                    }
                }
                lines.addAll(labelled("kasl.html.text.table", String.join(" ", caption)));
                continue;
            }
            for (HtmlNode node : section.children()) {
                if (node instanceof HtmlElement row) {
                    List<String> cells = new ArrayList<>();
                    for (HtmlNode cell : row.children()) {
                        if (cell instanceof HtmlElement content) {
                            cells.add(String.join(" ", blocks(content.children())));
                        }
                    }
                    lines.add(String.join(locale == null ? " " : " | ", cells));
                }
            }
        }
        return lines;
    }

    private List<String> image(HtmlElement element) {
        FileLink link = links.get(element.attribute("data-kasl-file"));
        if (link == null) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        String alt = link.altText();
        if (link.altState() == AltState.DESCRIBED && alt != null) {
            lines.addAll(labelled("kasl.html.text.image", alt));
        } else if (locale != null) {
            lines.add(message("kasl.html.text.image-decorative", locale));
        }
        String longDescription = link.longDescription();
        if (longDescription != null) {
            lines.addAll(lines(longDescription));
        }
        return lines;
    }

    private List<String> video(HtmlElement element) {
        String title = element.attribute("data-title");
        List<String> lines = new ArrayList<>(labelled("kasl.html.text.video", title == null ? "" : title));
        if (locale != null) {
            address(lines, element.attribute("data-kasl-video"), element.attribute("data-video-id"));
            address(lines, element.attribute("data-described-video"), element.attribute("data-described-id"));
        }
        lines.addAll(lines(element.textContent()));
        return lines;
    }

    private void address(List<String> lines, @Nullable String provider, @Nullable String id) {
        if (provider != null && id != null && VideoProvider.isVideoId(id)) {
            videoProviders.find(provider)
                    .ifPresent(found -> lines.add(found.embedUrl(id)));
        }
    }

    private List<String> labelled(String key, String text) {
        if (text.isBlank() && locale == null) {
            return List.of();
        }
        return List.of(locale == null ? text : message(key, locale, text));
    }

    private String inline(HtmlElement element) {
        StringBuilder text = new StringBuilder();
        inline(element, text);
        return text.toString();
    }

    private void inline(HtmlElement element, StringBuilder text) {
        for (HtmlNode node : element.children()) {
            if (node instanceof HtmlText leaf) {
                text.append(leaf.text());
            } else if (node instanceof HtmlElement child) {
                if (child.tag()
                        .equals("br")) {
                    text.append('\n');
                    continue;
                }
                int start = text.length();
                inline(child, text);
                String href = child.attribute("href");
                if (href == null) {
                    continue;
                }
                String label = text.substring(start)
                        .strip();
                if (locale == null) {
                    contact(href, label, text);
                } else if (!href.equals(label)) {
                    text.append(" (")
                            .append(href)
                            .append(')');
                }
            }
        }
    }

    /** 연락처 링크의 전화번호나 이메일 주소를 글자 뒤에 쓴다. 링크의 글자에 같은 값이 있으면 쓰지 않는다. */
    private static void contact(String href, String label, StringBuilder text) {
        boolean phone = href.regionMatches(true, 0, "tel:", 0, 4);
        if (!phone && !href.regionMatches(true, 0, "mailto:", 0, 7)) {
            return;
        }
        String value = decode(href.substring(href.indexOf(':') + 1));
        boolean shown = phone
                ? digits(label).contains(digits(value))
                : label.contains(value);
        if (!shown) {
            text.append(' ')
                    .append(value)
                    .append(' ');
        }
    }

    private static String digits(String value) {
        return value.replaceAll("[^0-9]", "");
    }

    /** 주소의 {@code %40} 같은 표기를 글자로 되돌린다. 표기가 잘못됐으면 그대로 둔다. */
    private static String decode(String value) {
        try {
            // URLDecoder는 '+'를 공백으로 바꾸므로(국가 번호의 +82) 먼저 막는다
            return URLDecoder.decode(value.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private static List<String> lines(String text) {
        return text.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .toList();
    }

    private String message(String key, Locale language, Object... arguments) {
        String found = messages.getMessage(key, arguments, key, language);
        return found == null ? key : found;
    }
}
