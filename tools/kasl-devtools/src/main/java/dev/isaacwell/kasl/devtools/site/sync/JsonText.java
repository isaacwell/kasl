package dev.isaacwell.kasl.devtools.site.sync;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import tools.jackson.databind.JsonNode;

/**
 * {@code package.json}을 npm·Prettier와 같은 모양으로 쓴다: JavaScript의 {@code JSON.stringify(값, null, 2)}에 끝 줄바꿈 하나. 그래서
 * {@code sync}가 고친 파일을 {@code npm install}이나 {@code prettier --check}가 다시 고치지 않는다.
 */
final class JsonText {

    private JsonText() {
    }

    static String write(JsonNode node) {
        StringBuilder out = new StringBuilder();
        write(out, node, "");
        return out.append('\n')
                .toString();
    }

    private static void write(StringBuilder out, JsonNode node, String indent) {
        if (node.isObject()) {
            if (node.isEmpty()) {
                out.append("{}");
                return;
            }
            String inner = indent + "  ";
            out.append("{\n");
            Iterator<Map.Entry<String, JsonNode>> fields = node.properties()
                    .iterator();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> field = fields.next();
                out.append(inner);
                string(out, field.getKey());
                out.append(": ");
                write(out, field.getValue(), inner);
                out.append(fields.hasNext() ? ",\n" : "\n");
            }
            out.append(indent)
                    .append('}');
        } else if (node.isArray()) {
            if (node.isEmpty()) {
                out.append("[]");
                return;
            }
            String inner = indent + "  ";
            out.append("[\n");
            for (int i = 0; i < node.size(); i++) {
                out.append(inner);
                write(out, node.get(i), inner);
                out.append(i + 1 < node.size() ? ",\n" : "\n");
            }
            out.append(indent)
                    .append(']');
        } else if (node.isString()) {
            string(out, node.asString());
        } else {
            out.append(node.toString());
        }
    }

    private static void string(StringBuilder out, String value) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
