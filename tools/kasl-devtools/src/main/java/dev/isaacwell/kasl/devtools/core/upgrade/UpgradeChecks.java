package dev.isaacwell.kasl.devtools.core.upgrade;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.FileVisitResult;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.YamlKeys;
import dev.isaacwell.kasl.devtools.core.SemVer;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 업그레이드 안내의 검사({@link UpgradeNotes.Check})를 사이트 폴더에 돌린다.
 */
public final class UpgradeChecks {

    /** glob으로 찾을 때 건너뛰는 폴더. */
    private static final Set<String> SKIP_DIRECTORIES = Set.of(".git", "node_modules", "build", "dist", ".gradle");

    private static final ObjectMapper JSON = JsonMapper.builder()
            .build();

    private static final Pattern GRADLE_DISTRIBUTION = Pattern
            .compile("gradle-([0-9]+(?:\\.[0-9]+)*(?:-(?:rc|milestone)-[0-9]+)?)-(?:bin|all)\\.zip");

    private UpgradeChecks() {
    }

    /**
     * 검사 결과.
     *
     * @param check
     *            검사
     * @param passed
     *            통과했는가
     * @param detail
     *            통과하지 못한 까닭(통과면 빈 문자열)
     */
    public record Result(UpgradeNotes.Check check, boolean passed, String detail) {

        static Result pass(UpgradeNotes.Check check) {
            return new Result(check, true, "");
        }

        static Result fail(UpgradeNotes.Check check, String detail) {
            return new Result(check, false, detail);
        }
    }

    /** 검사 하나를 돌린다. */
    public static Result evaluate(Path root, UpgradeNotes.Check check) {
        try {
            return switch (check.kind()) {
                case "exists" -> matches(root, check).isEmpty() ? Result.fail(check, "없습니다") : Result.pass(check);
                case "absent" -> {
                    List<String> found = matches(root, check);
                    yield found.isEmpty()
                            ? Result.pass(check)
                            : Result.fail(check, "남아 있습니다: " + String.join(", ", found));
                }
                case "contains" -> {
                    String text = read(file(root, check, 0));
                    if (text == null) {
                        yield Result.fail(check, "파일이 없습니다");
                    }
                    yield text.contains(check.args()
                            .get(1)) ? Result.pass(check) : Result.fail(check, "글이 없습니다");
                }
                case "not-contains" -> {
                    String text = read(file(root, check, 0));
                    yield text != null && text.contains(check.args()
                            .get(1)) ? Result.fail(check, "글이 남아 있습니다") : Result.pass(check);
                }
                case "yaml-key" -> {
                    String text = read(file(root, check, 0));
                    if (text == null) {
                        yield Result.fail(check, "파일이 없습니다");
                    }
                    yield YamlKeys.of(text)
                            .contains(check.args()
                                    .get(1)) ? Result.pass(check) : Result.fail(check, "키가 없습니다");
                }
                case "json-value" -> jsonValue(root, check);
                case "gradle-min" -> gradleMin(root, check);
                default -> Result.fail(check, "모르는 검사");
            };
        } catch (IOException e) {
            return Result.fail(check, "읽지 못했습니다: " + e.getMessage());
        }
    }

    private static Result jsonValue(Path root, UpgradeNotes.Check check) throws IOException {
        String text = read(file(root, check, 0));
        if (text == null) {
            return Result.fail(check, "파일이 없습니다");
        }
        JsonNode node;
        try {
            node = JSON.readTree(text)
                    .at(check.args()
                            .get(1));
        } catch (JacksonException | IllegalArgumentException e) {
            return Result.fail(check, "JSON으로 읽지 못했습니다: " + e.getMessage());
        }
        if (node.isMissingNode()) {
            return Result.fail(check, "값이 없습니다");
        }
        String actual = node.isValueNode() ? node.asString() : node.toString();
        String expected = check.args()
                .get(2);
        return actual.equals(expected) ? Result.pass(check) : Result.fail(check, "값이 " + actual + "입니다");
    }

    private static Result gradleMin(Path root, UpgradeNotes.Check check) throws IOException {
        String properties = read(root.resolve("gradle/wrapper/gradle-wrapper.properties"));
        if (properties == null) {
            return Result.fail(check, "gradle/wrapper/gradle-wrapper.properties가 없습니다");
        }
        String version = gradleVersion(properties);
        if (version == null) {
            return Result.fail(check, "distributionUrl에서 Gradle 버전을 읽지 못했습니다");
        }
        SemVer actual = SemVer.parse(toSemVer(version));
        SemVer minimum = SemVer.parse(toSemVer(check.args()
                .getFirst()));
        return actual.compareTo(minimum) >= 0 ? Result.pass(check) : Result.fail(check, "Gradle " + version + "입니다");
    }

    /** {@code distributionUrl}의 Gradle 버전({@code 9.2.1}, {@code 9.3-rc-1}). 없으면 null. */
    static @Nullable String gradleVersion(String properties) {
        Matcher matcher = GRADLE_DISTRIBUTION.matcher(properties);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Gradle 버전을 SemVer로: 빠진 수는 0, {@code -rc-1} → {@code -rc.1}. */
    static String toSemVer(String gradle) {
        String base = gradle;
        String tag = "";
        int dash = gradle.indexOf('-');
        if (dash >= 0) {
            base = gradle.substring(0, dash);
            tag = "-" + gradle.substring(dash + 1)
                    .replace('-', '.');
        }
        String[] parts = base.split("\\.", -1);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                out.append('.');
            }
            out.append(i < parts.length ? parts[i] : "0");
        }
        return out + tag;
    }

    /** exists·absent의 경로에 맞는 것(사이트 루트에 대한 / 구분 경로). 경로에 *, ?가 있으면 glob(** 는 폴더 여럿)으로 찾는다. */
    static List<String> matches(Path root, UpgradeNotes.Check check) throws IOException {
        String pattern = check.args()
                .getFirst();
        if (!isGlob(pattern)) {
            return Files.exists(root.resolve(pattern)) ? List.of(pattern) : List.of();
        }
        Pattern regex = globToRegex(pattern);
        List<String> found = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                Path name = dir.getFileName();
                if (!dir.equals(root) && name != null && SKIP_DIRECTORIES.contains(name.toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                if (!dir.equals(root) && regex.matcher(relative(root, dir))
                        .matches()) {
                    found.add(relative(root, dir));
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (regex.matcher(relative(root, file))
                        .matches()) {
                    found.add(relative(root, file));
                }
                return FileVisitResult.CONTINUE;
            }
        });
        found.sort(null);
        return found;
    }

    static boolean isGlob(String path) {
        return path.contains("*") || path.contains("?");
    }

    /** glob을 정규식으로: {@code **}{@code /}는 폴더 0개 이상, {@code **}는 무엇이든, {@code *}는 / 밖의 글자들, {@code ?}는 / 밖의 한 글자. */
    static Pattern globToRegex(String glob) {
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            if (glob.startsWith("**/", i)) {
                regex.append("(?:.*/)?");
                i += 2;
            } else if (glob.startsWith("**", i)) {
                regex.append(".*");
                i += 1;
            } else if (c == '*') {
                regex.append("[^/]*");
            } else if (c == '?') {
                regex.append("[^/]");
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(regex.toString());
    }

    private static String relative(Path root, Path path) {
        return root.relativize(path)
                .toString()
                .replace('\\', '/');
    }

    private static Path file(Path root, UpgradeNotes.Check check, int index) {
        return root.resolve(check.args()
                .get(index));
    }

    private static @Nullable String read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        return Files.readString(file, StandardCharsets.UTF_8);
    }
}
