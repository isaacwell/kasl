package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

/**
 * 사이트 저장소의 사이트 코드: 백엔드 설정 파일({@code backend/src/main/resources/application.yaml})의 {@code kasl.site.code}. 앱이 시작할 때 읽는
 * 값과 같은 곳이다. 개발 명령(개발용 실행, 실제 서버 E2E, 릴리스)은 배포 템플릿({@code deploy/})이 아니라 이 값을 읽는다(권장 인프라를 쓰지 않는 사이트에도 있다).
 */
public final class SiteCode {

    /** 사이트 루트에 대한 설정 파일의 자리. */
    public static final String APPLICATION_YAML = "backend/src/main/resources/application.yaml";

    /** 설정 키. */
    public static final String KEY = "kasl.site.code";

    private SiteCode() {
    }

    /** 사이트 코드. 파일이 없거나 값이 없으면 null(모양은 쓰는 명령이 본다). */
    public static @Nullable String read(Path siteRoot) {
        Path file = siteRoot.resolve(APPLICATION_YAML);
        if (!Files.isReadable(file)) {
            return null;
        }
        try {
            String value = YamlKeys.scalars(Files.readString(file, StandardCharsets.UTF_8))
                    .get(KEY);
            return value == null || value.isEmpty() ? null : value;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
