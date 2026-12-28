package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.SiteFile;
import dev.isaacwell.kasl.newsite.SiteGenerator;
import dev.isaacwell.kasl.newsite.SiteRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사이트의 npm 패키지를 누가 가져왔는지: {@code frontend/package-lock.json}에서 {@code frontend/package.json}에 적힌 패키지마다 따라오는 패키지를 모은다.
 * 취약점이 나온 패키지를 사이트가 올릴 수 있는지(사이트가 더한 의존성), KASL 버전을 올려야 하는지를 알리는 데 쓴다.
 */
public final class NpmOrigins {

    /** 잠금 파일의 자리(사이트 루트에 대해). */
    public static final String LOCK_FILE = "frontend/package-lock.json";

    private static final String MODULES = "node_modules/";
    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    /** {@code package.json}에 적힌 패키지 → 그것과 따라오는 패키지({@code 이름@버전}). */
    private final Map<String, Set<String>> reachable;

    private NpmOrigins(Map<String, Set<String>> reachable) {
        this.reachable = reachable;
    }

    /** 사이트의 잠금 파일을 읽는다. 없거나 읽지 못하면 아무것도 모르는 것으로 둔다(취약점을 알리는 일은 그대로 한다). */
    public static NpmOrigins read(Path root) {
        Path lock = root.resolve(LOCK_FILE);
        Map<String, Set<String>> reachable = new LinkedHashMap<>();
        if (!Files.isRegularFile(lock)) {
            return new NpmOrigins(reachable);
        }
        JsonNode packages;
        try {
            packages = JSON.readTree(Files.readString(lock))
                    .path("packages");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (JacksonException e) {
            return new NpmOrigins(reachable);
        }
        JsonNode site = packages.path("");
        for (String section : List.of("dependencies", "devDependencies")) {
            for (String name : site.path(section)
                    .propertyNames()) {
                reachable.put(name, follow(packages, name));
            }
        }
        return new NpmOrigins(reachable);
    }

    /** 이 패키지를 가져온, {@code package.json}에 적힌 패키지(이름 차례). 자신이 적혀 있으면 자신도 든다. 모르면 빈 집합. */
    public Set<String> of(String name, String version) {
        Set<String> found = new TreeSet<>();
        reachable.forEach((direct, all) -> {
            if (all.contains(name + "@" + version)) {
                found.add(direct);
            }
        });
        return found;
    }

    /** KASL이 버전을 정하는 npm 패키지의 이름: 이 버전의 사이트 템플릿 {@code frontend/package.json}에 적힌 것({@code ./kasl upgrade}가 맞춘다). */
    public static Set<String> managedByKasl() {
        for (SiteFile file : SiteGenerator.generate(SiteRequest.sample(KaslVersion.current()))) {
            if (file.path()
                    .equals("frontend/package.json")) {
                JsonNode template = JSON.readTree(file.text());
                Set<String> names = new HashSet<>(template.path("dependencies")
                        .propertyNames());
                names.addAll(template.path("devDependencies")
                        .propertyNames());
                return names;
            }
        }
        throw new IllegalStateException("템플릿에 frontend/package.json이 없습니다");
    }

    /** 함께 설치하기만 하는 것(peerDependencies)은 따라가지 않는다: 그 버전을 정하는 것은 그 패키지가 아니다. */
    private static Set<String> follow(JsonNode packages, String direct) {
        Set<String> found = new HashSet<>();
        Set<String> seen = new HashSet<>();
        Deque<String> waiting = new ArrayDeque<>();
        String first = resolve(packages, "", direct);
        if (first != null) {
            waiting.add(first);
        }
        while (!waiting.isEmpty()) {
            String path = waiting.remove();
            if (!seen.add(path)) {
                continue;
            }
            JsonNode entry = packages.path(path);
            String name = path.substring(path.lastIndexOf(MODULES) + MODULES.length());
            found.add(name + "@" + entry.path("version")
                    .asString(""));
            for (String section : List.of("dependencies", "optionalDependencies")) {
                for (String dependency : entry.path(section)
                        .propertyNames()) {
                    String next = resolve(packages, path, dependency);
                    if (next != null) {
                        waiting.add(next);
                    }
                }
            }
        }
        return found;
    }

    /** Node가 찾는 차례로 고른 설치 자리: 그 패키지의 폴더 안, 그 위 패키지의 폴더 안, …, 맨 위. */
    private static @Nullable String resolve(JsonNode packages, String from, String name) {
        String base = from;
        while (true) {
            String path = (base.isEmpty() ? "" : base + "/") + MODULES + name;
            if (packages.has(path)) {
                return path;
            }
            if (base.isEmpty()) {
                return null;
            }
            int parent = base.lastIndexOf("/" + MODULES);
            base = parent < 0 ? "" : base.substring(0, parent);
        }
    }
}
