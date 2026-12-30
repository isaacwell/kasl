package dev.isaacwell.kasl.repotools.doctor;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Host;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Runner;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;

/**
 * 환경 점검. OS·배포판·명령의 출력은 가짜로 주고, 저장소 파일은 임시 폴더에 만든다(실제 PC에 기대지 않는다).
 */
class DoctorTest {

    private static final String IMAGE = "example.invalid/playwright:v1.2.3-noble@sha256:00";

    private static final Host.Release FEDORA = Host.Release.parse("ID=fedora\nPRETTY_NAME=\"Fedora Linux 45\"\n");

    /** 명령(첫 두 낱말) → 출력. 없는 명령은 127. */
    private static Runner createRunner(Map<String, ProcResult> outputs) {
        return (command, env) -> {
            String key = command.size() > 1 ? command.get(0) + " " + command.get(1) : command.get(0);
            ProcResult result = outputs.get(key);
            if (result == null) {
                result = outputs.get(Path.of(command.get(0))
                        .getFileName()
                        .toString() + (command.size() > 1 ? " " + command.get(1) : ""));
            }
            if (result == null) {
                result = outputs.get(Path.of(command.get(0))
                        .getFileName()
                        .toString());
            }
            return result != null ? result : new ProcResult(key, Runner.NOT_FOUND, "", "", false);
        };
    }

    private static ProcResult ok(String output) {
        return new ProcResult("", 0, output, "", false);
    }

    /** 모든 도구가 갖춰진 PC의 출력. */
    private static Map<String, ProcResult> createHealthyOutputs() {
        Map<String, ProcResult> outputs = new HashMap<>();
        outputs.put("java -version", ok("openjdk version \"25.0.5.1\" 2026-11-18 LTS\nOpenJDK Runtime Environment\n"));
        outputs.put("javac -version", ok("javac 25.0.5.1\n"));
        outputs.put("node --version", ok("v24.23.0\n"));
        outputs.put("npm --version", ok("11.21.3\n"));
        outputs.put("podman --version", ok("podman version 6.1.3\n"));
        outputs.put("podman info", ok("true\n"));
        outputs.put("podman image", ok(""));
        outputs.put("uv --version", ok("uv 0.13.10\n"));
        return outputs;
    }

    /** 저장소의 버전 조건 파일과 리눅스 검사 이미지 정의, Playwright, Podman 사용자 소켓. */
    private static Path createRepo(Path root) throws IOException {
        Files.createDirectories(root.resolve("gradle"));
        Files.writeString(root.resolve("gradle/libs.versions.toml"), "[versions]\njava = \"25\"\n",
                StandardCharsets.UTF_8);
        Path core = root.resolve("frontend/node_modules/playwright-core");
        Files.createDirectories(core);
        Files.writeString(root.resolve("frontend/package.json"),
                "{\"engines\": {\"node\": \">=22.12.0 <25\", \"npm\": \">=10\"}}", StandardCharsets.UTF_8);
        Files.writeString(root.resolve("frontend/.nvmrc"), "24.23.0\n", StandardCharsets.UTF_8);
        Files.writeString(core.resolve("package.json"), "{\"version\": \"1.2.3\"}", StandardCharsets.UTF_8);
        Path containerfile = root.resolve(LinuxBox.CONTAINERFILE);
        Files.createDirectories(containerfile.getParent());
        Files.writeString(containerfile, "FROM example.invalid/ubuntu\n", StandardCharsets.UTF_8);
        Files.createDirectories(root.resolve("run/podman"));
        Files.writeString(root.resolve("run/podman/podman.sock"), "", StandardCharsets.UTF_8);
        return root;
    }

    private static Doctor createDoctor(Path root, Os os, Map<String, String> env, Map<String, ProcResult> outputs) {
        Map<String, String> fullEnv = new HashMap<>(env);
        fullEnv.putIfAbsent("XDG_RUNTIME_DIR", root.resolve("run")
                .toString());
        Host host = new Host(os, os == Os.LINUX ? FEDORA : Host.Release.UNKNOWN, fullEnv, root.resolve("home"),
                createRunner(outputs));
        return new Doctor(host, root, IMAGE, () -> Doctor.PipeState.PRESENT);
    }

    private static Doctor.Finding find(List<Doctor.Finding> findings, String titleStart) {
        return findings.stream()
                .filter(finding -> finding.title()
                        .startsWith(titleStart))
                .findFirst()
                .orElseThrow();
    }

    @Nested
    @DisplayName("all 테스트")
    class AllTest {

