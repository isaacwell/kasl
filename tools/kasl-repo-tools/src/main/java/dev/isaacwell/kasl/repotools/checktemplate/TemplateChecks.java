package dev.isaacwell.kasl.repotools.checktemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.jspecify.annotations.Nullable;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.newsite.SiteQuestions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code test new-site}의 판단 가운데 파일만 보는 것. 결과는 찍을 줄과 통과 여부다.
 */
final class TemplateChecks {

    private static final ObjectMapper JSON = new ObjectMapper();

    private TemplateChecks() {
    }

    /** 찍을 줄들과 통과 여부. */
    record Report(List<String> lines, boolean ok) {
    }

    // ---- ⑪ 앱 컨테이너에서 쓸 수 있는 폴더 ----

    /**
     * 컨테이너에서 이 사용자가 쓸 수 있는 폴더를 모든 마운트 지점에서 찾는 bash 스크립트. 첫 인자는 마운트 표({@code /proc/self/mountinfo})다. 마운트마다
     * {@code MOUNT <지점>}을 찍고 그 파일 시스템 안의 폴더마다 실제로 파일을 만들어 보아, 만들어지면 {@code WRITABLE <폴더>}를 찍는다. 권한 비트나 find의 -writable로
     * 짐작하지 않는다.
     *
     * <p>
     * 파일을 담지 못하는 커널 인터페이스는 뺀다: proc·sysfs·cgroup과 POSIX 메시지 큐(mqueue, /dev/mqueue). mqueue의 "파일"은 컨테이너의 IPC 네임스페이스에 있는
     * 큐 객체라 write()가 EINVAL이고, 큐는 마운트와 상관없이 mq_open·mq_send 시스템 호출로 만들어진다. 읽기 전용 tmpfs로 덮어도 막히는 것이 없어 운영 유닛에서 닫지 않는다. 뺀
     * 마운트 지점은 바깥 마운트(/dev)의 폴더 목록에도 나오므로 거기서도 뺀다.
     *
     * <p>
     * 큰따옴표가 있어 Windows의 명령줄에서 깨지므로 bash -c의 인자가 아니라 표준 입력으로 넘긴다.
     */
    static final String WRITABLE_PROBE_SCRIPT = """

            mount_info="$1"
            nl='
            '
            skipped="$nl"
            while IFS= read -r line; do
                set -- $line
                rest="${line#* - }"
                case "${rest%% *}" in proc | sysfs | cgroup | cgroup2 | mqueue) skipped="$skipped$5$nl" ;; esac
            done <"$mount_info"
            while IFS= read -r line; do
                set -- $line
                mount_point="$5"
                case "$skipped" in *"$nl$mount_point$nl"*) continue ;; esac
                [ -d "$mount_point" ] || continue
                printf "MOUNT %s\\n" "$mount_point"
                find "$mount_point" -xdev -type d 2>/dev/null
            done <"$mount_info" | while IFS= read -r d; do
                case "$d" in "MOUNT "*) printf "%s\\n" "$d"; continue ;; esac
                case "$skipped" in *"$nl$d$nl"*) continue ;; esac
                if { true >"$d/.kasl-probe"; } 2>/dev/null; then printf "WRITABLE %s\\n" "$d"; rm -f "$d/.kasl-probe"; fi
            done""";

    // ---- ① 데모 사이트와 템플릿 원본이 함께 쓰는 프론트 파일 ----

    /**
     * 데모 사이트와 템플릿 원본이 글자까지 같아야 하는 프론트 파일(설정 래퍼 파일과 고정 페이지 견본). 데모는 템플릿에 견본을 더한 것이다: 한쪽을 고치면 다른 쪽도 고친다. 사이트
     * 선언(src/site.ts), 사전, 패키지 설정, vite 설정(데모는 가짜 백엔드를 더한다)은 서로 달라야 해서 목록에 없다.
     */
    static final List<String> SAME_FRONTEND_FILES = List.of("eslint.config.js", "prettier.config.js",
            "stylelint.config.js", "vitest.config.ts", "src/pages/about/AboutPage.tsx");

    /** 데모 사이트와 템플릿 원본의 프론트 파일이 같은가. */
    static Report frontendSame(Path demo, Path template) {
        List<String> problems = new ArrayList<>();
        for (String name : SAME_FRONTEND_FILES) {
            if (!Files.isRegularFile(demo.resolve(name)) || !Files.isRegularFile(template.resolve(name))) {
                problems.add(name + ": 한쪽에 없습니다");
            } else if (!Arrays.equals(readBytes(demo.resolve(name)), readBytes(template.resolve(name)))) {
                problems.add(name + ": 내용이 다릅니다");
            }
        }
        List<String> lines = new ArrayList<>();
        problems.forEach(problem -> lines.add("문제: " + problem));
        lines.add("데모 사이트와 같아야 하는 프론트 파일 " + SAME_FRONTEND_FILES.size() + "개: " + (problems.isEmpty() ? "같음" : "어긋남"));
        return new Report(lines, problems.isEmpty());
    }

    // ---- ① 저장소와 템플릿 원본의 Gradle 데몬 설정 ----

    /** 저장소와 사이트가 같아야 하는 Gradle 데몬 JVM 설정 파일(경로는 저장소 루트와 템플릿 원본에서 같다). */
    static final String DAEMON_JVM_FILE = "gradle/gradle-daemon-jvm.properties";

    private static final String JVMARGS_KEY = "org.gradle.jvmargs=";

