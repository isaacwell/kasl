package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.EnvFile;

/**
 * 운영자 PC의 릴리스·배포 기록 보관소. {@code release load}가 기록 파일과 SBOM을 버전마다 보관하고, 권장 인프라의 {@code ops deploy}가 배포한 버전을 적는다.
 * {@code sbom find|scan}이 그 사이트의 운영 서버에 마지막으로 배포한 버전의 SBOM을 본다(이 PC의 기록이라 다른 운영자가 배포했으면 다를 수 있다).
 *
 * <pre>
 *   &lt;보관소&gt;/&lt;사이트&gt;/releases/&lt;버전&gt;/release              기록 파일(release build가 쓴 것 그대로)
 *   &lt;보관소&gt;/&lt;사이트&gt;/releases/&lt;버전&gt;/&lt;종류&gt;.cdx.json       SBOM(backend, frontend, image, db-image)
 *   &lt;보관소&gt;/&lt;사이트&gt;/loaded.log                           불러온 릴리스(시각, 버전, 태그, 커밋)
 *   &lt;보관소&gt;/&lt;사이트&gt;/deployments.log                      배포(시각, 서버 별칭, SSH 대상, 운영 서버 yes|no, 이미지, 이미지 id, 버전)
 * </pre>
 *
 * 보관소는 환경 변수 {@code KASL_RELEASES_DIR}, 없으면 {@code <홈>/.kasl/releases}다(사이트 저장소 밖: {@code git clean}이나 저장소를 새로 받아도
 * 남는다). 이미지 파일은 크기 때문에 보관하지 않는다. 두 로그({@code *.log})는 한 줄에 하나씩이고 칸을 탭으로 나눈다.
 */
public final class ReleaseStore {

    /** 보관소 자리를 바꾸는 환경 변수. */
    public static final String ENV = "KASL_RELEASES_DIR";

    /** 보관소 안의 버전 폴더에 두는 기록 파일 이름. */
    public static final String RECORD = "release";

    private static final Pattern SITE = Pattern.compile("[a-z][a-z0-9]{0,30}");

    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(ZoneOffset.UTC);

    private final Path dir;

    public ReleaseStore(Path dir) {
        this.dir = dir;
    }

    /** 환경 변수나 홈 폴더로 정한 보관소. */
    public static ReleaseStore of(Context context) {
        String configured = context.env(ENV, "");
        if (!configured.isEmpty()) {
            return new ReleaseStore(context.cwd()
                    .resolve(configured));
        }
        return new ReleaseStore(Path.of(System.getProperty("user.home"), ".kasl", "releases"));
    }

    public Path dir() {
        return dir;
    }

    /** 사이트의 폴더. 사이트 코드의 모양이 틀리면 멈춘다. */
    public Path siteDir(String site) {
        if (!SITE.matcher(site)
                .matches()) {
            throw ReleaseRecord.die("사이트 코드의 모양이 틀렸습니다: " + site);
        }
        return dir.resolve(site);
    }

    /** 버전의 폴더. */
    public Path releaseDir(String site, String version) {
        if (!VERSION.matcher(version)
                .matches()) {
            throw ReleaseRecord.die("버전 형식이 틀렸습니다: " + version);
        }
        return siteDir(site).resolve("releases")
                .resolve(version);
    }

    /**
     * 확인을 마친 릴리스의 기록 파일과 SBOM을 보관한다({@code release load}). 같은 버전을 다시 불러오면 덮어쓴다.
     *
     * @return 보관한 폴더
     */
    public Path keep(ReleaseRecord record) {
        String site = record.value("SITE");
        String version = record.value("TAG")
                .replaceFirst("^v", "");
        Path target = releaseDir(site, version);
        try {
            Files.createDirectories(target);
            Files.copy(record.recordFile(), target.resolve(RECORD), StandardCopyOption.REPLACE_EXISTING);
            for (Map.Entry<String, ReleaseRecord> sbom : record.sboms()
                    .entrySet()) {
                Files.copy(sbom.getValue()
                        .archive(), target.resolve(sbom.getKey() + ".cdx.json"), StandardCopyOption.REPLACE_EXISTING);
            }
            append(siteDir(site).resolve("loaded.log"),
                    AT.format(Instant.now()) + "\t" + version + "\t" + record.value("TAG") + "\t"
                            + record.value("COMMIT"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return target;
    }

    /**
     * 배포를 적는다(권장 인프라의 {@code ops deploy}가 서버의 배포가 끝난 뒤 부른다).
     *
     * @param server
     *            서버 별칭
     * @param target
     *            SSH 대상({@code kim@10.88.3.1})
     * @param production
     *            운영 서버인가
     * @param version
     *            배포한 버전(이미지 태그)
     */
    public void recordDeployment(String site, String server, String target, boolean production, String image,
            String imageId, String version) {
        try {
            Files.createDirectories(siteDir(site));
            append(siteDir(site).resolve("deployments.log"),
                    AT.format(Instant.now()) + "\t" + server + "\t" + target + "\t"
                            + (production ? "yes" : "no") + "\t" + image + "\t" + imageId + "\t" + version);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 운영 서버에 마지막으로 배포한 버전(개발 서버 배포는 건너뛴다). 운영 서버의 배포 기록이 없으면 null. */
    public @Nullable String deployedVersion(String site) {
        Path log = siteDir(site).resolve("deployments.log");
        if (!Files.isRegularFile(log)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            for (int i = lines.size() - 1; i >= 0; i--) {
                String[] parts = lines.get(i)
                        .split("\t", -1);
                if (parts.length > 6 && parts[3].equals("yes") && !parts[6].isEmpty()) {
                    return parts[6];
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 마지막으로 불러온 버전. 기록이 없으면 null. */
    public @Nullable String loadedVersion(String site) {
        return lastColumn(siteDir(site).resolve("loaded.log"), 1);
    }

    /**
     * 보관한 버전의 기록(이름 → 값, {@code release load}가 둔 것). 없으면 빈 맵. 배포가 이미지 id를 이 기록과 비교한다.
     */
    public Map<String, String> record(String site, String version) {
        return EnvFile.readIfExists(releaseDir(site, version).resolve(RECORD))
                .asMap();
    }

    /**
     * 버전의 SBOM 파일(종류 → 파일). 보관한 것이 없으면 빈 맵.
     */
    public Map<String, Path> sboms(String site, String version) {
        Path release = releaseDir(site, version);
        Map<String, Path> found = new LinkedHashMap<>();
        Map<String, String> values = EnvFile.readIfExists(release.resolve(RECORD))
                .asMap();
        values.forEach((key, value) -> {
            String kind = ReleaseRecord.sbomKind(key);
            if (kind != null && !value.isEmpty()) {
                Path file = release.resolve(kind + ".cdx.json");
                if (Files.isRegularFile(file)) {
                    found.put(kind, file);
                }
            }
        });
        return found;
    }

    private static @Nullable String lastColumn(Path log, int column) {
        if (!Files.isRegularFile(log)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(log, StandardCharsets.UTF_8);
            for (int i = lines.size() - 1; i >= 0; i--) {
                String[] parts = lines.get(i)
                        .split("\t", -1);
                if (parts.length > column && !parts[column].isEmpty()) {
                    return parts[column];
                }
            }
            return null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void append(Path log, String line) throws IOException {
        Files.writeString(log, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
    }
}
