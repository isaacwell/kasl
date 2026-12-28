package dev.isaacwell.kasl.newsite;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.jspecify.annotations.Nullable;

/**
 * 만든 사이트의 파일 하나.
 *
 * <p>
 * 경로는 사이트 루트에 대한 상대 경로이고 구분자는 {@code /}다. 실행 비트는 원본이 {@code #!}로 시작하는 파일에 준다(셸 스크립트, {@code gradlew}).
 */
public final class SiteFile {

    private final String path;
    private final byte[] content;
    private final boolean executable;

    public SiteFile(String path, byte[] content, boolean executable) {
        this.path = path;
        this.content = content.clone();
        this.executable = executable;
    }

    public String path() {
        return path;
    }

    public byte[] content() {
        return content.clone();
    }

    /** 글 파일로 읽은 내용(UTF-8). */
    public String text() {
        return new String(content, StandardCharsets.UTF_8);
    }

    public boolean executable() {
        return executable;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof SiteFile file && path.equals(file.path) && executable == file.executable
                && Arrays.equals(content, file.content);
    }

    @Override
    public int hashCode() {
        return path.hashCode() * 31 + Arrays.hashCode(content);
    }

    @Override
    public String toString() {
        return path + (executable ? " (실행)" : "") + " " + content.length + "바이트";
    }
}
