package dev.isaacwell.kasl.devtools.release;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 이 패키지가 갖는 KASL 기본 파일(리소스)과 사이트의 덮어쓰기. 사이트 루트에 같은 구실의 파일({@code Containerfile}, {@code .squawk.toml})이 있으면 그것을 쓰고
 * 경고한다. 리소스는 쓰는 명령이 임시 폴더에 꺼내 도구에 준다.
 */
public final class ReleaseResources {

    /** 앱 이미지의 Containerfile. 사이트 루트의 {@code Containerfile}이 덮어쓴다. */
    static final String APP_CONTAINERFILE = "Containerfile";

    /** squawk 설정. 사이트 루트의 {@code .squawk.toml}이 덮어쓴다. */
    static final String SQUAWK = "squawk.toml";

    /** semgrep 규칙(바깥에서 규칙을 받지 않는다). */
    static final String SEMGREP = "semgrep.yml";

    private ReleaseResources() {
    }

    /**
     * 쓸 파일.
     *
     * @param path
     *            파일의 자리(사이트 것이면 사이트의 파일, 아니면 꺼낸 리소스)
     * @param site
     *            사이트가 덮어쓴 것인가
     */
    record Choice(Path path, boolean site) {

        /** 기록 파일에 적는 값({@code kasl}, {@code site}). */
        String origin() {
            return site ? "site" : "kasl";
        }
    }

    /** 리소스의 글. */
    static String text(String name) {
        try (InputStream in = ReleaseResources.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("리소스가 없습니다: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 리소스를 파일로 꺼낸다. 폴더가 없으면 만든다. */
    static Path extract(String name, Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath()
                    .getParent());
            Files.writeString(file, text(name), StandardCharsets.UTF_8);
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 사이트의 파일이 있으면 그것을, 없으면 리소스를 꺼낸 것을 고른다. 사이트의 것을 쓰면 표준 오류에 경고를 찍는다.
     *
     * @param siteFile
     *            사이트 루트에 대한 덮어쓰기 파일의 자리(예: {@code Containerfile})
     * @param resource
     *            리소스 이름
     * @param tempDir
     *            리소스를 꺼낼 폴더
     */
    static Choice choose(Path root, String siteFile, String resource, Path tempDir, PrintStream err) {
        Path site = root.resolve(siteFile);
        if (Files.isRegularFile(site)) {
            err.println(
                    GuideText.fold(
                            "경고: 사이트의 " + siteFile + "을 사용합니다(KASL 기본값 대신). KASL 버전을 업그레이드할 때 기본값의 변경된 점을 직접 반영하세요"));
            err.flush();
            return new Choice(site, true);
        }
        return new Choice(extract(resource, tempDir.resolve(resource)), false);
    }

    /** Containerfile의 첫 {@code FROM} 이미지. 없으면 null. */
    public static @Nullable String baseImage(String containerfile) {
        for (String line : containerfile.split("\n", -1)) {
            String text = line.strip();
            if (text.regionMatches(true, 0, "FROM ", 0, 5)) {
                String[] words = text.substring(5)
                        .strip()
                        .split("\\s+", -1);
                for (String word : words) {
                    if (!word.startsWith("--")) {
                        return word;
                    }
                }
            }
        }
        return null;
    }
}