    /**
     * 저장소의 {@code gradle.properties}와 템플릿 원본의 {@code gradle.properties.tmpl}의 {@code org.gradle.jvmargs} 줄 전체와
     * {@code gradle/gradle-daemon-jvm.properties}가 같은가. 이 버전의 업그레이드 안내에 jvmargs 줄이 있으면 그것도 같아야 한다. 컴파일을 데몬 안에서 하려면 둘 다
     * 필요하고, 줄이 한 글자라도 다르면 {@code test new-site}가 만든 사이트의 빌드가 저장소와 다른 Gradle 데몬을 띄운다.
     */
    static Report daemonSettingsSame(Path root, Path template) {
        List<String> problems = new ArrayList<>();
        String repoLine = jvmArgsLine(root.resolve("gradle.properties"));
        String templateLine = jvmArgsLine(template.resolve("gradle.properties.tmpl"));
        if (repoLine == null || templateLine == null) {
            problems.add("org.gradle.jvmargs: 한쪽에 없습니다");
        } else if (!repoLine.equals(templateLine)) {
            problems.add("org.gradle.jvmargs: 줄이 다릅니다 (gradle.properties와 gradle.properties.tmpl)");
        }
        // 사이트에 맞출 줄을 알리는 이 버전의 업그레이드 안내도 같은 줄이어야 한다(안내에 줄이 없는 버전은 보지 않는다)
        Path notes = upgradeNotes(root);
        String notesLine = notes == null ? null : jvmArgsLine(notes);
        if (notesLine != null && !notesLine.equals(templateLine)) {
            problems.add("org.gradle.jvmargs: 업그레이드 안내(" + root.relativize(notes)
                    .toString()
                    .replace('\\', '/') + ")의 줄이 템플릿과 다릅니다");
        }
        Path repoDaemon = root.resolve(DAEMON_JVM_FILE);
        Path templateDaemon = template.resolve(DAEMON_JVM_FILE);
        if (!Files.isRegularFile(repoDaemon) || !Files.isRegularFile(templateDaemon)) {
            problems.add(DAEMON_JVM_FILE + ": 한쪽에 없습니다");
        } else if (!Arrays.equals(readBytes(repoDaemon), readBytes(templateDaemon))) {
            problems.add(DAEMON_JVM_FILE + ": 내용이 다릅니다");
        }
        List<String> lines = new ArrayList<>();
        problems.forEach(problem -> lines.add("문제: " + problem));
        lines.add("Gradle 데몬 설정(org.gradle.jvmargs, " + DAEMON_JVM_FILE + "): " + (problems.isEmpty() ? "같음" : "어긋남"));
        return new Report(lines, problems.isEmpty());
    }

    /** 업그레이드 안내가 있는 폴더(저장소 루트 기준). */
    static final String UPGRADE_NOTES_DIR = "tools/kasl-devtools/src/main/resources/kasl/upgrade";

    /** 저장소 {@code gradle.properties}의 {@code version}에 맞는 업그레이드 안내. 버전이나 파일이 없으면 null. */
    private static @Nullable Path upgradeNotes(Path root) {
        String version = firstLine(root.resolve("gradle.properties"), "version=");
        if (version == null) {
            return null;
        }
        Path notes = root.resolve(UPGRADE_NOTES_DIR)
                .resolve(version.substring("version=".length())
                        .strip() + ".txt");
        return Files.isRegularFile(notes) ? notes : null;
    }

    /** {@code org.gradle.jvmargs=}로 시작하는 줄. 없으면 null. */
    private static @Nullable String jvmArgsLine(Path file) {
        return firstLine(file, JVMARGS_KEY);
    }

    /** {@code prefix}로 시작하는 첫 줄. 없으면 null. */
    private static @Nullable String firstLine(Path file, String prefix) {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        return read(file).lines()
                .filter(line -> line.startsWith(prefix))
                .findFirst()
                .orElse(null);
    }

    // ---- ③-3 따옴표·#·:이 든 사이트 이름 ----

    private static final Pattern I18N_SITE_NAME = Pattern.compile("^  'site\\.name': '((?:[^'\\\\\\n]|\\\\.)*)',$",
            Pattern.MULTILINE);

    static Report quotedName(Path site, String name) {
        List<String> problems = new ArrayList<>();
        JsonNode pkg = json(site.resolve("frontend/package.json"));
        String description = pkg.path("description")
                .asString("");
        if (!description.startsWith(name + "의 ")) {
            problems.add("package.json의 description: " + repr(prefix(description, 40)));
        }
        Object config = yaml(read(site.resolve("backend/src/main/resources/application.yaml")));
        if (!"okcode".equals(dig(config, "kasl", "site", "code")) || !"/mgr-okcode".equals(dig(config, "kasl", "admin",
                "path"))) {
            problems.add("application.yaml의 사이트 코드나 관리자 주소");
        }
        Matcher line = I18N_SITE_NAME.matcher(read(site.resolve("frontend/src/i18n.ts")));
        if (!line.find() || !line.group(1)
                .replaceAll("\\\\(.)", "$1")
                .equals(name)) {
            problems.add("i18n.ts의 site.name이 한 줄의 문자열로 읽히지 않습니다");
        }
        for (String markdown : List.of("README.md", "CLAUDE.md")) {
            String text = read(site.resolve(markdown));
            String first = text.isEmpty() ? "" : text.split("\n", -1)[0];
            if (!first.startsWith("# " + name)) {
                problems.add(markdown + "의 첫 줄");
            }
        }
        List<String> lines = new ArrayList<>();
        problems.forEach(problem -> lines.add("문제: " + problem));
        lines.add("사이트 이름 " + repr(name) + ": JSON·YAML·타입스크립트·마크다운 " + (problems.isEmpty() ? "읽힘" : "어긋남"));
        return new Report(lines, problems.isEmpty());
    }

    private static String prefix(String text, int codePoints) {
        int[] cps = text.codePoints()
                .toArray();
        return new String(cps, 0, Math.min(codePoints, cps.length));
    }

