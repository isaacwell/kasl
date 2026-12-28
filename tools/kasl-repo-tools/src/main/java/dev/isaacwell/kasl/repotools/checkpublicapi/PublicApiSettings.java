package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 모듈의 설정 설명 파일({@code spring-configuration-metadata.json})에서 {@code kasl.*} 설정의 목록을 만든다. 줄의 모양은
 * {@code <모듈> <설정 이름> <타입> [@Deprecated]}다.
 *
 * <p>
 * KASL 타입은 패키지를 떼고 적는다: 설정을 쓰는 사람은 이름과 값만 적으므로 타입을 다른 패키지로 옮겨도 깨지는 것이 없다. enum의 값과 목록·맵 안의 항목 이름은 설명 파일에 없어 적지 않는다.
 */
final class PublicApiSettings {

    private static final Pattern KASL_PACKAGE = Pattern.compile("\\bdev\\.isaacwell\\.kasl\\.(?:[a-z0-9_]+\\.)*");

    private PublicApiSettings() {
    }

    /**
     * 목록의 줄(정렬).
     *
     * @param metadata
     *            모듈 이름 → 설명 파일. 파일이 없는 모듈은 설정이 없는 것으로 본다
     */
    static List<String> lines(Map<String, Path> metadata) {
        TreeSet<String> lines = new TreeSet<>();
        for (Map.Entry<String, Path> module : metadata.entrySet()) {
            if (!Files.isRegularFile(module.getValue())) {
                continue;
            }
            JsonNode properties = new ObjectMapper().readTree(module.getValue()
                    .toFile())
                    .path("properties");
            for (JsonNode property : properties) {
                String name = property.path("name")
                        .asString("");
                if (!name.startsWith("kasl.")) {
                    continue;
                }
                String type = KASL_PACKAGE.matcher(property.path("type")
                        .asString("?"))
                        .replaceAll("")
                        .replace('$', '.');
                lines.add(module.getKey() + " " + name + " " + type + (property.has("deprecation") || property.path(
                        "deprecated")
                        .asBoolean(false) ? " @Deprecated" : ""));
            }
        }
        return List.copyOf(lines);
    }
}
