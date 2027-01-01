package dev.isaacwell.kasl.repotools.checkall;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.InstalledModules;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.repotools.e2econtainer.EngineScope;
import dev.isaacwell.kasl.repotools.e2econtainer.FailedRerun;
import dev.isaacwell.kasl.repotools.e2ereal.E2eReal;

/**
 * 실제 검사의 단계. 검사 명령은 저장소 루트의 실행 스크립트({@code kasl-repo}, Windows는 {@code kasl-repo.cmd})로 경로를 주어 부른다. 실행 스크립트가 준
 * {@code KASL_DEV_LAUNCHED}가 남아 있어 하위 실행 스크립트는 설치를 건너뛴다.
 *
 * <p>
 * 뒤 단계는 준비가 만든 산출물(코어·데모 dist, 실행 jar)을 다시 만들지 않는다: {@code KASL_*_SKIP_BUILD}를 그 단계의 명령에만 준다.
 */
final class RealStages implements StageTable {

    /** {@code npm run check}의 동시 부분 수를 정하는 환경 변수({@code frontend/scripts/check.js}의 {@code JOBS_ENV}). */
    static final String FRONTEND_JOBS_ENV = "KASL_CHECK_JOBS";

    private final Path root;

    RealStages(Path root) {
        this.root = root;
    }

    /**
     * {@code ./kasl-repo <경로…> [인자…]}(Windows는 {@code kasl-repo.cmd}). 경로는 단어마다 인자를 따로 준다(예:
     * {@code "check", "deploy"}).
     */
    static List<String> kaslDev(Path root, String... args) {
        List<String> command = new ArrayList<>();
        command.add(root.resolve(Os.isWindows() ? "kasl-repo.cmd" : "kasl-repo")
                .toString());
        command.addAll(List.of(args));
        return command;
    }

    private List<String> kaslDev(String... args) {
        return kaslDev(root, args);
    }

    private static List<String> npm(String... args) {
        List<String> command = new ArrayList<>();
        command.add(Tools.npm());
        command.addAll(List.of(args));
        return command;
    }

    /**
     * 프론트 단계가 쓰는 의존성. 저장소에 없으므로(깨끗한 복제본) 없거나 잠금 파일과 다르면 잠금 파일대로 받는다({@link FrontendModules}와 같은 명령).
     */
    private int ensureFrontendModules(StageIo io) {
        Path frontend = root.resolve("frontend");
        if (FrontendModules.state(frontend) == InstalledModules.State.CURRENT) {
            return 0;
        }
        InstalledModules.beforeInstall(frontend);
        int code = io.exec(npm("--prefix", frontend.toString(), "ci", "--ignore-scripts", "--no-audit", "--no-fund"));
        if (code == 0) {
            InstalledModules.afterInstall(frontend);
        }
        return code;
    }

    /** 명령을 차례로 돌리고 처음 실패한 종료 코드에서 멈춘다. */
    @FunctionalInterface
    private interface Step {
        int run() throws Exception;
    }

    private static int all(Step... steps) throws Exception {
        for (Step step : steps) {
            int code = step.run();
            if (code != 0) {
                return code;
            }
        }
        return 0;
    }

    /**
     * frontend 단계({@code npm run check})에만 주는 환경 변수. {@code --jobs 1}은 모두 차례로 돌린다는 뜻이므로 단계 안의 부분도 하나씩 돌게
     * {@code KASL_CHECK_JOBS=1}을 준다. 아니면 아무것도 주지 않아 물려받은 {@code KASL_CHECK_JOBS}나 예산을 따른다.
     */
    static Map<String, String> frontendEnv(Options options) {
        return Integer.valueOf(1)
                .equals(options.jobs()) ? Map.of(FRONTEND_JOBS_ENV, "1") : Map.of();
    }

    /**
     * 화면 E2E·실제 서버 E2E 명령에 더할 기록 옵션. 기본은 {@value FailedRerun#OPTION}: 첫 실행은 trace·스크린샷 없이 돌리고, 실패한 테스트만 기록을 켜고 다시 돌린다.
     * {@code --trace-first-run}이면 아무것도 더하지 않는다: 첫 실행부터 기록해 실패한 테스트의 trace를 남기고({@code retain-on-failure}) 다시 돌리지 않는다.
     */
    static List<String> recordingArgs(Options options) {
        return options.traceFirstRun() ? List.of() : List.of(FailedRerun.OPTION);
    }