        @Test
        @DisplayName("모두 갖춘 리눅스 PC면 모든 항목이 통과다")
        void all_healthyLinux_allOk(@TempDir Path root) throws IOException {
            // Given
            Doctor doctor = createDoctor(createRepo(root), Os.LINUX, Map.of(), createHealthyOutputs());

            // When
            List<Doctor.Finding> findings = doctor.all();

            // Then
            assertThat(findings).allMatch(finding -> finding.status() == Doctor.Status.OK, "모두 통과");
            assertThat(findings).extracting(Doctor.Finding::title)
                    .contains("JDK 25", "Podman", "Playwright 버전", "브라우저 컨테이너 이미지",
                            "리눅스 검사 컨테이너 이미지", "uv")
                    .doesNotContain("squawk", "gitleaks", "Playwright Firefox", "브라우저 공용 라이브러리");
        }

        @Test
        @DisplayName("Windows에서도 화면 E2E의 브라우저 항목은 컨테이너 이미지와 Playwright 버전이고, 이 PC의 WebKit은 보지 않는다")
        void all_windows_containerBrowsersOnly(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            Map<String, String> env = Map.of("LOCALAPPDATA", root.resolve("home/.cache")
                    .toString());

            // When
            List<Doctor.Finding> findings = createDoctor(root, Os.WINDOWS, env, createHealthyOutputs()).all();

            // Then
            assertThat(findings).extracting(Doctor.Finding::title)
                    .contains("Playwright 버전", "브라우저 컨테이너 이미지")
                    .noneMatch(title -> title.contains("WebKit"));
            assertThat(find(findings, "Playwright 버전").status()).isEqualTo(Doctor.Status.OK);
        }
    }

    @Nested
    @DisplayName("jdk 테스트")
    class JdkTest {

