package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.CycloneDx;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 릴리스의 SBOM(CycloneDX JSON) 다루기. 릴리스 빌드가 실행 jar에서 백엔드·프론트 SBOM을 꺼내고 trivy 컨테이너로 이미지 SBOM을 만들어 이미지 파일 곁에
 * {@code <사이트>-<버전>.sbom-<종류>.cdx.json}으로 두며, 기록에는 {@code SBOM_<종류>=<파일 이름>}과 {@code SBOM_<종류>_SHA256}을 적는다(종류:
 * {@code BACKEND}, {@code FRONTEND}, {@code IMAGE}, 확장의 {@code DB_IMAGE}). verify·load·배포는 기록의 {@code SBOM_} 줄을 모두 같은
 * 규칙으로 다룬다.
 */
public final class Sboms {

    /** 실행 jar 안의 백엔드 SBOM(Spring Boot가 CycloneDX 플러그인의 결과를 넣는 자리, 매니페스트 {@code Sbom-Location}). */
    public static final String JAR_BACKEND = "META-INF/sbom/application.cdx.json";

    /** 실행 jar 안의 프론트 SBOM(Vite 플러그인이 쓰고 사이트 Gradle 플러그인이 넣는다). */
    public static final String JAR_FRONTEND = "BOOT-INF/classes/kasl-frontend/kasl-sbom.cdx.json";

    /** 기록의 SBOM 줄 이름의 접두어. */
    public static final String KEY_PREFIX = "SBOM_";

    /** 곁 파일 이름의 모양. */
    public static final Pattern FILE = Pattern
            .compile("[a-z][a-z0-9]{0,30}-[A-Za-z0-9._-]+\\.sbom-[a-z-]+\\.cdx\\.json");

    /** 기록 줄의 종류(대문자, 밑줄). */
    static final Pattern KIND = Pattern.compile("[A-Z][A-Z_]{0,30}");

    private Sboms() {
    }

    /** 기록 줄의 종류({@code DB_IMAGE}) → 사람과 파일이 쓰는 종류({@code db-image}). */
    public static String kindName(String key) {
        return key.toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    /** 곁 파일 이름: {@code <사이트>-<버전>.sbom-<종류>.cdx.json}. */
    public static String fileName(String site, String version, String kind) {
        return site + "-" + version + ".sbom-" + kindName(kind) + ".cdx.json";
    }

    /** {@code build image}가 이미지 파일 곁에 두는 프론트 SBOM. {@code check image}가 이미지와 함께 검사한다. */
    static Path besideImage(Path archive) {
        return archive.resolveSibling(archive.getFileName() + ".sbom-frontend.cdx.json");
    }

    /**
     * 실행 jar에서 SBOM 하나를 꺼낸다.
     *
     * @return 꺼냈으면 true, jar에 없으면 false
     */
    static boolean extract(Path jar, String entry, Path out) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry found = zip.getEntry(entry);
            if (found == null) {
                return false;
            }
            Files.write(out, zip.getInputStream(found)
                    .readAllBytes());
            return true;
        }
    }

    /**
     * 이미지 파일의 SBOM(OS 패키지, 이미지 안의 라이브러리)을 다이제스트로 고정한 trivy 컨테이너로 만든다({@link Trivy}). 레지스트리나 컨테이너 소켓 없이 이미지 파일을 읽기 전용으로
     * 넘기고 네트워크를 끈다. 취약점 DB는 받지 않는다(라이선스만 본다).
     *
     * @return 만들었으면 true. 검사용 건너뛰기({@code KASL_RELEASE_SKIP_IMAGE_SBOM=1})면 false(기록에 남아 load가 거부한다)
     */
    public static boolean createImageSbom(Context context, Containers containers, Path archive, Path out) {
        if (context.flag("KASL_RELEASE_SKIP_IMAGE_SBOM")) {
            context.err()
                    .println(
                            GuideText.fold("경고: 이미지 SBOM을 만들지 않았습니다(검사용 KASL_RELEASE_SKIP_IMAGE_SBOM=1, load가 거부합니다)"));
            context.err()
                    .flush();
            return false;
        }
        if (!containers.available()) {
            throw ReleaseRecord.die("도구가 없습니다: podman (이미지 SBOM)");
        }
        context.out()
                .flush();
        int code = containers.run(Trivy.sbomArgs(archive), out);
        if (code != 0) {
            throw new DevToolException(code, "");
        }
        return true;
    }

    /**
     * SBOM 파일의 구성 요소(중첩 포함, 이름·버전 차례). 이름은 Maven이면 {@code group:name}, npm이면 {@code @scope/name}, 그 밖(OS 패키지 등)은 이름
     * 그대로.
     */
    public static List<Component> components(String kind, Path file) {
        return CycloneDx.read(file)
                .stream()
                .map(entry -> new Component(kind, entry.name(), entry.version(), entry.licenses(), entry.purl()))
                .toList();
    }

    /**
     * 찾는 버전과 맞는지: 같거나, 앞부분이 같고 바로 뒤가 숫자가 아니다({@code 2.17}은 {@code 2.17.1}과 맞고 {@code 2.170}과 맞지 않는다). 버전을 주지 않았으면(null)
     * 늘 맞다.
     */
    public static boolean versionMatches(String actual, @Nullable String wanted) {
        if (wanted == null || actual.equals(wanted)) {
            return true;
        }
        return actual.startsWith(wanted) && !Character.isDigit(actual.charAt(wanted.length()));
    }

    /** 이름이나 패키지 주소(purl)에 찾는 글자가 드는지(대소문자 무시). */
    public static boolean nameMatches(Component component, String needle) {
        String lower = needle.toLowerCase(Locale.ROOT);
        return component.name()
                .toLowerCase(Locale.ROOT)
                .contains(lower)
                || component.purl()
                        .toLowerCase(Locale.ROOT)
                        .contains(lower);
    }

    /**
     * SBOM의 구성 요소 하나.
     *
     * @param kind
     *            SBOM의 종류({@code backend}, {@code frontend}, {@code image}, {@code db-image})
     * @param name
     *            이름
     * @param version
     *            버전
     * @param licenses
     *            라이선스(여럿이면 {@code /}로 잇는다)
     * @param purl
     *            패키지 주소
     */
    public record Component(String kind, String name, String version, String licenses, String purl) {
    }
}
