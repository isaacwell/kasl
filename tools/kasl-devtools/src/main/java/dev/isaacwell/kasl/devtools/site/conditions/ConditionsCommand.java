package dev.isaacwell.kasl.devtools.site.conditions;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.e2ereal.SiteE2eReal;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;
import dev.isaacwell.kasl.newsite.text.GuideText;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code site conditions [--no-build]} — 무엇이 켜졌고 어디서 왔는지 보인다(Spring Boot의 조건 평가 보고에 해당).
 *
 * <ul>
 * <li>백엔드: 실행 jar({@code ./gradlew bootDevJar}, {@code --no-build}면 이미 만든 것)를 {@code --kasl.mode=conditions}로 띄워 JSON 줄
 * ({@code {"kind":"module|bean|property","name":…,"source":"kasl|site","where":…}})을 받는다. 개발용
 * DB({@code ./kasl start --no-app}의 상태 파일)를 쓴다. 상태 파일이 없으면 이 쪽을 건너뛰고 알린다.</li>
 * <li>프론트: {@code kasl()} Vite 플러그인이 개발 서버를 띄우거나 빌드할 때 쓰는 {@code frontend/build/kasl-conditions.json}(배열, 같은 모양, kind
 * {@code slot|route}). 없으면 알린다.</li>
 * </ul>
 *
 * 줄은 그대로(JSON 줄) 찍어 다른 도구로 거를 수 있게 한다. 한쪽이라도 보였으면 0, 둘 다 없으면 1이다.
 */
public final class ConditionsCommand implements Command {

    static final String USAGE = "사용법: ./kasl site conditions [--no-build]   (--no-build: 실행 jar를 다시 만들지 않고 이미 만든 것을 사용합니다)";

    static final String FRONTEND_REPORT = "frontend/build/kasl-conditions.json";

    private static final ObjectMapper JSON = JsonMapper.builder()
            .build();
    private static final Pattern ENV_LINE = Pattern.compile("^[A-Z0-9_]+=");

    @Override
    public String name() {
        return "site conditions";
    }

