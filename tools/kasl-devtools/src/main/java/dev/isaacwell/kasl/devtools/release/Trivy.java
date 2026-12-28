package dev.isaacwell.kasl.devtools.release;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Podman;

/**
 * trivy를 다이제스트로 고정한 공식 컨테이너 이미지로 돌린다. 릴리스 빌드 VM에 trivy를 설치하지 않고, PATH의 trivy도 쓰지 않는다(쓰면 고정이 깨진다). 이미지는 이 패키지의 리소스
 * {@code trivy.env}의 {@code IMAGE_TRIVY}다(사이트가 덮어쓰지 않는다).
 *
 * <ul>
 * <li>이미지 파일은 읽기 전용으로 넘긴다({@code --volume <파일>:/input/image.tar:ro,z}). 컨테이너 소켓·비밀 값·환경 변수는 넘기지 않는다. 루트 파일 시스템은 읽기 전용,
 * capability는 없다.
 * <li>SBOM({@link #sbomArgs}): 네트워크를 끈다({@code --network=none}). 취약점 DB를 쓰지 않고({@code --scanners license}), jar는 보지 않는다
 * ({@code --skip-files **}{@code /*.jar}): jar 안의 라이브러리는 실행 jar의 백엔드 SBOM이 Gradle의 정보로 담고, trivy가 jar를 알아보려면 Java DB를
 * 내려받아야 한다. 결과는 표준 출력으로 받는다(쓸 수 있는 마운트가 없다).
 * <li>취약점 검사({@link #scanArgs}): DB를 내려받으므로 네트워크가 있고, DB는 이름 있는 볼륨 {@value #CACHE_VOLUME}에 둔다(다음 검사가 다시 받지 않는다).
 * <li>화면 패키지의 취약점 검사({@link #sbomScanArgs}): 프론트 SBOM 파일을 같은 기준으로 본다. 이미지 검사는 jar 안의 SBOM을 읽지 않는다.
 * <li>사용 정보 보내기와 새 버전 알림을 끈다({@code --disable-telemetry}, {@code --skip-version-check}): 이 PC의 정보를 바깥에 보내지 않는다. 취약점 검사가
 * 받는 것은 DB뿐이다(trivy 기본 저장소 {@code mirror.gcr.io/aquasec/trivy-db}, {@code trivy-java-db}).
 * <li>시간 상한은 trivy의 기본 5분이 아니라 {@value #TIMEOUT}이다({@link #TIMEOUT}).
 * <li>CPU 종류는 이 PC의 것({@code --arch}). macOS·Windows에서는 podman machine 안에서 돈다: 이미지 파일은 머신이 나눠 받은 폴더(macOS는 기본
 * {@code /Users}, Windows는 드라이브) 안이어야 한다({@link Podman}).
 * </ul>
 */
public final class Trivy {

    /** 리소스 이름(이 패키지). */
    static final String RESOURCE = "trivy.env";

    /** 취약점 DB를 두는 볼륨. 이 도구의 것이라 {@code kasl-dev-}로 시작한다. */
    public static final String CACHE_VOLUME = "kasl-dev-trivy-cache";

    /** 고정 모양: 공식 저장소, 버전 태그, 다이제스트. */
    static final Pattern PINNED = Pattern
            .compile("ghcr\\.io/aquasecurity/trivy:[0-9]+\\.[0-9]+\\.[0-9]+@sha256:[0-9a-f]{64}");

    /**
     * trivy 한 번의 시간 상한({@code --timeout}). 넘으면 trivy가 {@code context deadline exceeded}로 실패한다.
     *
     * <p>
     * trivy의 기본값 5분은 쓰지 않는다. pgaudit DB 이미지(파일 약 490MB)의 SBOM은 한가한 리눅스 PC에서 1초 남짓 걸리지만, Windows(podman machine, WSL2)에서
     * 다른 작업과 함께 돌 때 5분을 넘겨 릴리스 빌드가 멈춘 적이 있다. 상한은 멈춘 실행을 끝내는 용도로만 두고 넉넉하게 여섯 배로 잡는다.
     */
    static final String TIMEOUT = "30m";

    /** 컨테이너 안의 이미지 파일 자리. */
    static final String INPUT = "/input/image.tar";

    /** 컨테이너 안의 SBOM 파일 자리. */
    static final String SBOM_INPUT = "/input/sbom.cdx.json";

    private Trivy() {
    }

    /** 리소스의 이미지({@code <저장소>:<태그>@sha256:<다이제스트>}). 모양이 틀리면 멈춘다. */
    public static String image() {
        String reference = EnvFile.parse(Path.of(RESOURCE), ReleaseResources.text(RESOURCE))
                .require("IMAGE_TRIVY");
        if (!PINNED.matcher(reference)
                .matches()) {
            throw new IllegalStateException("trivy 이미지가 다이제스트로 고정돼 있지 않습니다: " + reference);
        }
        return reference;
    }

    /** 이미지 파일의 SBOM(CycloneDX, 라이선스만, 표준 출력으로)을 만드는 {@code podman run} 인자. 네트워크가 없다. */
    public static List<String> sbomArgs(Path archive) {
        List<String> args = runOptions(archive, INPUT);
        args.add("--network=none");
        args.add(Podman.imageByDigest(image()));
        args.addAll(List.of("image", "--input", INPUT, "--format", "cyclonedx", "--scanners", "license",
                "--offline-scan", "--skip-files", "**/*.jar", "--cache-dir", "/tmp/trivy", "--timeout", TIMEOUT,
                "--no-progress",
                "--disable-telemetry",
                "--skip-version-check"));
        return args;
    }

