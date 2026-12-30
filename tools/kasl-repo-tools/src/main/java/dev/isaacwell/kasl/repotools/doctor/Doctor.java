package dev.isaacwell.kasl.repotools.doctor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Host;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Runner;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 개발 환경을 항목마다 점검한다. 명령은 {@link Host#runner()}로만 부르고 파일은 저장소와 {@link Host#env}가 가리키는 곳만 읽는다. 테스트가 가짜 실행기와 임시 폴더로 OS와 버전
 * 출력을 흉내 낼 수 있게 하기 위해서다.
 */
final class Doctor {

    /** 항목의 상태. */
    enum Status {
        OK("통과"), MISSING("없음"), VERSION("버전 맞지 않음"), PROBLEM("문제"), WARN("확인 필요");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        String label() {
            return label;
        }
    }

    /**
     * 항목 하나의 결과.
     *
     * @param title
     *            항목 이름
     * @param required
     *            필수인가. 선택 항목은 없어도 {@code check all}이 그 검사를 "건너뛴 검사"로 적고 계속한다
     * @param status
     *            상태
     * @param detail
     *            찾은 것(버전 등) 또는 무엇이 없는지
     * @param why
     *            왜 필요한지(어느 검사가 못 도는지). 통과면 찍지 않는다
     * @param fix
     *            그대로 실행할 설치 명령과 안내 줄
     */
    record Finding(String title, boolean required, Status status, String detail, String why, List<String> fix) {

        /** 필수 항목이 갖춰지지 않았는가(종료 코드 1). 확인 필요(WARN)는 세지 않는다. */
        boolean blocking() {
            return required && status != Status.OK && status != Status.WARN;
        }
    }

    private static final Pattern JAVA_VERSION = Pattern.compile("version \"([0-9]+)([^\"]*)\"");

    private static final Pattern JAVA_PIN = Pattern.compile("^java\\s*=\\s*\"([0-9]+)\"", Pattern.MULTILINE);

    /** Windows의 Docker 기본 파이프 이름. Testcontainers는 DOCKER_HOST가 없으면 {@code npipe:////./pipe/docker_engine}을 쓴다. */
    static final String DEFAULT_PIPE = "docker_engine";

    /** Windows의 기본 파이프가 있는가. */
    enum PipeState {
        PRESENT, ABSENT, UNKNOWN
    }

    private static final String SOCKET_TITLE = "컨테이너 소켓(DOCKER_HOST)";

    private static final String SOCKET_WHY = "통합 테스트(Testcontainers)가 이 소켓으로 PostgreSQL 18 컨테이너를 실행합니다. 없으면 ./gradlew build의 통합 테스트가 \"컨테이너 환경을 찾지 못한다\"는 오류로 실패합니다.";

    /**
     * 조치 명령은 한 줄에 하나씩 쓴다: 명령을 잇는 기호가 셸마다 다르다({@code &&}는 Windows PowerShell 5.1에 없고, {@code ;}는 명령 프롬프트에서 명령을 나누지 않는다).
     * 폴더를 옮기는 명령({@code cd})도 쓰지 않는다: 여러 항목의 조치를 같은 창에서 이어서 실행해도 폴더가 바뀌지 않는다.
     */
    private static final String INSTALL_FRONTEND = "./kasl-repo build frontend";

    private final Host host;
    private final Path root;
    private final String browserImage;
    private final Supplier<PipeState> defaultPipe;

    /**
     * @param browserImage
     *            화면 E2E의 브라우저를 돌리는 Playwright 컨테이너 이미지
     */
    Doctor(Host host, Path root, String browserImage) {
        this(host, root, browserImage, Doctor::probeDefaultPipe);
    }

    /**
     * @param defaultPipe
     *            Windows에서 DOCKER_HOST가 없을 때만 부르는, 기본 파이프({@value #DEFAULT_PIPE})의 유무
     */
    Doctor(Host host, Path root, String browserImage, Supplier<PipeState> defaultPipe) {
        this.host = host;
        this.root = root;
        this.browserImage = browserImage;
        this.defaultPipe = defaultPipe;
    }

    /** 모든 항목. */
    List<Finding> all() {
        List<Finding> findings = new ArrayList<>();
        findings.add(jdk());
        findings.add(node());
        findings.add(podman());
        findings.add(socket());
        findings.addAll(browsers());
        findings.add(linuxCheck());
        findings.add(uv());
        return findings;
    }

    private boolean windows() {
        return host.os() == Os.WINDOWS;
    }

    private ProcResult run(String... command) {
        return host.runner()
                .run(command);
    }

    private static boolean notFound(ProcResult result) {
        return result.exitCode() == Runner.NOT_FOUND;
    }

    private static String firstLine(ProcResult result) {
        String line = result.firstLine();
        return line == null ? "" : line.strip();
    }

    // ---- JDK ----

    /** 저장소가 정한 JDK 버전({@code gradle/libs.versions.toml}의 {@code java}). 읽지 못하면 25. */
    int requiredJava() {
        try {
            Matcher matcher = JAVA_PIN.matcher(Files.readString(root.resolve("gradle/libs.versions.toml"),
                    StandardCharsets.UTF_8));
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
        } catch (IOException e) {
            // 기본값을 쓴다
        }
        return 25;
    }

    Finding jdk() {
        int wanted = requiredJava();
        String title = "JDK " + wanted;
        String why = "백엔드 빌드(./gradlew build)와 개발용 명령(./kasl-repo)이 이 JDK로 실행됩니다. 버전이 다르거나 컴파일러(javac)가 없으면 빌드가 시작되지 않습니다.";
        List<String> fix = windows()
                ? List.of("winget search Temurin", "winget install --id <위 목록의 " + wanted + " JDK 식별자> -e",
                        "(설치할 때 JAVA_HOME 설정을 선택하세요. 안내: docs/dev-setup/windows.md 2절)")
                : List.of("sdk list java", "sdk install java <" + wanted + "으로 시작하는 -tem 식별자>",
                        "(SDKMAN!. 설치와 JAVA_HOME 설정: docs/dev-setup/" + (host.os() == Os.MAC ? "macos" : "linux")
                                + ".md 2절)");
        String javaHome = host.env("JAVA_HOME");
        String exe = windows() ? ".exe" : "";
        String java = javaHome == null
                ? "java"
                : Path.of(javaHome, "bin", "java" + exe)
                        .toString();
        String javac = javaHome == null
                ? "javac"
                : Path.of(javaHome, "bin", "javac" + exe)
                        .toString();
        String where = javaHome == null ? "PATH의 java" : "JAVA_HOME";
        ProcResult version = run(java, "-version");
        if (notFound(version)) {
            return new Finding(title, true, Status.MISSING, where + "에 java가 없습니다", why, fix);
        }
        Matcher matcher = JAVA_VERSION.matcher(version.out());
        if (!matcher.find()) {
            return new Finding(title, true, Status.PROBLEM, "java -version의 출력을 읽지 못했습니다: " + firstLine(version), why,
                    fix);
        }
        String found = matcher.group(1) + matcher.group(2);
        if (Integer.parseInt(matcher.group(1)) != wanted) {
            return new Finding(title, true, Status.VERSION, found + " (" + where + ", " + wanted + "이어야 합니다)", why,
                    fix);
        }
        if (notFound(run(javac, "-version"))) {
            return new Finding(title, true, Status.MISSING, found + "이지만 javac가 없습니다(실행만 하는 JRE입니다)", why, fix);
        }
        return new Finding(title, true, Status.OK, found + " (" + where + ")", why, fix);
    }

    // ---- Node ----

    private @Nullable JsonNode packageJson() {
        try {
            return new ObjectMapper().readTree(Files.readString(root.resolve("frontend/package.json"),
                    StandardCharsets.UTF_8));
        } catch (IOException | JacksonException e) {
            return null;
        }
    }

    private @Nullable String nvmrc() {
        try {
            String text = Files.readString(root.resolve("frontend/.nvmrc"), StandardCharsets.UTF_8)
                    .strip();
            return text.isEmpty() ? null : text;
        } catch (IOException e) {
            return null;
        }
    }

    Finding node() {
        JsonNode packageJson = packageJson();
        String nodeRange = packageJson == null
                ? ""
                : packageJson.path("engines")
                        .path("node")
                        .asString("");
        String npmRange = packageJson == null
                ? ""
                : packageJson.path("engines")
                        .path("npm")
                        .asString("");
        String recommended = nvmrc();
        String title = "Node.js" + (nodeRange.isEmpty() ? "" : " (" + nodeRange + ")");
        String why = "프론트 빌드·검사와 화면 E2E가 Node로 실행됩니다. 버전 조건 밖이면 npm ci가 설치를 멈춥니다(frontend/.npmrc의 engine-strict).";
        String pin = recommended == null ? "" : recommended.replaceFirst("^v", "");
        String guide = "docs/dev-setup/" + switch (host.os()) {
            case WINDOWS -> "windows";
            case MAC -> "macos";
            default -> "linux";
        } + ".md 3절";
        List<String> fix = new ArrayList<>();
        if (pin.isEmpty()) {
            fix.add("(frontend/.nvmrc가 없습니다. frontend/package.json의 engines에 맞는 버전을 fnm install <버전>, fnm default <버전>으로 설치하세요)");
        } else {
            fix.add("fnm install " + pin);
            fix.add("fnm default " + pin);
        }
        fix.add(windows()
                ? "(fnm이 없으면: winget install Schniz.fnm. 안내: " + guide + ")"
                : "(fnm이 없으면 " + guide + ")");
        ProcResult node = run("node", "--version");
        if (notFound(node)) {
            List<String> missing = new ArrayList<>(fix);
            missing.add("(fnm으로 설치했는데도 node가 없다면 이 셸에 fnm 설정이 없을 수 있습니다. 셸마다 설정이 따로입니다"
                    + (windows() ? "(PowerShell, 명령 프롬프트, Git Bash)" : "") + ". 안내: " + guide + ")");
            return new Finding(title, true, Status.MISSING, "node가 없습니다", why, missing);
        }
        String version = firstLine(node);
        Boolean nodeOk = nodeRange.isEmpty() ? Boolean.TRUE : VersionRange.satisfies(version, nodeRange);
        if (nodeOk == null) {
            return new Finding(title, true, Status.PROBLEM, "버전을 읽지 못했습니다: " + version, why, fix);
        }
        if (!nodeOk) {
            return new Finding(title, true, Status.VERSION, version + " (버전 조건 " + nodeRange + " 밖)", why, fix);
        }
        ProcResult npm = run("npm", "--version");
        if (notFound(npm)) {
            return new Finding(title, true, Status.MISSING, version + "이지만 npm이 없습니다", why, fix);
        }
        String npmVersion = firstLine(npm);
        Boolean npmOk = npmRange.isEmpty() ? Boolean.TRUE : VersionRange.satisfies(npmVersion, npmRange);
        if (npmOk == null || !npmOk) {
            return new Finding(title, true, Status.VERSION, "npm " + npmVersion + " (버전 조건 " + npmRange + " 밖)", why,
                    fix);
        }
        String detail = version + ", npm " + npmVersion;
        if (!pin.isEmpty() && !version.equals("v" + pin)) {
            detail += " (권장 버전 " + pin + "과 다르지만 버전 조건 안입니다)";
        }
        return new Finding(title, true, Status.OK, detail, why, fix);
    }

    // ---- Podman ----

    Finding podman() {
        String title = "Podman";
        String why = "개발용 컨테이너(PostgreSQL 18, imgproxy), 실제 서버 E2E, 리눅스 검사 컨테이너가 podman 명령을 씁니다. check deploy가 볼륨의 하위 폴더를 붙이므로(subpath) "
                + LinuxBox.MIN_PODMAN_MAJOR + " 이상이어야 합니다. KASL은 Docker를 지원하지 않습니다.";
        ProcResult version = run("podman", "--version");
        if (notFound(version)) {
            List<String> fix = new ArrayList<>(installPodman());
            if (!notFound(run("docker", "--version"))) {
                fix.add("(Docker가 있지만 개발용 명령은 podman 명령을 부릅니다. Docker로는 검증하지 않았습니다)");
            }
            return new Finding(title, true, Status.MISSING, "podman이 없습니다", why, fix);
        }
        String found = firstLine(version).replaceFirst("^podman version ", "");
        String old = LinuxBox.podmanVersionProblem(found);
        if (old != null) {
            return new Finding(title, true, Status.VERSION, found + " (" + LinuxBox.MIN_PODMAN_MAJOR + " 이상이어야 합니다)",
                    why,
                    upgradePodman());
        }
        ProcResult info = run("podman", "info", "--format", "{{.Host.Security.Rootless}}");
        if (!info.ok()) {
            List<String> fix = host.os() == Os.LINUX
                    ? List.of("podman info", "(위 명령의 오류를 확인하세요)")
                    : List.of("podman machine init", "podman machine start");
            String detail = host.os() == Os.LINUX
                    ? "podman info가 실패했습니다: " + firstLine(info)
                    : "podman machine이 실행 중이 아닙니다: " + firstLine(info);
            return new Finding(title, true, Status.PROBLEM, found + ", " + detail, why, fix);
        }
        if (host.os() == Os.LINUX && !firstLine(info).equals("true")) {
            return new Finding(title, true, Status.PROBLEM, found + ", 루트 권한으로 실행됩니다(루트 없는 Podman이어야 합니다)", why,
                    List.of("(sudo 없이 일반 사용자로 podman을 실행하세요. 안내: docs/dev-setup/linux.md 4절)"));
        }
        return new Finding(title, true, Status.OK, found + (host.os() == Os.LINUX ? ", 루트 없이 실행됩니다" : ""), why,
                List.of());
    }

    /** Podman {@value LinuxBox#MIN_PODMAN_MAJOR} 이상으로 올리는 법(check deploy가 볼륨의 하위 폴더를 붙인다). */
    private List<String> upgradePodman() {
        return switch (host.os()) {
            case MAC ->
                List.of("brew upgrade podman", "podman machine rm", "podman machine init", "podman machine start");
            case WINDOWS -> List.of("(Podman Desktop 또는 Podman의 Windows 설치 파일로 새 버전을 설치하세요)", "podman machine rm",
                    "podman machine init", "podman machine start");
            default ->
                List.of("(배포판의 Podman을 " + LinuxBox.MIN_PODMAN_MAJOR
                        + " 이상의 버전으로 바꾸세요. 안내: docs/dev-setup/linux.md 4절)");
        };
    }

    private List<String> installPodman() {
        return switch (host.os()) {
            case MAC -> List.of("brew install podman",
                    "(또는 Podman 공식 설치 파일(podman.io, GitHub 릴리스). 안내: docs/dev-setup/macos.md 4절)",
                    "podman machine init", "podman machine start");
            case WINDOWS ->
                List.of("(Podman Desktop 또는 Podman의 Windows 설치 파일로 설치하세요. 안내: docs/dev-setup/windows.md 4절)",
                        "podman machine init", "podman machine start");
            default -> {
                if (host.release()
                        .fedoraFamily()) {
                    yield List.of("sudo dnf install podman");
                }
                if (host.release()
                        .debianFamily()) {
                    yield List.of("sudo apt-get install podman");
                }
                yield List.of("(배포판의 패키지 관리자로 podman을 설치하세요. 안내: docs/dev-setup/linux.md 4절)");
            }
        };
    }

    // ---- 컨테이너 소켓 ----

    Finding socket() {
        String title = SOCKET_TITLE;
        String why = SOCKET_WHY;
        String given = host.env("DOCKER_HOST");
        if (given != null) {
            if (given.startsWith("unix://")) {
                Path socket = Path.of(given.substring("unix://".length()));
                if (!Files.exists(socket)) {
                    return new Finding(title, true, Status.MISSING, "DOCKER_HOST가 가리키는 소켓이 없습니다: " + given, why,
                            socketFix(host.os()));
                }
            }
            return new Finding(title, true, Status.OK, "DOCKER_HOST=" + given, why, List.of());
        }
        return switch (host.os()) {
            case LINUX -> {
                String runtime = host.env("XDG_RUNTIME_DIR");
                Path socket = runtime == null ? null : Path.of(runtime, "podman", "podman.sock");
                if (socket != null && Files.exists(socket)) {
                    yield new Finding(title, true, Status.OK,
                            "사용자 소켓 " + socket + " (DOCKER_HOST가 없으면 빌드가 이 소켓을 찾아 씁니다)", why, List.of());
                }
                yield new Finding(title, true, Status.MISSING,
                        "Podman 사용자 소켓이 없습니다(" + (socket == null ? "XDG_RUNTIME_DIR가 없습니다" : socket.toString()) + ")",
                        why, socketFix(host.os()));
            }
            case MAC -> new Finding(title, true, Status.MISSING, "DOCKER_HOST가 없습니다(macOS에서는 빌드가 소켓을 스스로 찾지 못합니다)", why,
                    socketFix(host.os()));
            default -> windowsSocket(defaultPipe.get());
        };
    }

    /**
     * Windows에서 DOCKER_HOST가 없을 때의 판정. podman machine은 시작할 때 기본 파이프가 비어 있으면 그 파이프에서도 API를 받고, Testcontainers는
     * DOCKER_HOST가 없으면 그 파이프를 쓴다(Windows 11, Podman 6.2에서 확인했다).
     */
    static Finding windowsSocket(PipeState pipe) {
        return switch (pipe) {
            case PRESENT -> new Finding(SOCKET_TITLE, true, Status.OK,
                    "기본 파이프 " + DEFAULT_PIPE + " (DOCKER_HOST가 없으면 Testcontainers가 이 파이프를 씁니다)", SOCKET_WHY, List.of());
            case ABSENT -> new Finding(SOCKET_TITLE, true, Status.WARN, "DOCKER_HOST가 없고 기본 파이프 " + DEFAULT_PIPE
                    + "도 없습니다. 머신이 꺼져 있거나 다른 프로그램(Docker Desktop 등)이 그 파이프를 차지했습니다. podman machine start 뒤 다시 점검하고, 그래도 없으면 아래 줄로 머신의 파이프를 저장하세요",
                    SOCKET_WHY, socketFix(Os.WINDOWS));
            case UNKNOWN -> new Finding(SOCKET_TITLE, true, Status.WARN, "DOCKER_HOST가 없고 기본 파이프 " + DEFAULT_PIPE
                    + "가 있는지 확인하지 못했습니다(통합 테스트가 컨테이너 환경을 찾지 못하면 아래 줄을 실행하세요)", SOCKET_WHY, socketFix(Os.WINDOWS));
        };
    }

    /**
     * Windows의 명명 파이프 목록({@code \\.\pipe\})에서 기본 파이프를 찾는다. 파이프를 직접 열거나 속성을 읽으면 서버 쪽 연결 하나를 소비할 수 있어, 목록만
     * 읽는다(FindFirstFile). 읽지 못하면 {@link PipeState#UNKNOWN}.
     */
    static PipeState probeDefaultPipe() {
        try (DirectoryStream<Path> pipes = Files.newDirectoryStream(Path.of("\\\\.\\pipe\\"))) {
            for (Path pipe : pipes) {
                Path name = pipe.getFileName();
                if (name != null && name.toString()
                        .toLowerCase(Locale.ROOT)
                        .equals(DEFAULT_PIPE)) {
                    return PipeState.PRESENT;
                }
            }
            return PipeState.ABSENT;
        } catch (IOException | RuntimeException e) {
            return PipeState.UNKNOWN;
        }
    }

    private static List<String> socketFix(Os os) {
        return switch (os) {
            case MAC -> List.of(
                    "export DOCKER_HOST=unix://$(podman machine inspect --format '{{.ConnectionInfo.PodmanSocket.Path}}')",
                    "export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock", "(두 줄을 ~/.zshrc에 넣으세요)");
            case WINDOWS -> List.of(
                    "[Environment]::SetEnvironmentVariable(\"DOCKER_HOST\", \"npipe://\" + ((podman machine inspect --format \"{{.ConnectionInfo.PodmanPipe.Path}}\") -replace '\\\\', '/'), \"User\")",
                    "(사용자 환경 변수로 저장합니다. 새 PowerShell 창부터 적용됩니다. $env:DOCKER_HOST로 준 값은 그 창에서만 유지됩니다. 안내: docs/dev-setup/windows.md 4-4)");
            default -> List.of("systemctl --user enable --now podman.socket");
        };
    }

    // ---- 브라우저 ----

    /** 화면 E2E의 브라우저: 설치된 Playwright의 버전과 브라우저 컨테이너 이미지. 이 PC의 브라우저는 보지 않는다. */
    List<Finding> browsers() {
        return List.of(playwrightVersion(), browserImage());
    }

    /** 설치된 Playwright의 버전이 브라우저 이미지의 버전과 같은가(브라우저 버전이 Playwright 버전에 묶여 있다). */
    Finding playwrightVersion() {
        String title = "Playwright 버전";
        String why = "화면 E2E는 이 PC의 Playwright 테스트 러너가 컨테이너의 브라우저에 붙어 돕니다. 두 버전이 다르면 붙지 못해 E2E가 시작 전에 멈춥니다.";
        String pinned = BrowserContainer.imageVersion(browserImage);
        String installed = BrowserContainer.installedVersion(root.resolve("frontend"));
        if (installed == null) {
            return new Finding(title, true, Status.WARN,
                    "frontend에 Playwright가 아직 설치되지 않아 확인하지 못했습니다. 프론트를 쓰는 명령(./kasl-repo build frontend 등)이"
                            + " 처음 실행될 때 프론트 의존성을 스스로 설치합니다. 미리 설치하려면 아래 명령을 실행하고 다시 점검하세요",
                    why, List.of(INSTALL_FRONTEND));
        }
        if (pinned == null || !pinned.equals(installed)) {
            return new Finding(title, true, Status.VERSION,
                    "설치된 버전 " + installed + ", 브라우저 이미지의 버전 " + (pinned == null ? "알 수 없음" : pinned)
                            + ". 설치된 프론트 의존성이 잠금 파일과 다를 수 있습니다. frontend 폴더의 node_modules 폴더를 삭제한 뒤"
                            + " 아래 명령으로 다시 설치하고 다시 점검하세요",
                    why, List.of(INSTALL_FRONTEND));
        }
        return new Finding(title, true, Status.OK, installed + " (브라우저 이미지와 같음)", why, List.of());
    }

    /** 브라우저 컨테이너 이미지. 없으면 화면 E2E가 처음 돌 때 받으므로 확인 필요(WARN)다. 점검은 받지 않고 받는 명령({@code pull images})만 알린다. */
    Finding browserImage() {
        String title = "브라우저 컨테이너 이미지";
        String why = "화면 E2E(./kasl-repo check all의 ui-*·e2e·new-site, ./kasl-repo test ui, ./kasl-repo test e2e demo)의 브라우저(Chromium·Firefox·WebKit)는 OS와 관계없이 이 이미지 안에서 돕니다. 이 PC에는 브라우저를 받지 않습니다. 없으면 처음 실행할 때 받고(약 3GB, 인터넷 필요), 받지 못하면 E2E가 멈춥니다.";
        ProcResult exists = run("podman", "image", "exists", browserImage);
        if (notFound(exists)) {
            return new Finding(title, true, Status.MISSING, "podman이 없어 확인하지 못했습니다", why, List.of());
        }
        if (!exists.ok()) {
            return new Finding(title, true, Status.WARN, "아직 받지 않았습니다(약 3GB. 화면 E2E가 처음 돌 때 받습니다)", why,
                    List.of("./kasl-repo pull images browsers"));
        }
        return new Finding(title, true, Status.OK, "받아 두었습니다", why, List.of());
    }

    /**
     * 리눅스 검사 컨테이너 이미지. 없으면 {@code check deploy}가 처음 돌 때 빌드하므로 선택 항목이다. 처음 준비할 때 미리 만들어 두면 첫 검사가 몇 분 덜 걸리고, 빌드가 실패하는
     * PC(인터넷 없음 등)를 일찍 안다.
     */
    Finding linuxCheck() {
        String title = "리눅스 검사 컨테이너 이미지";
        String why = "./kasl-repo check deploy(check all의 deploy 단계)가 서버 스크립트·systemd·Quadlet·visudo·nft 검사를 운영 서버와 같은 Ubuntu LTS 컨테이너에서 실행합니다. 없으면 처음 실행할 때 이 PC에서 빌드하고(몇 분, 인터넷 필요), 만들지 못하면 그 검사를 건너뛴 검사로 적습니다.";
        String text;
        try {
            text = Files.readString(root.resolve(LinuxBox.CONTAINERFILE), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new Finding(title, false, Status.WARN, "이미지 정의가 없습니다: " + LinuxBox.CONTAINERFILE, why, List.of());
        }
        String image = LinuxBox.IMAGE_NAME + ":" + LinuxBox.imageTag(text);
        ProcResult exists = run("podman", "image", "exists", image);
        if (notFound(exists)) {
            return new Finding(title, false, Status.MISSING, "podman이 없어 확인하지 못했습니다", why, List.of());
        }
        if (!exists.ok()) {
            String folder = LinuxBox.CONTAINERFILE.substring(0, LinuxBox.CONTAINERFILE.lastIndexOf('/'));
            return new Finding(title, false, Status.MISSING, "아직 빌드하지 않았습니다(" + image + ")", why,
                    List.of("podman build --tag " + image + " --file " + LinuxBox.CONTAINERFILE + " " + folder,
                            "(또는 ./kasl-repo check deploy를 처음 실행할 때 빌드합니다. 몇 분 걸리고 인터넷이 필요합니다)"));
        }
        return new Finding(title, false, Status.OK, "빌드해 두었습니다(" + image + ")", why, List.of());
    }

    // ---- 검사 도구 ----

    Finding uv() {
        String why = "./kasl-repo check schema-sql이 squawk를, check code가 zizmor를 고정한 버전으로 uv로 받아 돌립니다. "
                + "없으면 두 검사가 \"건너뛴 검사\"로 적힙니다(check all --strict는 실패).";
        List<String> fix = windows()
                ? List.of("winget install --id astral-sh.uv -e")
                : List.of("curl -LsSf https://astral.sh/uv/install.sh | sh");
        return optionalTool("uv", "uv", List.of("uv", "--version"), why, fix);
    }

    private Finding optionalTool(String title, String name, List<String> command, String why, List<String> fix) {
        ProcResult result = host.runner()
                .run(command, Map.of());
        if (notFound(result)) {
            return new Finding(title, false, Status.MISSING, name + "가 PATH에 없습니다", why, fix);
        }
        return new Finding(title, false, Status.OK, firstLine(result), why, List.of());
    }
}
