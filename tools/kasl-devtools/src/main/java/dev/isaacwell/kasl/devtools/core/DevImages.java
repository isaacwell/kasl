package dev.isaacwell.kasl.devtools.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

/**
 * 개발용 컨테이너의 이미지 목록. 기본은 이 도구의 리소스 {@code kasl/dev-images.env}(KASL 버전을 따른다)이고, 파일을 주면 그것을 읽는다
 * ({@code KASL_DEV_IMAGES_ENV}).
 */
public final class DevImages {

    /** 리소스 이름. */
    public static final String RESOURCE = "kasl/dev-images.env";

    private DevImages() {
    }

    /** 리소스의 목록. */
    public static EnvFile bundled() {
        try (InputStream in = DevImages.class.getClassLoader()
                .getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("리소스가 없습니다: " + RESOURCE);
            }
            return EnvFile.parse(Path.of(RESOURCE), new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 파일이 있으면 그 목록, 없으면(null) 리소스의 목록. 준 파일을 읽을 수 없으면 멈춘다. */
    public static EnvFile load(@Nullable Path file) {
        if (file == null) {
            return bundled();
        }
        if (!Files.isReadable(file)) {
            throw DevToolException.fail("이미지 목록이 없습니다: " + file);
        }
        return EnvFile.read(file);
    }
}