    /** 이미지 파일의 취약점 검사(수정 가능한 HIGH 이상이면 종료 코드 1)를 하는 {@code podman run} 인자. DB를 받으려고 네트워크가 있다. */
    public static List<String> scanArgs(Path archive) {
        List<String> args = runOptions(archive, INPUT);
        args.addAll(List.of("--volume", CACHE_VOLUME + ":/cache"));
        args.add(Podman.imageByDigest(image()));
        args.addAll(List.of("image", "--input", INPUT, "--severity", "HIGH,CRITICAL", "--ignore-unfixed",
                "--exit-code", "1", "--cache-dir", "/cache", "--timeout", TIMEOUT, "--no-progress",
                "--disable-telemetry",
                "--skip-version-check"));
        return args;
    }

    /**
     * SBOM 파일(CycloneDX)에 적힌 패키지의 취약점을 {@link #scanArgs}와 같은 기준으로 검사하고 결과를 JSON으로 표준 출력에 내는 {@code podman run} 인자. 종료
     * 코드는 발견과 관계없이 0이고 발견은 JSON으로 읽는다(0이 아니면 검사하지 못한 것이다).
     */
    public static List<String> sbomScanArgs(Path sbom) {
        List<String> args = runOptions(sbom, SBOM_INPUT);
        args.addAll(List.of("--volume", CACHE_VOLUME + ":/cache"));
        args.add(Podman.imageByDigest(image()));
        args.addAll(List.of("sbom", "--severity", "HIGH,CRITICAL", "--ignore-unfixed", "--exit-code", "0",
                "--cache-dir", "/cache", "--timeout", TIMEOUT, "--no-progress", "--disable-telemetry",
                "--skip-version-check", "--format", "json", SBOM_INPUT));
        return args;
    }

    /**
     * {@link #sbomScanArgs(Path)}에서 trivy의 알림을 끈 것. 실패의 이유는 그대로 나온다. 백엔드 SBOM은 trivy가 모르는 해시 종류의 경고가 패키지마다 나와 결과가 묻힌다.
     */
    public static List<String> quietSbomScanArgs(Path sbom) {
        List<String> args = sbomScanArgs(sbom);
        args.add(args.size() - 1, "--quiet");
        return args;
    }

    /**
     * 이미지 파일의 취약점을 {@link #scanArgs}와 같은 기준으로 검사하고 결과를 JSON으로 표준 출력에 내는 {@code podman run} 인자. 고정 버전 점검이 쓴다. 종료 코드는 발견과
     * 관계없이 0이고 발견은 JSON으로 읽는다.
     */
    public static List<String> scanJsonArgs(Path archive) {
        List<String> args = new ArrayList<>(scanArgs(archive));
        args.set(args.indexOf("--exit-code") + 1, "0");
        args.addAll(List.of("--format", "json"));
        return args;
    }

    /**
     * 레지스트리의 이미지를 바로 읽어 취약점을 검사하는(수정 가능한 HIGH 이상, 결과는 JSON으로 표준 출력에) {@code podman run} 인자. 이 PC의 컨테이너 엔진에 이미지를 받지 않는다.
     * 고정 버전 점검이 쓴다: 운영 서버와 같은 {@code linux/amd64}의 것을 본다. 종료 코드는 발견과 관계없이 0이고 발견은 JSON으로 읽는다.
     *
     * @param reference
     *            이미지({@code <저장소>@sha256:<다이제스트>})
     */
    public static List<String> remoteScanArgs(String reference) {
        List<String> args = new ArrayList<>(List.of("run", "--rm", "--arch", Os.containerArch(), "--read-only",
                "--cap-drop=all", "--security-opt=no-new-privileges", "--volume", CACHE_VOLUME + ":/cache"));
        args.add(Podman.imageByDigest(image()));
        args.addAll(List.of("image", "--image-src", "remote", "--platform", "linux/amd64", "--severity",
                "HIGH,CRITICAL", "--ignore-unfixed", "--format", "json", "--exit-code", "0", "--cache-dir", "/cache",
                "--timeout", TIMEOUT, "--no-progress", "--disable-telemetry", "--skip-version-check", reference));
        return args;
    }

    /**
     * 파일 하나를 읽는 실행(이미지의 SBOM과 취약점 검사, SBOM의 취약점 검사)에 같은 옵션: 끝나면 컨테이너를 지우고({@code --rm}), 이 PC의 CPU 종류를 쓰고, 루트 파일 시스템과 그
     * 파일은 읽기 전용이며, capability가 없다.
     *
     * <p>
     * 파일은 {@code label=disable}이 아니라 {@code z}로 붙여 SELinux 격리를 유지한다: 외부에서 온 이미지를 해석하는 컨테이너이고, 취약점 검사는 네트워크도 열려 있다.
     */
    private static List<String> runOptions(Path file, String input) {
        return new ArrayList<>(List.of("run", "--rm", "--arch", Os.containerArch(), "--read-only", "--cap-drop=all",
                "--security-opt=no-new-privileges", "--volume", file.toAbsolutePath() + ":" + input + ":ro,z"));
    }
}