    @Override
    public String summary() {
        return "활성화된 모듈, 덮어쓴 빈·부품, 설정의 출처를 표시합니다(백엔드는 개발용 DB로 앱을 실행해서, 프론트는 빌드 보고에서)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.SITE;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) throws IOException {
        boolean build = true;
        for (String arg : args) {
            if (arg.equals("--no-build")) {
                build = false;
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        PrintStream out = context.out();
        out.println("== 백엔드 (--kasl.mode=conditions)");
        boolean backend = backend(context, build);
        out.println("== 프론트 (" + FRONTEND_REPORT + ")");
        boolean frontend = frontend(context.root(), out);
        return backend || frontend ? Exit.OK : Exit.FAIL;
    }

    private static boolean backend(Context context, boolean build) throws IOException {
        PrintStream out = context.out();
        Path root = context.root();
        ServicesSettings services;
        try {
            services = ServicesSettings.forSite(context);
        } catch (DevToolException e) {
            out.println("알림: 백엔드를 건너뜁니다: " + e.getMessage());
            return false;
        }
        Path state = services.stateFile();
        if (!Files.isRegularFile(state)) {
            out.println(GuideText
                    .fold("알림: 백엔드를 건너뜁니다: 개발용 DB가 없습니다(./kasl start --no-app을 먼저 실행하세요): " + root.relativize(state)));
            return false;
        }
        Path workDir = root.resolve("build/kasl-conditions");
        Files.createDirectories(workDir);
        Path log = workDir.resolve("app.log");
        if (build) {
            Path buildLog = workDir.resolve("bootjar.log");
            if (!Proc.of(Tools.gradlew(root)
                    .toString(), "--quiet", "bootDevJar")
                    .dir(root)
                    .stdout(Sink.file(buildLog))
                    .mergeStderr()
                    .run()
                    .ok()) {
                out.println("알림: 백엔드를 건너뜁니다: bootDevJar가 실패했습니다(기록: " + root.relativize(buildLog) + ")");
                return false;
            }
        }
        Path jar = jarIn(root.resolve(SiteE2eReal.DEV_LIBS));
        if (jar == null) {
            out.println("알림: 백엔드를 건너뜁니다: 실행 jar가 없습니다(./gradlew bootDevJar)");
            return false;
        }
        Map<String, String> env = appEnv(Files.readAllLines(state, StandardCharsets.UTF_8), services.site(), workDir);
        ProcResult result = Proc.javaJar(jar, List.of("--kasl.mode=conditions"))
                .dir(root)
                .env(env)
                .capture()
                .timeout(Duration.ofMinutes(3))
                .run();
        Files.writeString(log, result.stdout() + result.stderr(), StandardCharsets.UTF_8);
        List<String> lines = reportLines(result.stdout());
        if (!result.ok() || lines.isEmpty()) {
            out.println(
                    GuideText.fold("알림: 백엔드의 보고를 받지 못했습니다(종료 코드 " + result.exitCode() + ", 기록: " + root.relativize(log)
                            + "). 이 KASL 버전의 앱이 --kasl.mode=conditions를 지원하는지 확인하세요"));
            return false;
        }
        lines.forEach(out::println);
        return true;
    }

    private static boolean frontend(Path root, PrintStream out) throws IOException {
        Path report = root.resolve(FRONTEND_REPORT);
        if (!Files.isRegularFile(report)) {
            out.println(GuideText.fold("알림: 프론트의 보고가 아직 없습니다: ./kasl dev나 ./kasl build를 한 번 실행하면 생깁니다"));
            return false;
        }
        JsonNode array;
        try {
            array = JSON.readTree(Files.readString(report, StandardCharsets.UTF_8));
        } catch (JacksonException e) {
            out.println("알림: 프론트의 보고를 JSON으로 읽지 못했습니다: " + e.getOriginalMessage());
            return false;
        }
        if (!array.isArray()) {
            out.println("알림: 프론트의 보고가 배열이 아닙니다: " + FRONTEND_REPORT);
            return false;
        }
        for (JsonNode item : array) {
            out.println(JSON.writeValueAsString(item));
        }
        return true;
    }

    /** 앱의 출력에서 보고 줄(<code>{"kind":</code>로 시작하는 JSON 객체 줄)만. 로그가 같은 표준 출력에 섞인다. */
    static List<String> reportLines(String stdout) {
        List<String> lines = new ArrayList<>();
        for (String raw : stdout.split("\n", -1)) {
            String line = raw.strip();
            if (!line.startsWith("{\"kind\":")) {
                continue;
            }
            try {
                JsonNode node = JSON.readTree(line);
                if (node.isObject() && node.has("kind")) {
                    lines.add(line);
                }
            } catch (JacksonException e) {
                // 로그 줄이다
            }
        }
        return lines;
    }

    /** 앱에 줄 환경 변수: 개발용 컨테이너 상태 파일의 {@code ^[A-Z0-9_]+=} 줄과 사이트 코드, 파일 폴더. */
    static Map<String, String> appEnv(List<String> stateLines, String site, Path workDir) {
        Map<String, String> env = new LinkedHashMap<>();
        for (String raw : stateLines) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (ENV_LINE.matcher(line)
                    .find()) {
                int equals = line.indexOf('=');
                env.put(line.substring(0, equals), line.substring(equals + 1));
            }
        }
        env.put("KASL_SITE_CODE", site);
        env.put("KASL_FILES_DIR", workDir.resolve("uploads")
                .toString());
        return env;
    }

    private static @Nullable Path jarIn(Path libs) throws IOException {
        if (!Files.isDirectory(libs)) {
            return null;
        }
        try (Stream<Path> files = Files.list(libs)) {
            return files.filter(file -> {
                String name = String.valueOf(file.getFileName());
                return name.endsWith(".jar") && !name.endsWith("-plain.jar");
            })
                    .sorted()
                    .findFirst()
                    .orElse(null);
        }
    }
}
