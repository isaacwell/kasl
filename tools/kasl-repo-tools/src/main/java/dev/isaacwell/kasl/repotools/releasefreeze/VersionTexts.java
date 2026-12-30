package dev.isaacwell.kasl.repotools.releasefreeze;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 릴리스 조건: 지금 버전을 적은 글({@link #TEXTS})이 릴리스할 버전과 같은지 본다. 버전을 올릴 때 이 글을 빠뜨리면 릴리스한 문서와 npm 패키지의 README가 지난 버전을 지금 버전이라고
 * 소개한다. 글을 찾지 못해도 문제로 본다: 문장을 고친 뒤 검사가 아무것도 보지 않게 되는 것을 막는다.
 */
final class VersionTexts {

    /**
     * 지금 버전을 적은 글.
     *
     * @param path
     *            저장소 루트에 대한 경로
     * @param pattern
     *            그 문장. 첫 묶음이 버전이다
     */
    record Text(String path, Pattern pattern) {
    }

    private static final String VERSION = "([0-9]+\\.[0-9]+\\.[0-9]+)";

    static final List<Text> TEXTS = List.of(new Text("README.md", Pattern.compile("지금 버전은 " + VERSION + "이")),
            new Text("docs/status.md", Pattern.compile("(?m)^" + VERSION + "의 상태입니다")),
            new Text("frontend/packages/kasl/README.md", Pattern.compile("지금은 " + VERSION + "이")),
            new Text("frontend/packages/kasl-config/README.md", Pattern.compile("지금은 " + VERSION + "이")));

    private VersionTexts() {
    }

    /** 문제가 없으면 빈 목록. */
    static List<String> check(Path root, String version) {
        List<String> problems = new ArrayList<>();
        for (Text text : TEXTS) {
            Path file = root.resolve(text.path());
            Matcher matcher = text.pattern()
                    .matcher(read(file));
            if (!matcher.find()) {
                problems.add(text.path() + ": 지금 버전을 적은 글을 찾지 못했습니다. 문장을 고쳤으면 VersionTexts도 고치세요");
            } else if (!matcher.group(1)
                    .equals(version)) {
                problems.add(text.path() + ": 적힌 버전 " + matcher.group(1) + ", 릴리스할 버전 " + version);
            }
        }
        return problems;
    }

    private static String read(Path file) {
        try {
            return Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