    /**
     * 화면 E2E·실제 서버 E2E 명령의 환경 변수: 준비가 만든 것을 쓰고, 첫 실패의 자료를 단계의 기록 옆 {@code <단계>-first-failures/}에 남긴다. CI는 기록 폴더만 첨부로
     * 올리므로 Playwright의 결과 폴더에 둔 것은 남지 않는다. 앞선 실행의 자료는 여기서 지운다.
     */
    static Map<String, String> e2eEnv(Path log) {
        String step = log.getFileName()
                .toString()
                .replaceFirst("\\.log$", "");
        Path evidence = log.resolveSibling(step + "-first-failures")
                .toAbsolutePath();
        FileOps.deleteRecursively(evidence);
        return Map.of("KASL_E2E_SKIP_BUILD", "1", FailedRerun.EVIDENCE_ENV, evidence.toString());
    }

    /** 실제 서버 E2E에 넘길 엔진 옵션: 세 엔진이면 {@value EngineScope#OPTION}, 기본이면 Chromium의 {@code --project}. */
    static String realEngineArg(Options options) {
        return options.everyEngine() ? EngineScope.OPTION : "--project=" + EngineScope.DEFAULT;
    }

    @Override
    public StageJob job(String step, Options options, int workers) {
        Stages.UiTask ui = Stages.ui(step);
        if (ui != null) {
            // 가짜 API 화면 E2E는 엔진 하나짜리 test ui다: 브라우저는 작업마다 자기 컨테이너, Playwright 테스트 러너와 개발 서버는 이 PC.
            // 일꾼 수는 대기열이 시작하기 전에 정한 값을 넘긴다(실행마다 같게). 코어·데모 dist와 스타일 가이드 번들은 준비가 만들었다
            List<String> command = kaslDev("test", "ui", ui.suite(), "--project=" + ui.engine());
            if (ui.suite()
                    .equals("demo")) {
                command.add("--project=public-" + ui.engine());
            }
            command.add("--workers=" + workers);
            command.addAll(recordingArgs(options));
            return io -> all(() -> ensureFrontendModules(io), () -> io.exec(command, e2eEnv(io.logFile())));
        }
        return switch (step) {
            // gitleaks(지금 트리의 비밀 값) 다음 규칙 검사(비밀 값·개인정보 형식, 내부 주소, 금지 단어)
            case "leaks" -> io -> io.exec(options.requireGitleaks()
                    ? kaslDev("check", "leaks", "--require-gitleaks")
                    : kaslDev("check", "leaks"));
            case "manual-operator" ->
                io -> all(() -> ensureFrontendModules(io), () -> io.exec(kaslDev("check", "manual", "operator")));
            // 전체 검사는 앞선 실행의 테스트 결과를 다시 쓰지 않는다: 테스트를 늘 처음부터 돌린다. 데몬을 남기지 않아 뒤 단계의 메모리를 비운다
            case "backend" ->
                io -> io.exec(kaslDev("build", "backend", "--rerun-tests", "--check-generated", "--no-daemon"));
            case "frontend" -> io -> io.exec(kaslDev("build", "frontend", "--check-generated"), frontendEnv(options));
            case "deploy" -> io -> io.exec(kaslDev("check", "deploy"));
            // 정적 분석: 저장소 전체 Semgrep, 규칙의 견본, hadolint, 사이트 템플릿 워크플로의 actionlint·zizmor
            case "code" -> io -> io.exec(kaslDev("check", "code"));
            case "schema-sql" -> io -> io.exec(kaslDev("check", "schema-sql"));
            // 커밋된 사이트용 API 목록을 직전 릴리스와 비교한다. 목록이 지금 코드와 같은지는 backend·frontend의 --check-generated가 본다
            case "public-api" -> io -> io.exec(kaslDev("check", "public-api"));
            // 잠금 파일 검사: 빈 Gradle 캐시로 검증 파일에 빠진 항목이 없는지(입력이 마지막 통과 때와 같으면 바로 끝난다)와 package-lock.json이
            // package.json과 맞는지
            case "dependency-locks" -> io -> io.exec(kaslDev("check", "dependency-locks"));
            case "upgrade" -> io -> io.exec(kaslDev("test", "upgrade"), Map.of("KASL_UPGRADE_SKIP_BUILD", "1"));
            case "new-site" -> io -> all(() -> ensureFrontendModules(io),
                    () -> io.exec(kaslDev("test", "new-site", "--image", "--with-demo", "--check-generated"),
                            Map.of("KASL_CHECK_SKIP_CORE_BUILD", "1")));
            case "e2e" -> {
                List<String> command = kaslDev("test", "e2e", "demo");
                command.add(realEngineArg(options));
                command.addAll(recordingArgs(options));
                yield io -> all(() -> ensureFrontendModules(io), () -> io.exec(command, e2eEnv(io.logFile())));
            }
            default -> throw new IllegalArgumentException("모르는 단계: " + step);
        };
    }

