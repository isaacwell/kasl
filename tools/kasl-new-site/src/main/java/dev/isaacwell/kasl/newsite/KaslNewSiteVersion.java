package dev.isaacwell.kasl.newsite;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

import org.jspecify.annotations.Nullable;

/**
 * 이 생성기의 KASL 버전(모든 KASL 산출물은 같은 버전이다). 만드는 사이트의 {@code kaslVersion}이 이 값이다. 빌드가
 * {@code kasl-new-site-version.properties}에 적는다.
 */
public final class KaslNewSiteVersion {

    static final String RESOURCE = "/dev/isaacwell/kasl/newsite/kasl-new-site-version.properties";

    private KaslNewSiteVersion() {
    }

    /** 이 생성기의 버전. 빌드가 적은 파일이 없으면(IDE에서 바로 돌릴 때) null. */
    public static @Nullable String current() {
        try (InputStream in = KaslNewSiteVersion.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                return null;
            }
            Properties properties = new Properties();
            properties.load(in);
            String version = properties.getProperty("version", "")
                    .strip();
            return version.isEmpty() ? null : version;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
