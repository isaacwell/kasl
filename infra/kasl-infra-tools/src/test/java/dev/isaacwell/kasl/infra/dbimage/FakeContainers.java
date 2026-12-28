package dev.isaacwell.kasl.infra.dbimage;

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
import dev.isaacwell.kasl.devtools.release.Containers;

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
    /** DB 이미지 빌드의 종료 코드. 0이 아니면 그 코드로 멈춘다. */
    int dbBuildExitCode = 0;
    boolean available = true;

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public void build(String platform, boolean noCache, @Nullable String appJar, String tag, Path file,
            Path context) {
        if (dbBuildExitCode != 0 && tag.contains("-db:")) {
            throw new DevToolException(dbBuildExitCode, "");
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
