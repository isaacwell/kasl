package dev.isaacwell.kasl.repotools.checktemplate;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * KASL 버전 번호가 저장소의 모든 곳에서 같은지 ({@code test new-site} ①-2). 기준은 루트 {@code gradle.properties}의 {@code version}(모든 KASL
 * 산출물이 같은 버전)이고, 다음이 그것과 같아야 한다:
 * <ul>
 * <li>프론트 작업 공간과 두 패키지의 {@code version}(frontend/package.json, packages/kasl, packages/kasl-config), 그 잠금 파일의 같은 항목
 * <li>패키지끼리의 의존({@code @isaacwell/kasl} → {@code @isaacwell/kasl-config})
 * <li>데모 사이트 프론트가 쓰는 두 패키지의 버전
 * </ul>
 * 버전 번호 자체도 SemVer 형식(예: 0.1.0, 0.2.0-rc.1, 40자까지)이어야 한다: 새 사이트 생성기(kasl-new-site, 같은 버전)가 사이트의 {@code kaslVersion}에
 * 그대로 적고 업그레이드 안내 파일의 이름이 된다.
 */
final class KaslVersions {

    private static final ObjectMapper JSON = new ObjectMapper();
    /** 버전 번호의 형식(SemVer, 빌드 메타데이터 없음). */
    private static final Pattern SEMVER = Pattern
            .compile("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)(-[0-9A-Za-z.-]+)?");
    private static final List<String> DEPENDENCY_SECTIONS = List.of("dependencies", "devDependencies",
            "peerDependencies", "optionalDependencies");

    private KaslVersions() {
    }

    /** 한 곳의 버전. value가 null이면 그 항목을 찾지 못했다. */
    record Found(String where, @Nullable String value) {
    }

    /** 결과: 기준 버전, 비교한 곳들, 문제. */
    record Result(@Nullable String version, List<Found> found, List<String> problems) {
    }

    static Result check(Path root) {
        List<String> problems = new ArrayList<>();
        String version = gradleVersion(root.resolve("gradle.properties"));
        if (version == null) {
            problems.add("gradle.properties에 version이 없습니다");
            return new Result(null, List.of(), problems);
        }
        if (version.length() > 40 || !SEMVER.matcher(version)
                .matches()) {
            problems.add("gradle.properties의 version " + version + "이 버전 번호 모양(예: 0.1.0, 0.2.0-rc.1, 40자까지)이 아닙니다");
        }
        List<Found> found = new ArrayList<>();
        JsonNode workspace = json(root.resolve("frontend/package.json"));
        found.add(new Found("frontend/package.json의 version", text(workspace.path("version"))));
        JsonNode lock = json(root.resolve("frontend/package-lock.json"));
        found.add(new Found("frontend/package-lock.json의 version", text(lock.path("version"))));
        JsonNode packages = lock.path("packages");
        found.add(new Found("frontend/package-lock.json의 packages[\"\"].version", text(packages.path("")
                .path("version"))));
        for (String name : List.of("kasl", "kasl-config")) {
            found.add(new Found("frontend/package-lock.json의 packages[\"packages/" + name + "\"].version",
                    text(packages.path("packages/" + name)
                            .path("version"))));
            JsonNode manifest = json(root.resolve("frontend/packages/" + name + "/package.json"));
            found.add(
                    new Found("frontend/packages/" + name + "/package.json의 version", text(manifest.path("version"))));
            dependencies(found, "frontend/packages/" + name + "/package.json", manifest, false);
        }
        JsonNode demo = json(root.resolve("examples/demo-site/frontend/package.json"));
        dependencies(found, "examples/demo-site/frontend/package.json", demo, true);
        for (Found item : found) {
            if (item.value() == null) {
                problems.add(item.where() + ": 찾지 못했습니다");
            } else if (!item.value()
                    .equals(version)) {
                problems.add(item.where() + ": " + item.value() + " (gradle.properties의 version은 " + version + ")");
            }
        }
        return new Result(version, found, problems);
    }

    /** 의존 목록에서 {@code @isaacwell/*}의 버전. {@code required}면 두 패키지가 모두 있어야 한다. */
    private static void dependencies(List<Found> found, String file, JsonNode manifest, boolean required) {
        for (String name : List.of("@isaacwell/kasl", "@isaacwell/kasl-config")) {
            boolean seen = false;
            for (String section : DEPENDENCY_SECTIONS) {
                JsonNode value = manifest.path(section)
                        .path(name);
                if (!value.isMissingNode()) {
                    found.add(new Found(file + "의 " + section + "." + name, text(value)));
                    seen = true;
                }
            }
            if (required && !seen) {
                found.add(new Found(file + "의 " + name + " 의존", null));
            }
        }
    }

    private static @Nullable String text(JsonNode node) {
        return node.isString() ? node.asString() : null;
    }

    private static JsonNode json(Path file) {
        try {
            return JSON.readTree(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static @Nullable String gradleVersion(Path properties) {
        try {
            for (String line : Files.readAllLines(properties, StandardCharsets.UTF_8)) {
                String trimmed = line.strip();
                if (trimmed.startsWith("version=") || trimmed.startsWith("version =")) {
                    return trimmed.substring(trimmed.indexOf('=') + 1)
                            .strip();
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