        @Test
        @DisplayName("JDK 21이면 버전 맞지 않음이고 필수라 막는다")
        void jdk_wrongVersion_blocking(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("java -version", ok("openjdk version \"21.0.4\" 2024-07-16\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).jdk();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.VERSION);
            assertThat(finding.blocking()).isTrue();
            assertThat(finding.fix()).contains("sdk list java");
        }

        @Test
        @DisplayName("java는 있지만 javac가 없으면(JRE) 없음이다")
        void jdk_jreOnly_missing(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.remove("javac -version");

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).jdk();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(finding.detail()).contains("JRE");
        }

        @Test
        @DisplayName("JAVA_HOME이 있으면 그 아래의 java를 부른다")
        void jdk_javaHome_usesItsJava(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            ProcResult java = outputs.remove("java -version");
            outputs.put(Path.of("/nowhere/jdk", "bin", "java") + " -version", java);

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of("JAVA_HOME", "/nowhere/jdk"),
                    outputs).jdk();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.OK);
            assertThat(finding.detail()).contains("JAVA_HOME");
        }
    }

    @Nested
    @DisplayName("node 테스트")
    class NodeTest {

        @Test
        @DisplayName("Node 25는 버전 조건(22.12 이상 25 미만) 밖이고 .nvmrc의 버전으로 바꾸는 명령을 낸다")
        void node_outsideRange_versionWithFnm(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("node --version", ok("v25.1.0\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).node();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.VERSION);
            assertThat(finding.fix()).startsWith("fnm install 24.23.0", "fnm default 24.23.0");
        }

        @Test
        @DisplayName("조치 명령은 OS와 관계없이 한 줄에 하나이고 명령을 잇는 기호(;, &&)나 cd가 없다(명령 프롬프트에서 ;는 명령을 나누지 않는다)")
        void node_fixOnWindows_oneCommandPerLine(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("node --version", ok("v25.1.0\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.WINDOWS, Map.of(), outputs).node();

            // Then
            assertThat(finding.fix()).startsWith("fnm install 24.23.0", "fnm default 24.23.0")
                    .filteredOn(line -> !line.startsWith("("))
                    .noneMatch(line -> line.contains(";") || line.contains("&&") || line.startsWith("cd "));
        }

        @Test
        @DisplayName("node가 없으면 이 셸(명령 프롬프트, Git Bash)에 fnm 설정이 없을 수 있다고 windows.md 3절로 안내한다")
        void node_missingOnWindows_hintsShellSetup(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.remove("node --version");

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.WINDOWS, Map.of(), outputs).node();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(finding.fix()).anyMatch(line -> line.contains("이 셸에 fnm 설정이 없을 수 있습니다")
                    && line.contains("Git Bash") && line.contains("docs/dev-setup/windows.md 3절"));
        }

        @Test
        @DisplayName("Node 22.14는 권장 버전과 달라도 버전 조건 안이라 통과다")
        void node_insideRangeNotPinned_ok(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("node --version", ok("v22.14.0\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).node();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.OK);
            assertThat(finding.detail()).contains("권장 버전 24.23.0");
        }

        @Test
        @DisplayName("npm 9는 버전 조건(10 이상) 밖이다")
        void node_oldNpm_version(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("npm --version", ok("9.8.1\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).node();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.VERSION);
            assertThat(finding.detail()).contains("npm 9.8.1");
        }
    }

    @Nested
    @DisplayName("podman 테스트")
    class PodmanTest {

        @Test
        @DisplayName("Fedora에 podman이 없으면 dnf 설치 명령을 낸다")
        void podman_missingOnFedora_dnf(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.remove("podman --version");

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).podman();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(finding.fix()).containsExactly("sudo dnf install podman");
        }

        @Test
        @DisplayName("macOS에서 podman info가 실패하면 podman machine을 띄우라고 한다")
        void podman_macMachineDown_start(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("podman info", new ProcResult("", 125, "Cannot connect to Podman\n", "", false));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.MAC, Map.of(), outputs).podman();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.PROBLEM);
            assertThat(finding.fix()).contains("podman machine start");
        }

        @Test
        @DisplayName("Podman 4는 버전 문제다(check deploy가 볼륨의 하위 폴더를 붙인다)")
        void podman_version4_versionProblem(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("podman --version", ok("podman version 4.9.3\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.WINDOWS, Map.of(), outputs).podman();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.VERSION);
            assertThat(finding.detail()).contains("4.9.3", "5 이상");
            assertThat(finding.fix()).contains("podman machine init");
        }

        @Test
        @DisplayName("리눅스에서 루트로 도는 Podman은 문제다")
        void podman_rootful_problem(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("podman info", ok("false\n"));

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).podman();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.PROBLEM);
        }
    }

    @Nested
    @DisplayName("socket 테스트")
    class SocketTest {

        @Test
        @DisplayName("리눅스에 사용자 소켓이 없으면 systemctl --user로 켜는 명령을 낸다")
        void socket_linuxMissing_systemctl(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            Map<String, String> env = Map.of("XDG_RUNTIME_DIR", root.resolve("elsewhere")
                    .toString());

            // When
            Doctor.Finding finding = createDoctor(root, Os.LINUX, env, createHealthyOutputs()).socket();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(finding.fix()).containsExactly("systemctl --user enable --now podman.socket");
        }

        @Test
        @DisplayName("DOCKER_HOST가 없는 소켓 파일을 가리키면 없음이다")
        void socket_dockerHostDangling_missing(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            Map<String, String> env = Map.of("DOCKER_HOST", "unix://" + root.resolve("gone.sock"));

            // When
            Doctor.Finding finding = createDoctor(root, Os.LINUX, env, createHealthyOutputs()).socket();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
        }

        @Test
        @DisplayName("macOS에서 DOCKER_HOST가 없으면 podman machine의 소켓을 적는 줄을 낸다")
        void socket_macNoDockerHost_exportLines(@TempDir Path root) throws IOException {
            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.MAC, Map.of(), createHealthyOutputs()).socket();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(finding.fix()
                    .getFirst()).startsWith("export DOCKER_HOST=unix://$(podman machine inspect");
        }

        @Test
        @DisplayName("Windows에서 DOCKER_HOST가 없어도 기본 파이프 docker_engine이 있으면 통과다")
        void socket_windowsDefaultPipe_ok(@TempDir Path root) throws IOException {
            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.WINDOWS, Map.of(), createHealthyOutputs())
                    .socket();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.OK);
            assertThat(finding.detail()).contains("기본 파이프 docker_engine");
        }

        @Test
        @DisplayName("Windows에 기본 파이프가 없으면 확인 필요이고 머신의 파이프를 사용자 환경 변수로 저장하는 줄을 낸다")
        void windowsSocket_absent_userEnvironmentVariable() {
            // When
            Doctor.Finding finding = Doctor.windowsSocket(Doctor.PipeState.ABSENT);

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.WARN);
            assertThat(finding.blocking()).isFalse();
            assertThat(finding.fix()
                    .getFirst()).startsWith("[Environment]::SetEnvironmentVariable(\"DOCKER_HOST\", \"npipe://\"")
                    .endsWith(", \"User\")");
            assertThat(finding.fix()
                    .get(1)).contains("새 PowerShell 창");
        }

        @Test
        @DisplayName("Windows에서 파이프 목록을 읽지 못하면 확인 필요다")
        void windowsSocket_unknown_warn() {
            // When
            Doctor.Finding finding = Doctor.windowsSocket(Doctor.PipeState.UNKNOWN);

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.WARN);
            assertThat(finding.fix()).hasSize(2);
        }

        @Test
        @DisplayName("Windows에서 DOCKER_HOST가 있으면 기본 파이프를 보지 않고 통과다")
        void socket_windowsDockerHost_ok(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            Host host = new Host(Os.WINDOWS, Host.Release.UNKNOWN,
                    Map.of("DOCKER_HOST", "npipe:////./pipe/podman-machine-default"), root.resolve("home"),
                    createRunner(createHealthyOutputs()));
            Doctor doctor = new Doctor(host, root, IMAGE, () -> {
                throw new AssertionError("파이프를 보지 않아야 합니다");
            });

            // When
            Doctor.Finding finding = doctor.socket();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.OK);
        }

        @Test
        @DisplayName("리눅스·macOS는 기본 파이프를 보지 않는다")
        void socket_linuxAndMac_noPipeProbe(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            for (Os os : List.of(Os.LINUX, Os.MAC)) {
                Host host = new Host(os, Host.Release.UNKNOWN, Map.of("XDG_RUNTIME_DIR", root.resolve("run")
                        .toString()), root.resolve("home"), createRunner(createHealthyOutputs()));
                Doctor doctor = new Doctor(host, root, IMAGE, () -> {
                    throw new AssertionError("파이프를 보지 않아야 합니다");
                });

                // When
                Doctor.Finding finding = doctor.socket();

                // Then
                assertThat(finding.status()).isEqualTo(os == Os.LINUX ? Doctor.Status.OK : Doctor.Status.MISSING);
            }
        }
    }

    @Nested
    @DisplayName("browsers 테스트")
    class BrowsersTest {

        @Test
        @DisplayName("설치된 Playwright의 버전이 브라우저 이미지와 다르면 버전 맞지 않음으로 막는다")
        void browsers_versionMismatch_blocking(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            Files.writeString(root.resolve("frontend/node_modules/playwright-core/package.json"),
                    "{\"version\": \"1.2.4\"}",
                    StandardCharsets.UTF_8);

            // When
            Doctor.Finding finding = find(createDoctor(root, Os.MAC, Map.of(), createHealthyOutputs()).browsers(),
                    "Playwright 버전");

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.VERSION);
            assertThat(finding.detail()).startsWith("설치된 버전 1.2.4, 브라우저 이미지의 버전 1.2.3. ")
                    .contains("node_modules 폴더를 삭제한 뒤");
            assertThat(finding.fix()).containsExactly("./kasl-repo build frontend");
            assertThat(finding.blocking()).isTrue();
        }

        @Test
        @DisplayName("Playwright가 아직 설치되지 않았으면 막지 않고, 조치로 날 npm 명령이 아니라 ./kasl-repo build frontend를 낸다")
        void browsers_notInstalled_warnWithRepoCommand(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            FileOps.deleteRecursively(root.resolve("frontend/node_modules"));

            // When
            Doctor.Finding finding = find(createDoctor(root, Os.WINDOWS, Map.of(), createHealthyOutputs()).browsers(),
                    "Playwright 버전");

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.WARN);
            assertThat(finding.fix()).containsExactly("./kasl-repo build frontend");
        }

        @Test
        @DisplayName("브라우저 이미지를 받지 않았으면 처음 돌 때 받으므로 막지 않고 받는 명령(pull images browsers)을 낸다")
        void browsers_imageAbsent_warnWithPull(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("podman image", new ProcResult("", 1, "", "", false));

            // When
            Doctor.Finding finding = find(createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).browsers(),
                    "브라우저 컨테이너 이미지");

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.WARN);
            assertThat(finding.blocking()).isFalse();
            assertThat(finding.fix()).containsExactly("./kasl-repo pull images browsers");
        }
    }

    @Nested
    @DisplayName("optional 테스트")
    class OptionalTest {

        @Test
        @DisplayName("uv가 없어도 선택 항목이라 막지 않고 설치 명령을 낸다")
        void uv_missing_notBlocking(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.remove("uv --version");
            Doctor doctor = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs);

            // When
            Doctor.Finding uv = doctor.uv();

            // Then
            assertThat(uv.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(uv.blocking()).isFalse();
            assertThat(uv.fix()).containsExactly("curl -LsSf https://astral.sh/uv/install.sh | sh");
        }

        @Test
        @DisplayName("리눅스 검사 이미지를 빌드하지 않았으면 선택 항목으로 알리고 Containerfile 해시 태그로 빌드하는 명령을 낸다")
        void linuxCheck_imageAbsent_build(@TempDir Path root) throws IOException {
            // Given
            Map<String, ProcResult> outputs = createHealthyOutputs();
            outputs.put("podman image", new ProcResult("", 1, "", "", false));
            String image = LinuxBox.IMAGE_NAME + ":" + LinuxBox.imageTag("FROM example.invalid/ubuntu\n");

            // When
            Doctor.Finding finding = createDoctor(createRepo(root), Os.LINUX, Map.of(), outputs).linuxCheck();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.MISSING);
            assertThat(finding.blocking()).isFalse();
            assertThat(finding.fix()
                    .getFirst()).isEqualTo("podman build --tag " + image + " --file " + LinuxBox.CONTAINERFILE
                            + " tools/kasl-repo-tools/src/main/linux-check");
        }

        @Test
        @DisplayName("이미지 정의 파일이 없으면 막지 않고 확인 필요로 알린다")
        void linuxCheck_noContainerfile_warn(@TempDir Path root) throws IOException {
            // Given
            createRepo(root);
            Files.delete(root.resolve(LinuxBox.CONTAINERFILE));

            // When
            Doctor.Finding finding = createDoctor(root, Os.LINUX, Map.of(), createHealthyOutputs()).linuxCheck();

            // Then
            assertThat(finding.status()).isEqualTo(Doctor.Status.WARN);
            assertThat(finding.blocking()).isFalse();
        }
    }

    @Nested
    @DisplayName("print 테스트")
    class PrintTest {

        private static String print(List<Doctor.Finding> findings, int[] code) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
            Host host = new Host(Os.LINUX, FEDORA, Map.of(), Path.of("home"), createRunner(Map.of()));
            code[0] = DoctorCommand.print(out, host, findings, false);
            return bytes.toString(StandardCharsets.UTF_8);
        }

        @Test
        @DisplayName("필수 항목이 빠지면 1로 끝나고 왜 필요한지와 설치 명령을 찍는다")
        void print_requiredMissing_exit1WithFix() {
            // Given
            List<Doctor.Finding> findings = List
                    .of(new Doctor.Finding("JDK 25", true, Doctor.Status.MISSING, "java가 없습니다",
                            "빌드가 이 JDK로 실행됩니다.", List.of("sdk list java")));
            int[] code = new int[1];

            // When
            String text = print(findings, code);

            // Then
            assertThat(code[0]).isEqualTo(1);
            assertThat(text).contains("[없음] JDK 25: java가 없습니다", "왜 필요한가: 빌드가 이 JDK로 실행됩니다.", "        sdk list java")
                    .doesNotContain("sudo");
        }

        @Test
        @DisplayName("찍은 조치에 sudo로 실행하는 명령이 있을 때만 sudo는 직접 실행하라고 알린다")
        void print_sudoFix_tellsToRunItYourself() {
            // Given
            List<Doctor.Finding> findings = List.of(new Doctor.Finding("Podman", true, Doctor.Status.MISSING,
                    "podman이 없습니다", "이유", List.of("sudo dnf install podman")));
            int[] code = new int[1];

            // When
            String text = print(findings, code);

            // Then
            assertThat(text).contains("sudo가 든 명령은 이 도구가 실행하지 않습니다. 직접 실행하세요.");
        }

        @Test
        @DisplayName("괄호 안의 안내 줄에 sudo라는 낱말이 있어도 명령이 아니므로 알리지 않는다")
        void print_sudoOnlyInGuidance_noSudoNote() {
            // Given
            List<Doctor.Finding> findings = List.of(new Doctor.Finding("Podman", true, Doctor.Status.PROBLEM, "루트",
                    "이유", List.of("(sudo 없이 일반 사용자로 podman을 실행하세요)")));
            int[] code = new int[1];

            // When
            String text = print(findings, code);

            // Then
            assertThat(text).doesNotContain("sudo가 든 명령은");
        }

        @Test
        @DisplayName("선택 항목만 빠지면 0으로 끝나고 건너뛴 검사로 적힌다고 알린다")
        void print_optionalMissing_exit0() {
            // Given
            List<Doctor.Finding> findings = List.of(
                    new Doctor.Finding("JDK 25", true, Doctor.Status.OK, "25.0.5", "", List.of()),
                    new Doctor.Finding("uv", false, Doctor.Status.MISSING, "없습니다", "이유",
                            List.of("curl -LsSf https://astral.sh/uv/install.sh | sh")));
            int[] code = new int[1];

            // When
            String text = print(findings, code);

            // Then
            assertThat(code[0]).isZero();
            assertThat(text).contains("[없음] uv (선택): 없습니다", "건너뛴 검사");
        }
    }
}
