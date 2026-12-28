package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.DevToolException;

/** podman 대신 부른 것을 적어 두는 가짜. save는 이미지 이름을 담은 파일을 쓰고, id는 미리 정한 값이다. */
final class FakeContainers implements Containers {

    /** 빌드 한 번. */
    record Build(String platform, boolean noCache, @Nullable String appJar, String tag, String containerfile,
            List<String> contextFiles) {
    }

    final List<Build> builds = new ArrayList<>();
    final List<Path> loads = new ArrayList<>();
    final Map<String, String> ids = new HashMap<>();
    /** 도구 컨테이너 실행({@code podman run …})의 인자들. */
    final List<List<String>> runs = new ArrayList<>();
    int runExitCode = 0;
    /** SBOM의 취약점 검사({@code trivy sbom})가 내는 결과. 기본은 패키지 하나, 취약점 없음. */
    String sbomScanResult = ReleaseTest.scanResult("");
    /** SBOM의 취약점 검사만의 종료 코드. */
    int sbomScanExitCode = 0;
    boolean available = true;
    /** 0이 아니면 build가 이 종료 코드로 실패한다. */
    int buildExitCode = 0;

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public void build(String platform, boolean noCache, @Nullable String appJar, String tag, Path file,
            Path context) {
        if (buildExitCode != 0) {
            throw new DevToolException(buildExitCode, "");
        }
        try (Stream<Path> files = Files.list(context)) {
            builds.add(new Build(platform, noCache, appJar, tag, Files.readString(file, StandardCharsets.UTF_8),
                    files.map(path -> path.getFileName()
                            .toString())
                            .sorted()
                            .toList()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void save(String image, Path archive) {
        try {
            Files.writeString(archive, "image " + image, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void load(Path archive) {
        loads.add(archive);
    }

    @Override
    public String imageId(String image) {
        return ids.getOrDefault(image, "");
    }

    /** 표준 출력을 파일로 받으면 OS 패키지 하나가 든 CycloneDX를 쓴다(trivy의 이미지 SBOM 흉내). */
    @Override
    public int run(List<String> args, @Nullable Path stdout) {
        runs.add(List.copyOf(args));
        if (args.contains("sbom") && stdout != null) {
            try {
                Files.writeString(stdout, sbomScanResult, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return sbomScanExitCode;
        }
        if (stdout != null && runExitCode == 0) {
            try {
                Files.writeString(stdout, """
                        {"bomFormat":"CycloneDX","specVersion":"1.6","components":[
                        {"type":"library","name":"libc6","version":"2.41-1","purl":"pkg:deb/ubuntu/libc6@2.41-1"}]}
                        """, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return runExitCode;
    }
}
