package dev.isaacwell.kasl.html.internal;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 노드를 HTML 글자로 쓴다. 브라우저의 직렬화(에디터의 저장본)와 같은 모양이다: 빈 요소({@code br}, {@code hr}, {@code img})는 닫는 태그가 없고, 글자의
 * {@code & < >}와 줄바꿈 없는 공백, 속성 값의 {@code & " < >}를 이스케이프한다.
 */
public final class HtmlWriter {

    private static final Set<String> VOID = Set.of("br", "hr", "img");

    private HtmlWriter() {
    }

    public static String write(List<? extends HtmlNode> nodes) {
        StringBuilder out = new StringBuilder();
        for (HtmlNode node : nodes) {
            write(node, out);
        }
        return out.toString();
    }

    private static void write(HtmlNode node, StringBuilder out) {
        if (node instanceof HtmlText text) {
            escape(text.text(), false, out);
            return;
        }
        HtmlElement element = (HtmlElement) node;
        out.append('<')
                .append(element.tag());
        for (Map.Entry<String, String> attribute : element.attributes()
                .entrySet()) {
            out.append(' ')
                    .append(attribute.getKey())
                    .append("=\"");
            escape(attribute.getValue(), true, out);
            out.append('"');
        }
        out.append('>');
        if (VOID.contains(element.tag())) {
            return;
        }
        for (HtmlNode child : element.children()) {
            write(child, out);
        }
        out.append("</")
                .append(element.tag())
                .append('>');
    }

    private static void escape(String value, boolean attribute, StringBuilder out) {
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '\u00a0' -> out.append("&nbsp;");
                case '"' -> out.append(attribute ? "&quot;" : "\"");
                default -> out.append(character);
            }
        }
    }
}
