package dev.isaacwell.kasl.release.internal;

import dev.isaacwell.kasl.core.internal.KaslVersion;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;

/**
 * 실행 jar의 버전과 릴리스 정보. 사이트 Gradle 플러그인이 빌드 때 {@code META-INF/kasl/release.properties}에 쓴다. 릴리스 빌드
 * ({@code ./kasl release build})가 태그와 커밋을 주고, 개발 빌드에는 그 둘이 없다.
 *
 * @param kaslVersion
 *            KASL 버전. 파일이 없으면 코어 jar의 매니페스트 버전, 그것도 없으면(클래스 폴더에서 실행) null
 * @param siteVersion
 *            사이트 버전(사이트 빌드의 {@code version}). 없으면 null
 * @param releaseTag
 *            릴리스 태그(예: {@code v1.4.0}). 개발 빌드는 null
 * @param releaseCommit
 *            릴리스 커밋. 개발 빌드는 null
 */
public record ReleaseInfo(@Nullable String kaslVersion, @Nullable String siteVersion, @Nullable String releaseTag,
        @Nullable String releaseCommit) {

    /** 사이트 Gradle 플러그인이 쓰는 자리. */
    public static final String LOCATION = "classpath:META-INF/kasl/release.properties";

    /**
     * jar의 릴리스 정보를 읽는다. 파일이 없으면 코어의 버전만 채운다.
     */
    public static ReleaseInfo load(ResourceLoader resourceLoader) {
        Resource resource = resourceLoader.getResource(LOCATION);
        if (!resource.exists()) {
            return new ReleaseInfo(KaslVersion.current(), null, null, null);
        }
        Properties properties = new Properties();
        try (InputStream in = resource.getInputStream()) {
            properties.load(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String kasl = blankToNull(properties.getProperty("kasl.version"));
        return new ReleaseInfo(kasl == null ? KaslVersion.current() : kasl,
                blankToNull(properties.getProperty("site.version")),
                blankToNull(properties.getProperty("release.tag")),
                blankToNull(properties.getProperty("release.commit")));
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