    @Override
    public StageJob prepare(Stages.PrepareParts parts) {
        return io -> {
            if (ensureFrontendModules(io) != 0) {
                return 1;
            }
            if (parts.core()) {
                io.log()
                        .println("== 코어 프론트 패키지 빌드");
                if (io.exec(npm("--prefix", "frontend", "run", "build", "-w", "@isaacwell/kasl")) != 0) {
                    return 1;
                }
            }
            if (parts.sellingJar()) {
                // 같은 dist/에 기록하므로 다른 작업이 읽는 기본 구성보다 먼저 만든다
                io.log()
                        .println("== 판매하는 데모 사이트의 프론트 빌드와 실행 jar");
                if (all(() -> io.exec(List.of("node", "frontend/scripts/link-demo-site.js")),
                        () -> io.exec(npm("--prefix", "examples/demo-site/frontend", "run", "build:selling")),
                        () -> io.exec(demoJarTask("bootDevJar"))) != 0) {
                    return 1;
                }
                E2eReal.keepSellingJar(root);
            }
            if (parts.demo()) {
                io.log()
                        .println("== 데모 사이트 프론트 빌드");
                if (all(() -> io.exec(List.of("node", "frontend/scripts/link-demo-site.js")),
                        () -> io.exec(npm("--prefix", "examples/demo-site/frontend", "run", "build"))) != 0) {
                    return 1;
                }
            }
            if (parts.styleguide()) {
                io.log()
                        .println("== 스타일 가이드 E2E 번들");
                if (io.exec(npm("--prefix", "frontend", "run", "e2e:bundle", "-w", "@isaacwell/kasl")) != 0) {
                    return 1;
                }
            }
            if (parts.devJar()) {
                io.log()
                        .println("== 데모 사이트의 개발용 실행 jar (:demo-site:bootDevJar)");
                if (io.exec(demoJarTask("bootDevJar")) != 0) {
                    return 1;
                }
            }
            if (parts.releaseJar()) {
                io.log()
                        .println("== 데모 사이트의 배포용 실행 jar (:demo-site:bootJar)");
                if (io.exec(demoJarTask("bootJar")) != 0) {
                    return 1;
                }
            }
            return 0;
        };
    }

    private List<String> demoJarTask(String task) {
        return List.of(Tools.gradlew(root)
                .toString(), "--no-daemon", "--quiet", ":demo-site:" + task);
    }

    @Override
    public ExpectedCheck expected() {
        return RealStages::checkExpected;
    }

    /**
     * {@code ./kasl-repo check expected <고정값의 이름> <기록> <고정값>}. 결과를 따로 받았다가 단계의 기록 끝에 붙인다(그 명령이 읽는 파일에 함께 쓰지 않게).
     */
    static int checkExpected(StageIo io, String name, Path log, Path expectedFile) throws IOException {
        Path result = log.resolveSibling(name + ".expected");
        Files.deleteIfExists(result);
        int code = io.exec(kaslDev(io.root(), "check", "expected", name, log.toString(), expectedFile.toString()),
                Map.of(), result);
        if (Files.exists(result)) {
            io.log()
                    .write(Files.readAllBytes(result));
            io.log()
                    .flush();
            Files.delete(result);
        }
        return code;
    }
}
