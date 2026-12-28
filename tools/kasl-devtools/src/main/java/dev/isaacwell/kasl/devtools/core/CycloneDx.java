package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * CycloneDX JSON SBOM 읽기. 백엔드(CycloneDX Gradle 플러그인), 프론트(KASL Vite 플러그인), 이미지(trivy)의 SBOM을 같은 규칙으로 읽는다.
 */
public final class CycloneDx {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private CycloneDx() {
    }

    /**
     * 구성 요소(중첩 포함, 이름·버전 차례). 이름은 Maven이면 {@code group:name}, npm이면 {@code @scope/name}, 그 밖(OS 패키지 등)은 이름 그대로. 라이선스는
     * SPDX 식, 식별자, 이름 차례로 고르고 여럿이면 {@code /}로 잇는다.
     */
    public static List<Entry> read(Path file) {
        JsonNode root;
        try {
            root = JSON.readTree(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<Entry> found = new ArrayList<>();
        collect(root.path("components"), found);
        found.sort(Comparator.comparing(Entry::name)
                .thenComparing(Entry::version));
        return found;
    }

    private static void collect(JsonNode components, List<Entry> found) {
        for (JsonNode component : components) {
            String group = component.path("group")
                    .asString("");
            String name = component.path("name")
                    .asString("");
            String fullName;
            if (group.isEmpty()) {
                fullName = name;
            } else if (group.startsWith("@")) {
                fullName = group + "/" + name;
            } else {
                fullName = group + ":" + name;
            }
            List<String> licenses = new ArrayList<>();
            for (JsonNode choice : component.path("licenses")) {
                String text = choice.path("expression")
                        .asString("");
                if (text.isEmpty()) {
                    text = choice.path("license")
                            .path("id")
                            .asString("");
                }
                if (text.isEmpty()) {
                    text = choice.path("license")
                            .path("name")
                            .asString("");
                }
                if (!text.isEmpty()) {
                    licenses.add(text);
                }
            }
            found.add(new Entry(fullName, component.path("version")
                    .asString(""), String.join(" / ", licenses),
                    component.path("purl")
                            .asString("")));
            collect(component.path("components"), found);
        }
    }

    /**
     * 구성 요소 하나.
     *
     * @param name
     *            이름
     * @param version
     *            버전
     * @param licenses
     *            라이선스(여럿이면 {@code /}로 잇는다). 없으면 빈 글자
     * @param purl
     *            패키지 주소. 없으면 빈 글자
     */
    public record Entry(String name, String version, String licenses, String purl) {
    }
}
