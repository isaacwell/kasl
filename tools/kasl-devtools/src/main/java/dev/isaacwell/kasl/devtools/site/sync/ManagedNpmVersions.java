package dev.isaacwell.kasl.devtools.site.sync;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.newsite.SiteGenerator;
import dev.isaacwell.kasl.newsite.SiteRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * KASL이 관리하는 npm 버전: 그 버전의 사이트 템플릿 {@code frontend/package.json}에 적힌 것. {@code dependencies}, {@code devDependencies}의
 * 항목마다 버전, {@code overrides}의 항목마다 값, {@code engines}의 항목마다 값을 템플릿의 것으로 맞춘다(없으면 더한다). 사이트가 더한 다른 항목과 다른 칸(이름, 스크립트 등)은
 * 건드리지 않는다.
 *
 * <p>
 * KASL의 두 패키지({@code @isaacwell/kasl}, {@code @isaacwell/kasl-config})는 버전으로 맞춘다. 사이트가 패키지
 * 파일({@code file:…/isaacwell-kasl-<버전>.tgz}, 공개 레지스트리에 올라오기 전)을 쓰면 파일 이름의 버전만 바꾼다.
 */
final class ManagedNpmVersions {

    static final List<String> SECTIONS = List.of("dependencies", "devDependencies", "overrides", "engines");

    private static final List<String> KASL_PACKAGES = List.of("@isaacwell/kasl", "@isaacwell/kasl-config");
    private static final Pattern FILE_VERSION = Pattern
            .compile("^(file:(?:.*[/\\\\])?isaacwell-kasl(?:-config)?-)(.+)(\\.tgz)$");
    private static final ObjectMapper JSON = JsonMapper.builder()
            .build();

    private ManagedNpmVersions() {
    }

    /** 이 버전의 템플릿 {@code frontend/package.json}(사이트 값은 견본). */
    static ObjectNode template(String version) {
        SiteRequest sample = SiteRequest.sample(version);
        for (SiteFile file : SiteGenerator.generate(sample)) {
            if (file.path()
                    .equals("frontend/package.json")) {
                return (ObjectNode) JSON.readTree(file.text());
            }
        }
        throw new IllegalStateException("템플릿에 frontend/package.json이 없습니다");
    }

    /**
     * 사이트의 {@code package.json}을 템플릿에 맞춘다.
     *
     * @param site
     *            사이트의 {@code package.json}. 고친다
     * @return 바꾼 항목({@code devDependencies.vite: 8.3.7 → 8.3.8}). 없으면 빈 목록
     */
    static List<String> apply(ObjectNode site, ObjectNode template, String version) {
        List<String> changes = new ArrayList<>();
        for (String section : SECTIONS) {
            JsonNode wanted = template.get(section);
            if (wanted == null || !wanted.isObject()) {
                continue;
            }
            JsonNode current = site.get(section);
            ObjectNode target;
            if (current instanceof ObjectNode object) {
                target = object;
            } else {
                target = site.putObject(section);
            }
            for (Map.Entry<String, JsonNode> entry : wanted.properties()) {
                String name = entry.getKey();
                JsonNode value = entry.getValue();
                JsonNode existing = target.get(name);
                if (KASL_PACKAGES.contains(name) && existing != null && existing.isString()) {
                    value = JSON.getNodeFactory()
                            .stringNode(kaslSpec(existing.asString(), version));
                }
                if (!value.equals(existing)) {
                    changes.add(section + "." + name + ": " + (existing == null ? "(없음)" : show(existing)) + " → "
                            + show(value));
                    target.set(name, value);
                }
            }
        }
        return changes;
    }

    /** KASL 패키지의 버전: 패키지 파일이면 파일 이름의 버전만, 아니면 버전. */
    static String kaslSpec(String current, String version) {
        Matcher matcher = FILE_VERSION.matcher(current);
        if (matcher.matches()) {
            return matcher.group(1) + version + matcher.group(3);
        }
        return version;
    }

    private static String show(JsonNode node) {
        return node.isString() ? node.asString() : node.toString();
    }
}