    private static @Nullable Object dig(@Nullable Object value, String... keys) {
        Object current = value;
        for (String key : keys) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(key);
        }
        return current;
    }

    // ---- ④ Renovate는 자동 병합을 어디에도 켜지 않는다 ----

    static Report renovateAutomerge(Path file) {
        JsonNode config = json(file);
        List<String> found = new ArrayList<>();
        walkAutomerge(config, "renovate", found);
        JsonNode top = config.path("automerge");
        if (!top.isBoolean() || top.asBoolean()) {
            found.add("맨 위의 automerge가 false가 아닙니다");
        }
        List<String> lines = new ArrayList<>();
        found.forEach(item -> lines.add("자동 병합: " + item));
        return new Report(lines, found.isEmpty());
    }

    private static void walkAutomerge(JsonNode value, String where, List<String> found) {
        if (value.isObject()) {
            for (Map.Entry<String, JsonNode> entry : value.properties()) {
                String key = entry.getKey();
                JsonNode item = entry.getValue();
                if ((key.equals("automerge") || key.equals("platformAutomerge"))
                        && !(item.isBoolean() && !item.asBoolean())) {
                    found.add(where + "." + key + "=" + repr(py(item)));
                }
                walkAutomerge(item, where + "." + key, found);
            }
        } else if (value.isArray()) {
            for (int i = 0; i < value.size(); i++) {
                walkAutomerge(value.get(i), where + "[" + i + "]", found);
            }
        }
    }

    // ---- ⑧ 산출물 ----

    private static final Pattern TESTS = Pattern.compile("tests=\"(\\d+)\"");
    private static final Pattern FAILURES = Pattern.compile("failures=\"(\\d+)\"");
    private static final Pattern ERRORS = Pattern.compile("errors=\"(\\d+)\"");
    private static final String FRONT = "BOOT-INF/classes/kasl-frontend/";

    /**
     * 이름 가운데 {@code <접두어><실행 id>}로 시작하고 그 실행이 끝난 것({@link RunId#isStale(String)}). 지금 도는 다른 실행의 것과 실행 id의 형식이 아닌 것은 빼고
     * 돌려준다.
     */
    static List<String> staleRunNames(List<String> names, String prefix) {
        return staleRunNames(names, prefix, RunId::isStale);
    }

    /** {@link #staleRunNames(List, String)}와 같고, 실행이 끝났는지의 판정을 테스트가 바꿔 넣는다. */
    static List<String> staleRunNames(List<String> names, String prefix, Predicate<String> stale) {
        return RunId.staleNames(names, prefix, stale);
    }

    /** 테스트 결과(JUnit XML)의 클래스 수, 테스트 수, 실패+오류 수. */
    record TestCounts(int classes, int tests, int failures) {
    }

    static TestCounts testCounts(Path backend) {
        int classes = 0;
        int tests = 0;
        int failures = 0;
        for (Path report : list(backend.resolve("build/test-results/test"), ".xml")) {
            String text = read(report);
            String head = prefix(text, 600);
            classes++;
            tests += group(TESTS, head);
            failures += group(FAILURES, head) + group(ERRORS, head);
        }
        return new TestCounts(classes, tests, failures);
    }

    private static int group(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            throw new IllegalStateException("테스트 결과에 " + pattern + "가 없습니다");
        }
        return Integer.parseInt(matcher.group(1));
    }

    /** 실행 jar(이름이 {@code -plain.jar}로 끝나지 않는 것들). */
    static List<Path> bootJars(Path backend) {
        return list(backend.resolve("build/libs"), ".jar").stream()
                .filter(jar -> !jar.getFileName()
                        .toString()
                        .endsWith("-plain.jar"))
                .toList();
    }

    static Report artifacts(Path site) {
        Path backend = site.resolve("backend");
        List<String> lines = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        List<Path> jars = bootJars(backend);
        if (jars.size() != 1) {
            problems.add("실행 jar가 하나가 아닙니다: " + repr(jars.stream()
                    .map(jar -> jar.getFileName()
                            .toString())
                    .toList()));
        } else {
            try (ZipFile archive = new ZipFile(jars.getFirst()
                    .toFile())) {
                List<String> names = archive.stream()
                        .map(ZipEntry::getName)
                        .toList();
                List<String> libs = names.stream()
                        .filter(name -> name.startsWith("BOOT-INF/lib/"))
                        .toList();
                if (libs.stream()
                        .noneMatch(name -> Pattern.compile("/kasl-core-[^/]*\\.jar$")
                                .matcher(name)
                                .find())) {
                    problems.add("실행 jar에 kasl-core가 없습니다");
                }
                Pattern testLibs = Pattern.compile("/(kasl-test|springdoc|testcontainers|junit)[^/]*\\.jar$");
                List<String> leaked = libs.stream()
                        .filter(name -> testLibs.matcher(name)
                                .find())
                        .toList();
                if (!leaked.isEmpty()) {
                    problems.add("실행 jar에 테스트용 라이브러리가 있습니다: " + repr(leaked));
                }
                lines.add("실행 jar: " + jars.getFirst()
                        .getFileName() + " (라이브러리 " + libs.size() + "개, 테스트용 없음)");
                // 프론트 산출물: 서버가 읽는 목록 파일, HTML 템플릿, 고정 페이지
                List<String> bundled = names.stream()
                        .filter(name -> name.startsWith(FRONT) && !name.endsWith("/"))
                        .toList();
                for (String needed : List.of("kasl-manifest.json", "client/index.html", "client/admin.html",
                        "prerendered/ko/index.html")) {
                    if (!names.contains(FRONT + needed)) {
                        problems.add("실행 jar에 프론트 산출물이 없습니다: " + needed);
                    }
                }
                if (names.contains(FRONT + "kasl-manifest.json")) {
                    JsonNode manifest = JSON.readTree(entry(archive, FRONT + "kasl-manifest.json"));
                    List<String> patterns = routePatterns(manifest);
                    lines.add("프론트 산출물: 파일 " + bundled.size() + "개, 라우트 " + repr(patterns) + ", 언어 "
                            + repr(py(manifest.path("site")
                                    .path("locales"))));
                    if (patterns.contains("/styleguide")) {
                        problems.add("개발 서버에서만 여는 스타일 가이드가 배포하는 빌드에 들어 있습니다");
                    }
                    if (!patterns.contains("/") || !patterns.contains("/privacy")) {
                        problems.add("라우트 목록에 첫 화면이나 처리방침이 없습니다");
                    }
                }
                // SBOM과 오픈소스 고지: 사이트 플러그인과 Vite 플러그인이 사이트의 파일 없이 넣는다
                for (String needed : List.of("META-INF/sbom/application.cdx.json", "META-INF/THIRD-PARTY-NOTICES.txt",
                        "META-INF/kasl/release.properties", FRONT + "kasl-sbom.cdx.json",
                        FRONT + "client/assets/licenses.txt")) {
                    if (!names.contains(needed)) {
                        problems.add("실행 jar에 SBOM·고지 파일이 없습니다: " + needed);
                    }
                }
                if (names.contains("META-INF/THIRD-PARTY-NOTICES.txt")
                        && names.contains(FRONT + "client/assets/licenses.txt")) {
                    String notices = new String(entry(archive, "META-INF/THIRD-PARTY-NOTICES.txt"),
                            StandardCharsets.UTF_8);
                    String licenses = new String(entry(archive, FRONT + "client/assets/licenses.txt"),
                            StandardCharsets.UTF_8);
                    JsonNode backendSbom = JSON.readTree(entry(archive, "META-INF/sbom/application.cdx.json"));
                    List<String> scripts = bundled.stream()
                            .filter(name -> name.startsWith(FRONT + "client/assets/") && name.endsWith(".js"))
                            .toList();
                    List<String> noBanner = new ArrayList<>();
                    for (String script : scripts) {
                        if (!new String(entry(archive, script), StandardCharsets.UTF_8)
                                .startsWith("/*! 사용한 오픈소스와 라이선스: /assets/licenses.txt */")) {
                            noBanner.add(script);
                        }
                    }
                    if (!notices.contains("org.springframework:spring-core ")) {
                        problems.add("고지 파일(서버)에 spring-core가 없습니다");
                    }
                    if (!licenses.contains("react ") || !licenses.contains("@isaacwell/kasl ")) {
                        problems.add("고지 파일(화면)에 react나 @isaacwell/kasl이 없습니다");
                    }
                    if (!noBanner.isEmpty()) {
                        problems.add("JS 번들 머리에 오픈소스 안내가 없습니다: " + repr(noBanner));
                    }
                    lines.add("SBOM·고지: 백엔드 구성 요소 " + backendSbom.path("components")
                            .size() + "개, 고지(서버) " + notices.length() + "자, 고지(화면) " + licenses.length()
                            + "자, 안내가 붙은 JS 번들 " + (scripts.size() - noBanner.size()) + "개");
                }
                // 관리자 주소는 빌드 파일에 들어가지 않는다
                Matcher adminPath = Pattern.compile("^\\s*path:\\s*(\\S+)", Pattern.MULTILINE)
                        .matcher(read(backend.resolve("src/main/resources/application.yaml")));
                if (!adminPath.find()) {
                    throw new IllegalStateException("application.yaml에서 관리자 주소를 찾지 못했습니다");
                }
                byte[] needle = adminPath.group(1)
                        .getBytes(StandardCharsets.UTF_8);
                List<String> holders = new ArrayList<>();
                for (String name : bundled) {
                    if (indexOf(entry(archive, name), needle) >= 0) {
                        holders.add(name);
                    }
                }
                if (!holders.isEmpty()) {
                    problems.add("프론트 산출물에 관리자 주소가 들어 있습니다: " + repr(holders));
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        Path openapi = backend.resolve("build/openapi/site.json");
        if (!Files.isRegularFile(openapi) || !read(openapi).contains("\"/api/admin/auth/me\"")) {
            problems.add("OpenAPI 명세(build/openapi/site.json)가 없거나 코어 API가 없습니다");
        } else {
            lines.add("OpenAPI 명세: " + size(openapi) + " 바이트");
        }
        if (!Files.isRegularFile(backend.resolve("build/kasl/bootstrap/bootstrap.sql"))) {
            problems.add("부트스트랩 SQL을 추출하지 못했습니다");
        }
        TestCounts counts = testCounts(backend);
        lines.add("사이트 백엔드 테스트: " + counts.tests() + "개, 실패 " + counts.failures() + "개");
        if (counts.tests() == 0 || counts.failures() > 0) {
            problems.add("사이트 테스트가 실행되지 않았거나 실패했습니다");
        }
        problems.forEach(problem -> lines.add("문제: " + problem));
        return new Report(lines, problems.isEmpty());
    }

    private static List<String> routePatterns(JsonNode manifest) {
        Set<String> patterns = new TreeSet<>();
        for (JsonNode route : manifest.path("routes")) {
            patterns.add(route.path("pattern")
                    .asString());
        }
        return List.copyOf(patterns);
    }

    /** 실행 jar의 kasl-manifest.json. */
    static JsonNode manifest(Path jar) {
        try (ZipFile archive = new ZipFile(jar.toFile())) {
            return JSON.readTree(entry(archive, FRONT + "kasl-manifest.json"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- ⑧-2 관리자 주소의 예약 목록 ----

    static Report reservedAdminPaths(Path root, Path site) {
        List<String> lines = new ArrayList<>();
        Set<String> generatorNames = new TreeSet<>(SiteQuestions.RESERVED_ADMIN_PATHS);
        String java = read(
                root.resolve(
                        "backend/kasl-core/src/main/java/dev/isaacwell/kasl/web/internal/AdminPathConflicts.java"));
        Matcher reservedMatch = Pattern.compile("RESERVED\\s*=\\s*List\\.of\\(([^)]*)\\);")
                .matcher(java);
        if (!reservedMatch.find() || !reservedMatch.group(1)
                .matches("\\s*\"[^\"]*\"(\\s*,\\s*\"[^\"]*\")*\\s*")) {
            return new Report(List.of("AdminPathConflicts.RESERVED를 글자 목록으로 읽지 못했습니다"), false);
        }
        Set<String> reserved = new TreeSet<>();
        for (String name : findAll("\"([^\"]*)\"", reservedMatch.group(1))) {
            reserved.add(stripLeading(name, '/').toLowerCase(Locale.ROOT));
        }
        Path jar = bootJars(site.resolve("backend")).getFirst();
        Set<String> routes = new TreeSet<>();
        for (JsonNode route : manifest(jar).path("routes")) {
            String pattern = route.path("pattern")
                    .asString();
            String[] parts = pattern.split("/", -1);
            String first = parts.length > 1 ? parts[1] : "";
            if (!first.isEmpty() && !first.startsWith(":") && !first.equals("*")) {
                routes.add(first.toLowerCase(Locale.ROOT));
            }
        }
        Set<String> devOnly = Set.of("styleguide");
        Set<String> expected = new TreeSet<>(reserved);
        expected.addAll(routes);
        expected.addAll(devOnly);
        lines.add("생성기(SiteQuestions.RESERVED_ADMIN_PATHS): " + repr(List.copyOf(generatorNames)));
        lines.add("앱: 코어 " + repr(List.copyOf(reserved)) + ", 공개 라우트 " + repr(List.copyOf(routes)) + ", 개발 서버 전용 "
                + repr(List.copyOf(new TreeSet<>(devOnly))));
        Set<String> missing = new TreeSet<>(expected);
        missing.removeAll(generatorNames);
        Set<String> extra = new TreeSet<>(generatorNames);
        extra.removeAll(expected);
        if (!missing.isEmpty()) {
            lines.add("생성기에 없습니다: " + repr(List.copyOf(missing)));
        }
        if (!extra.isEmpty()) {
            lines.add("앱에 없는데 생성기에 있습니다: " + repr(List.copyOf(extra)));
        }
        return new Report(lines, missing.isEmpty() && extra.isEmpty());
    }

    private static String stripLeading(String text, char c) {
        int i = 0;
        while (i < text.length() && text.charAt(i) == c) {
            i++;
        }
        return text.substring(i);
    }

    // ---- ⑧-3 첫 관리자 아이디의 규칙 ----

    static Report adminUsernameRules(Path root) {
        String java = read(
                root.resolve("backend/kasl-core/src/main/java/dev/isaacwell/kasl/auth/internal/AdminBootstrap.java"));
        Matcher javaPattern = Pattern.compile("USERNAME = Pattern\\.compile\\(\"([^\"]*)\"\\)")
                .matcher(java);
        Matcher javaNames = Pattern.compile("COMMON_USERNAMES = Set\\.of\\(([^)]*)\\)")
                .matcher(java);
        if (!javaPattern.find() || !javaNames.find()) {
            return new Report(List.of("AdminBootstrap의 USERNAME·COMMON_USERNAMES를 읽지 못했습니다"), false);
        }
        List<String> problems = new ArrayList<>();
        if (!SiteQuestions.ADMIN_USERNAME_REGEX.equals(javaPattern.group(1))) {
            problems.add("형식: 생성기 " + repr(SiteQuestions.ADMIN_USERNAME_REGEX) + ", 앱 " + repr(javaPattern.group(1)));
        }
        Set<String> generatorNames = new TreeSet<>(SiteQuestions.COMMON_ADMIN_USERNAMES);
        Set<String> appNames = new TreeSet<>(findAll("\"([^\"]*)\"", javaNames.group(1)));
        if (!generatorNames.equals(appNames)) {
            Set<String> onlyGenerator = new TreeSet<>(generatorNames);
            onlyGenerator.removeAll(appNames);
            Set<String> onlyApp = new TreeSet<>(appNames);
            onlyApp.removeAll(generatorNames);
            problems.add("흔한 이름: 생성기에만 " + repr(List.copyOf(onlyGenerator)) + ", 앱에만 " + repr(List.copyOf(onlyApp)));
        }
        List<String> lines = new ArrayList<>(problems);
        if (problems.isEmpty()) {
            lines.add("형식 " + javaPattern.group(1) + ", 흔한 이름 " + appNames.size() + "개가 같습니다");
        }
        return new Report(lines, problems.isEmpty());
    }

    // ---- ⑧-7 보관 기간의 법정 하한과 범위 ----

    /**
     * 생성기가 답 직후에 알리는 적용 값(사전조치의무사업자의 불법촬영물등 신고, 정기 권한 점검)의 하한과 기관 요청 서류의 범위가 앱과 같은지 본다. 한쪽만 고치면 생성기가 앱과 다른 적용 값을 알리거나,
     * 생성기가 받은 서류 기간으로 앱이 시작하지 않는다.
     */
    static Report retentionFloors(Path root) {
        String defaults = read(root.resolve(
                "backend/kasl-core/src/main/java/dev/isaacwell/kasl/compliance/ComplianceDefaults.java"));
        String choices = read(
                root.resolve("backend/kasl-core/src/main/java/dev/isaacwell/kasl/legal/RetentionChoices.java"));
        Matcher report = Pattern.compile("PREVENTIVE_REPORT_RECORDS_YEARS = (\\d+);")
                .matcher(defaults);
        Matcher account = Pattern.compile("ACCESS_RIGHTS_RECORD_RETENTION = Period\\.ofYears\\((\\d+)\\);")
                .matcher(defaults);
        Matcher months = Pattern.compile("MAX_MONTHS = (\\d+);")
                .matcher(choices);
        if (!report.find() || !account.find() || !months.find()) {
            return new Report(List.of(
                    "ComplianceDefaults의 PREVENTIVE_REPORT_RECORDS_YEARS·ACCESS_RIGHTS_RECORD_RETENTION이나 RetentionChoices의 MAX_MONTHS를 읽지 못했습니다"),
                    false);
        }
        List<String> problems = new ArrayList<>();
        if (SiteQuestions.PREVENTIVE_REPORT_RECORDS_YEARS != Integer.parseInt(report.group(1))) {
            problems.add(
                    "불법촬영물등 신고 하한: 생성기 " + SiteQuestions.PREVENTIVE_REPORT_RECORDS_YEARS + "년, 앱 " + report.group(1)
                            + "년");
        }
        if (SiteQuestions.ACCESS_RIGHTS_RECORD_YEARS != Integer.parseInt(account.group(1))) {
            problems.add("정기 권한 점검 하한: 생성기 " + SiteQuestions.ACCESS_RIGHTS_RECORD_YEARS + "년, 앱 " + account.group(1)
                    + "년");
        }
        if (SiteQuestions.DOCUMENTS_MAX_MONTHS != Integer.parseInt(months.group(1))) {
            problems.add("기관 요청 서류 상한: 생성기 " + SiteQuestions.DOCUMENTS_MAX_MONTHS + "개월, 앱 " + months.group(1) + "개월");
        }
        List<String> lines = new ArrayList<>(problems);
        if (problems.isEmpty()) {
            lines.add("불법촬영물등 신고 " + report.group(1) + "년, 정기 권한 점검 " + account.group(1) + "년, 기관 요청 서류 상한 "
                    + months.group(1) + "개월이 같습니다");
        }
        return new Report(lines, problems.isEmpty());
    }

    // ---- ⑪ 운영 유닛의 템플릿에서 컨테이너의 제한을 뽑는다 ----

    private static final Pattern UNIT_LINE = Pattern.compile("^\"?([A-Za-z]+)=(.*?)\"?\\s*$");

    /**
     * 운영 유닛 템플릿의 자리 표시 가운데 컨테이너의 제한이 되는 것과, 권장 구성(MALWARE_SCAN=recommended)에서 서버의 {@code kasl-render}가 그 자리에 넣는 줄. 둘이
     * 같아야 한다({@code check deploy} ②-4가 채운 앱 유닛에 이 줄이 있는지 본다).
     */
    private static final Map<String, List<String>> RECOMMENDED_LINES = Map.of("@APP_MALWARE_SCAN@",
            List.of("Volume=/run/clamav:/run/clamav:ro"));

    /**
     * 권장 인프라의 운영 유닛 템플릿({@code infra/server/deploy/quadlet/app.container.in})에서 {@code podman run}의 제한 플래그를 뽑는다. 꼭 있어야
     * 하는 줄이 없으면 {@code MISSING <이름…>} 한 줄. 비밀 값과 /run 아래 볼륨은 자리 표시({@code @PROBE_SECRET@}, {@code @RUN_DIR@})로 둔다.
     */
    static List<String> unitFlags(Path unit) {
        Map<String, List<String>> keys = new LinkedHashMap<>();
        List<String> lines = new ArrayList<>();
        for (String line : Logs.lines(unit)) {
            lines.addAll(RECOMMENDED_LINES.getOrDefault(line.strip(), List.of(line)));
        }
        for (String line : lines) {
            Matcher match = UNIT_LINE.matcher(line);
            if (match.matches() && !line.startsWith("#")) {
                keys.computeIfAbsent(match.group(1), key -> new ArrayList<>())
                        .add(strip(match.group(2), '"'));
            }
        }
        List<String> flags = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        if (one(keys, "ReadOnly", missing).equals("true")) {
            flags.add("--read-only");
        } else {
            missing.add("ReadOnly=true");
        }
        if (one(keys, "ReadOnlyTmpfs", missing).equals("false")) {
            flags.add("--read-only-tmpfs=false");
        } else {
            missing.add("ReadOnlyTmpfs=false");
        }
        flags.addAll(List.of("--tmpfs", one(keys, "Tmpfs", missing)));
        flags.addAll(List.of("--cap-drop", one(keys, "DropCapability", missing)));
        if (one(keys, "NoNewPrivileges", missing).equals("true")) {
            flags.addAll(List.of("--security-opt", "no-new-privileges"));
        } else {
            missing.add("NoNewPrivileges=true");
        }
        flags.addAll(List.of("--pids-limit", one(keys, "PidsLimit", missing)));
        flags.addAll(List.of("--user", one(keys, "User", missing)));
        List<String> java = keys.getOrDefault("Environment", List.of())
                .stream()
                .filter(value -> value.startsWith("JAVA_TOOL_OPTIONS="))
                .toList();
        if (java.size() == 1) {
            flags.addAll(List.of("--env", java.getFirst()));
        } else {
            missing.add("Environment=JAVA_TOOL_OPTIONS");
        }
        // 비밀 값(Secret=…,type=mount,target=/run/kasl/secrets/<이름>,…)과 /run 아래의 볼륨: Podman이 저절로 붙이는 /run의 tmpfs를
        // 꺼도(ReadOnlyTmpfs=false) 마운트 지점이 만들어지는지 보려고 같은 옵션으로 하나씩 연결한다.
        // 이름과 호스트 쪽 폴더는 이 검사가 채운다(@PROBE_SECRET@, @RUN_DIR@)
        Set<String> secretOptions = new TreeSet<>();
        for (String value : keys.getOrDefault("Secret", List.of())) {
            String[] parts = value.split(",", -1);
            List<String> options = new ArrayList<>();
            for (String option : Arrays.asList(parts)
                    .subList(1, parts.length)) {
                options.add(option.startsWith("target=/run/kasl/secrets/") ? "target=/run/kasl/secrets/" : option);
            }
            secretOptions.add(String.join(",", options));
        }
        String secret = secretOptions.size() == 1
                ? secretOptions.iterator()
                        .next()
                : "";
        if (secretOptions.size() == 1 && secret.contains("type=mount") && (secret + ",").contains(
                "target=/run/kasl/secrets/,")) {
            flags.addAll(List.of("--secret", "@PROBE_SECRET@,"
                    + secret.replace("target=/run/kasl/secrets/", "target=/run/kasl/secrets/tplcheck.probe")));
        } else {
            missing.add("Secret=…,type=mount,target=/run/kasl/secrets/…(모든 줄이 같은 선택 사항)");
        }
        List<String[]> runVolumes = new ArrayList<>();
        for (String value : keys.getOrDefault("Volume", List.of())) {
            String[] parts = value.split(":", -1);
            if (parts.length > 1 && !parts[1].isEmpty() && parts[1].startsWith("/run/")) {
                runVolumes.add(parts);
            }
        }
        if (runVolumes.size() == 1 && runVolumes.getFirst().length == 3) {
            flags.addAll(List.of("--volume", "@RUN_DIR@:" + runVolumes.getFirst()[1] + ":" + runVolumes.getFirst()[2]));
        } else {
            missing.add("Volume=…:/run/…(하나)");
        }
        if (!missing.isEmpty()) {
            return List.of("MISSING " + String.join(" ", missing));
        }
        return flags;
    }

    private static String one(Map<String, List<String>> keys, String key, List<String> missing) {
        List<String> values = keys.getOrDefault(key, List.of());
        if (values.size() != 1) {
            missing.add(key);
            return "";
        }
        return values.getFirst();
    }

    private static String strip(String text, char c) {
        int start = 0;
        int end = text.length();
        while (start < end && text.charAt(start) == c) {
            start++;
        }
        while (end > start && text.charAt(end - 1) == c) {
            end--;
        }
        return text.substring(start, end);
    }

    // ---- ⑬ 견본을 더한 사이트의 산출물 ----

    static Report demoArtifacts(Path site, int emptyTests) {
        Path backend = site.resolve("backend");
        List<String> lines = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        TestCounts counts = testCounts(backend);
        lines.add("백엔드 테스트: 클래스 " + counts.classes() + "개(빈 사이트 " + emptyTests + "개), 테스트 " + counts.tests() + "개, 실패 "
                + counts.failures() + "개");
        if (counts.classes() <= emptyTests || counts.failures() > 0) {
            problems.add("견본의 테스트가 실행되지 않았거나 실패했습니다");
        }
        Path jar = bootJars(backend).getFirst();
        try (ZipFile archive = new ZipFile(jar.toFile())) {
            Pattern board = Pattern.compile("BOOT-INF/lib/kasl-board-[^/]*\\.jar$");
            if (archive.stream()
                    .noneMatch(entry -> board.matcher(entry.getName())
                            .find())) {
                problems.add("실행 jar에 kasl-board가 없습니다");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        JsonNode manifest = manifest(jar);
        List<String> patterns = routePatterns(manifest);
        lines.add("프론트 산출물: 라우트 " + repr(patterns) + ", 언어 " + repr(py(manifest.path("site")
                .path("locales"))) + ", 다크 모드 " + String.valueOf(py(
                        manifest.path("site")
                                .path("themeDark"))));
        for (String needed : List.of("/example-posts", "/example-posts/:id", "/example-ordered", "/example-page",
                "/contact", "/boards/:slug")) {
            if (!patterns.contains(needed)) {
                problems.add("라우트 목록에 없습니다: " + needed);
            }
        }
        if (!List.of("ko", "en")
                .equals(py(manifest.path("site")
                        .path("locales")))) {
            problems.add("언어 목록이 [ko, en]이 아닙니다");
        }
        problems.forEach(problem -> lines.add("문제: " + problem));
        return new Report(lines, problems.isEmpty());
    }

    // ---- 도우미 ----

    /** 값을 찍는 표기(Python의 repr): 문자열은 작은따옴표, 목록은 [a, b], null은 None. */
    static String repr(@Nullable Object value) {
        if (value == null) {
            return "None";
        }
        if (value instanceof String text) {
            return "'" + text.replace("\\", "\\\\")
                    .replace("'", "\\'") + "'";
        }
        if (value instanceof Boolean flag) {
            return flag ? "True" : "False";
        }
        if (value instanceof List<?> list) {
            List<String> items = new ArrayList<>();
            list.forEach(item -> items.add(repr(item)));
            return "[" + String.join(", ", items) + "]";
        }
        if (value instanceof Map<?, ?> map) {
            List<String> items = new ArrayList<>();
            map.forEach((key, item) -> items.add(repr(key) + ": " + repr(item)));
            return "{" + String.join(", ", items) + "}";
        }
        return value.toString();
    }

    /** YAML 문서 하나를 읽는다. 임의의 클래스를 만들지 않는 {@link SafeConstructor}를 쓴다. */
    static @Nullable Object yaml(String text) {
        return new Yaml(new SafeConstructor(new LoaderOptions())).load(text);
    }

    /** 파일이 있고 모든 줄바꿈이 CRLF인가(끝에 줄바꿈이 없는 마지막 줄은 괜찮다). */
    static boolean crlfOnly(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return false;
        }
        byte[] data = Files.readAllBytes(file);
        for (int i = 0; i < data.length; i++) {
            if (data[i] == '\n' && (i == 0 || data[i - 1] != '\r')) {
                return false;
            }
        }
        return true;
    }

    /** JSON 값을 {@link #repr}가 찍을 수 있는 Java 값(문자열, 참·거짓, 정수, 목록, 맵, null)으로 바꾼다. */
    static @Nullable Object py(JsonNode node) {
        if (node.isString()) {
            return node.asString();
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        if (node.isIntegralNumber()) {
            return node.bigIntegerValue();
        }
        if (node.isArray()) {
            List<@Nullable Object> list = new ArrayList<>();
            node.forEach(item -> list.add(py(item)));
            return list;
        }
        if (node.isObject()) {
            Map<String, @Nullable Object> map = new LinkedHashMap<>();
            node.properties()
                    .forEach(entry -> map.put(entry.getKey(), py(entry.getValue())));
            return map;
        }
        if (node.isNumber()) {
            return node.asString();
        }
        return null;
    }

    /**
     * 두 폴더의 {@code dir} 아래에서 내용이 다르거나 한쪽에만 있는 파일({@code dir}을 붙인 상대 경로, {@code /}, 이름 순). 만든 사이트의 생성 파일과 템플릿 원본을 비교할 때
     * 쓴다.
     */
    static List<String> differingGenerated(Path made, Path template, String dir) throws IOException {
        Set<String> names = new TreeSet<>();
        for (Path base : List.of(made, template)) {
            Path folder = base.resolve(dir);
            if (!Files.isDirectory(folder)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(folder)) {
                files.filter(Files::isRegularFile)
                        .forEach(file -> names.add(dir + "/" + folder.relativize(file)
                                .toString()
                                .replace('\\', '/')));
            }
        }
        List<String> differ = new ArrayList<>();
        for (String name : names) {
            Path left = made.resolve(name);
            Path right = template.resolve(name);
            if (!Files.isRegularFile(left) || !Files.isRegularFile(right) || Files.mismatch(left, right) >= 0) {
                differ.add(name);
            }
        }
        return differ;
    }

    static JsonNode json(Path file) {
        return JSON.readTree(read(file));
    }

    static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] readBytes(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static long size(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] entry(ZipFile archive, String name) throws IOException {
        ZipEntry entry = archive.getEntry(name);
        if (entry == null) {
            throw new IOException("jar에 없습니다: " + name);
        }
        try (InputStream in = archive.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    private static int indexOf(byte[] data, byte[] needle) {
        outer : for (int i = 0; i + needle.length <= data.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (data[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static List<String> findAll(String regex, String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = Pattern.compile(regex)
                .matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    /** 폴더 바로 아래의 이름들. */
    static Set<String> fileNames(Path dir) {
        Set<String> names = new TreeSet<>();
        if (!Files.isDirectory(dir)) {
            return names;
        }
        try (Stream<Path> entries = Files.list(dir)) {
            entries.forEach(path -> names.add(path.getFileName()
                    .toString()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return names;
    }

    /** 폴더 바로 아래에서 이름이 {@code suffix}로 끝나는 파일(이름 순). 폴더가 없으면 빈 목록. */
    static List<Path> list(Path dir, String suffix) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(dir)) {
            return entries.filter(path -> path.getFileName()
                    .toString()
                    .endsWith(suffix) && Files.isRegularFile(path))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 권장 인프라의 명령 경로(kasl-infra-tools의 명령 제공자). kaslInfra=none 사이트의 {@code ./kasl --list}에 없어야 한다. */
    static final List<String> INFRA_COMMANDS = List.of("ops prepare server", "ops add server", "ops deploy",
            "ops push secrets",
            "ops install server-tools",
            "ops check site-conf");

    /**
     * {@code ./kasl --list}의 출력(한 줄에 {@code <경로>}, 빈칸 2개 이상, {@code <설명>})에서 명령 경로들. 경로는 낱말 여러 개가 빈칸 하나로 띄워져 있으므로 빈칸 2개
     * 이상으로 나눈 앞부분을 읽는다. 빈 줄은 건너뛴다.
     */
    static List<String> listedCommands(List<String> lines) {
        List<String> names = new ArrayList<>();
        for (String line : lines) {
            String stripped = line.strip();
            if (!stripped.isEmpty()) {
                names.add(stripped.split("\\s{2,}", 2)[0]);
            }
        }
        return names;
    }

    /**
     * 두 사이트 폴더에서 다른 파일(한쪽에만 있거나 내용이 다른 것)의 상대 경로({@code /} 구분, 이름 순). {@code .git}은 보지 않는다(만든 방법에 따라 있거나 없다).
     */
    static List<String> differingFiles(Path a, Path b) {
        Map<String, Path> left = regularFiles(a);
        Map<String, Path> right = regularFiles(b);
        Set<String> names = new TreeSet<>(left.keySet());
        names.addAll(right.keySet());
        List<String> differ = new ArrayList<>();
        for (String name : names) {
            Path one = left.get(name);
            Path other = right.get(name);
            try {
                if (one == null || other == null || Files.mismatch(one, other) != -1) {
                    differ.add(name);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return differ;
    }

    private static Map<String, Path> regularFiles(Path dir) {
        Map<String, Path> files = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(Files::isRegularFile)
                    .forEach(path -> {
                        Path relative = dir.relativize(path);
                        if (!relative.startsWith(".git")) {
                            files.put(relative.toString()
                                    .replace('\\', '/'), path);
                        }
                    });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }
}
