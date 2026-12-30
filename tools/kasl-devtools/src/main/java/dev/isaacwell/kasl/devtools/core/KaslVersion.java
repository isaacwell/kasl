package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 이 도구의 KASL 버전(모든 KASL 산출물은 같은 버전이다). 빌드가 {@code kasl-version.properties}에 적어 jar에 넣는다. 권장 인프라의 배포 명령이 서버 도구의 버전과
 * 비교하고, {@code build server-tools}가 서버 도구 번들에 적는다.
 */
public final class KaslVersion {

    static final String RESOURCE = "/dev/isaacwell/kasl/devtools/kasl-version.properties";

    /** 버전을 알 수 없을 때(빌드가 적은 파일이 없을 때). */
    public static final String UNKNOWN = "unknown";

    private KaslVersion() {
    }

    /** 이 도구의 KASL 버전. 알 수 없으면 {@link #UNKNOWN}. */
    public static String current() {
        try (InputStream in = KaslVersion.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return UNKNOWN;
            }
            Properties properties = new Properties();
            properties.load(in);
            String version = properties.getProperty("version", "")
                    .strip();
            return version.isEmpty() ? UNKNOWN : version;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 사이트가 쓰는 KASL 버전({@code gradle.properties}의 {@code kaslVersion}). 이 도구의 버전과 다르면 멈춘다(실행 스크립트 {@code kasl}은
     * {@code kaslVersion}의 도구를 설치해 부르므로 보통은 같다). 도구의 버전을 모르면(IDE에서 돌림) 사이트의 버전을 그대로 쓴다.
     *
     * @throws DevToolException
     *             사이트 저장소가 아니거나(kaslVersion 없음) 버전이 다를 때(1)
     */
    public static String requireSite(Path root) {
        Path properties = GradleProperties.of(root);
        String site = GradleProperties.get(properties, GradleProperties.KASL_VERSION);
        if (site == null) {
            throw DevToolException.fail("사이트 프로젝트 폴더가 아닙니다: " + properties + "에 kaslVersion이 없습니다");
        }
        String tool = current();
        if (!tool.equals(UNKNOWN) && !tool.equals(site)) {
            throw DevToolException.fail("이 도구의 버전(" + tool + ")이 kaslVersion(" + site
                    + ")과 다릅니다. ./kasl로 실행하면 kaslVersion 버전의 도구를 설치해 실행합니다");
        }
        return site;
    }
}
