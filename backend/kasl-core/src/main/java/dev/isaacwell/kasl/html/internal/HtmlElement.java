package dev.isaacwell.kasl.html.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 요소 노드. 속성은 넣은 순서를 지킨다(저장본 → 불러오기 → 저장본이 같아야 한다).
 */
public final class HtmlElement implements HtmlNode {

    private final String tag;

    private final Map<String, String> attributes = new LinkedHashMap<>();

    private final List<HtmlNode> children = new ArrayList<>();

    public HtmlElement(String tag) {
        this.tag = tag;
    }

    public String tag() {
        return tag;
    }

    public Map<String, String> attributes() {
        return attributes;
    }

    public List<HtmlNode> children() {
        return children;
    }

    public @Nullable String attribute(String name) {
        return attributes.get(name);
    }

    public HtmlElement attribute(String name, String value) {
        attributes.put(name, value);
        return this;
    }

    public HtmlElement add(HtmlNode child) {
        children.add(child);
        return this;
    }

    public HtmlElement text(String text) {
        children.add(new HtmlText(text));
        return this;
    }

    /**
     * 이 요소 아래의 글자를 이어 붙인 값.
     */
    public String textContent() {
        StringBuilder text = new StringBuilder();
        collectText(this, text);
        return text.toString();
    }

    private static void collectText(HtmlElement element, StringBuilder text) {
        for (HtmlNode child : element.children) {
            if (child instanceof HtmlText leaf) {
                text.append(leaf.text());
            } else if (child instanceof HtmlElement nested) {
                collectText(nested, text);
            }
        }
    }
}
