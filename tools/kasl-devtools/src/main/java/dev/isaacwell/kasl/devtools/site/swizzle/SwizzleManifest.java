package dev.isaacwell.kasl.devtools.site.swizzle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 꺼낼 수 있는 부품의 목록: {@code @isaacwell/kasl} 패키지 루트의 {@code swizzle.json} (코어 프론트 패키지와의 약속).
 *
 * <pre>
 * [{ "id": "layout", "source": "&lt;패키지 안 경로&gt;", "target": "frontend/src/ui/SiteLayout.tsx", "modes": ["wrap", "copy"],
 *    "wrapTemplate": "&lt;패키지 안 경로, 선택&gt;" }, …]
 * </pre>
 *
 * @param packageDir
 *            패키지 폴더({@code frontend/node_modules/@isaacwell/kasl})
 * @param version
 *            패키지의 버전({@code package.json}의 {@code version})
 * @param entries
 *            부품
 */
public record SwizzleManifest(Path packageDir, String version, List<Entry> entries) {

    /** 사이트 루트에 대한 패키지 폴더. */
    public static final String PACKAGE_DIR = "frontend/node_modules/@isaacwell/kasl";

    private static final ObjectMapper JSON = JsonMapper.builder()
            .build();

    public SwizzleManifest {
        entries = List.copyOf(entries);
    }

    /**
     * 부품 하나.
     *
     * @param id
     *            이름
     * @param source
     *            원본(패키지 안 경로)
     * @param target
     *            사이트의 자리(사이트 루트에 대한 경로)
     * @param modes
     *            쓸 수 있는 방식({@code wrap}, {@code copy})
     * @param wrapTemplate
     *            wrap할 때 쓸 템플릿 파일(패키지 안 경로). 없으면 null
     */
    public record Entry(String id, String source, String target, List<String> modes, @Nullable String wrapTemplate) {

        public Entry {
            modes = List.copyOf(modes);
        }
    }

    /** 사이트의 {@code node_modules}에서 읽는다. 없으면 {@code ./kasl build}로 설치하라고 멈춘다. */
    public static SwizzleManifest read(Path root) throws IOException {
        Path packageDir = root.resolve(PACKAGE_DIR);
        Path manifest = packageDir.resolve("swizzle.json");
        if (!Files.isRegularFile(manifest)) {
            throw DevToolException.fail("추출할 부품의 목록이 없습니다: " + root.relativize(manifest)
                    + " (프론트 의존성이 없거나 오래되었습니다. frontend/node_modules 폴더가 있으면 삭제한 뒤 ./kasl build로 다시 설치하세요."
                    + " KASL 버전이 swizzle을 지원하지 않을 수도 있습니다)");
        }
        String version = "unknown";
        Path packageJson = packageDir.resolve("package.json");
        if (Files.isRegularFile(packageJson)) {
            JsonNode node = parse(packageJson).get("version");
            if (node != null && node.isString()) {
                version = node.asString();
            }
        }
        return new SwizzleManifest(packageDir, version, parseEntries(parse(manifest), manifest));
    }

    static List<Entry> parseEntries(JsonNode root, Path manifest) {
        if (!root.isArray()) {
            throw DevToolException.fail(manifest + "은 배열이어야 합니다");
        }
        List<Entry> entries = new ArrayList<>();
        for (JsonNode item : root) {
            String id = text(item, "id", manifest);
            List<String> modes = new ArrayList<>();
            JsonNode modesNode = item.get("modes");
            if (modesNode != null && modesNode.isArray()) {
                modesNode.forEach(mode -> modes.add(mode.asString()));
            }
            JsonNode wrap = item.get("wrapTemplate");
            entries.add(new Entry(id, text(item, "source", manifest), text(item, "target", manifest), modes,
                    wrap != null && wrap.isString() ? wrap.asString() : null));
        }
        return entries;
    }

    /** 이름으로 찾는다. 없으면 null. */
    public @Nullable Entry find(String id) {
        for (Entry entry : entries) {
            if (entry.id()
                    .equals(id)) {
                return entry;
            }
        }
        return null;
    }

    /** 패키지 안 경로를 푼다. 패키지 밖을 가리키면 멈춘다. */
    public Path resolve(String packagePath) {
        Path path = packageDir.resolve(packagePath)
                .normalize();
        if (!path.startsWith(packageDir.normalize())) {
            throw DevToolException.fail("swizzle.json의 경로가 패키지 밖을 가리킵니다: " + packagePath);
        }
        return path;
    }

    private static String text(JsonNode item, String field, Path manifest) {
        JsonNode node = item.get(field);
        if (node == null || !node.isString() || node.asString()
                .isEmpty()) {
            throw DevToolException.fail(manifest + ": 항목에 " + field + "가 없습니다");
        }
        return node.asString();
    }

    private static JsonNode parse(Path file) throws IOException {
        try {
            return JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
        } catch (JacksonException e) {
            throw DevToolException.fail(file + "을 JSON으로 읽지 못했습니다: " + e.getOriginalMessage());
        }
    }
}
