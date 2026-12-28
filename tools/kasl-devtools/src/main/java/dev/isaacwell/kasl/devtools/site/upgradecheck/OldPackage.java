package dev.isaacwell.kasl.devtools.site.upgradecheck;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Tools;

/**
 * 올리기 전 버전의 {@code @isaacwell/kasl} 패키지에서 파일을 읽는다({@code upgrade --diff}). {@code npm pack @isaacwell/kasl@<버전>}으로 받은
 * npm 패키지(.tgz, npm의 캐시나 레지스트리, 사이트의 {@code .npmrc})을 {@code build/kasl-upgrade/npm/}에 두고 그 안의 {@code package/<경로>}를
 * 읽는다. 받지 못하면 null이다(공개 전 버전이거나 오프라인).
 */
final class OldPackage {

    private final Path root;
    private final Map<String, @Nullable Path> tarballs = new HashMap<>();

    OldPackage(Path root) {
        this.root = root;
    }

    /** 그 버전의 패키지 안 파일의 글. 받지 못하면 null. */
    @Nullable
    String read(String version, String packagePath) throws IOException {
        Path tarball = tarballs.containsKey(version) ? tarballs.get(version) : fetch(version);
        tarballs.put(version, tarball);
        if (tarball == null) {
            return null;
        }
        try (InputStream in = new GZIPInputStream(Files.newInputStream(tarball))) {
            byte[] content = TarEntries.find(in, "package/" + packagePath);
            return content == null ? null : new String(content, StandardCharsets.UTF_8);
        }
    }

    private @Nullable Path fetch(String version) throws IOException {
        Path dir = root.resolve("build/kasl-upgrade/npm/" + version);
        Path tarball = dir.resolve("isaacwell-kasl-" + version + ".tgz");
        if (Files.isRegularFile(tarball)) {
            return tarball;
        }
        if (!Tools.has("npm")) {
            return null;
        }
        Files.createDirectories(dir);
        ProcResult result = Proc.of(List.of(Tools.npm(), "pack", "@isaacwell/kasl@" + version, "--pack-destination",
                dir.toString(), "--silent"))
                .dir(root.resolve("frontend"))
                .capture()
                .timeout(Duration.ofMinutes(2))
                .run();
        return result.ok() && Files.isRegularFile(tarball) ? tarball : null;
    }
}
