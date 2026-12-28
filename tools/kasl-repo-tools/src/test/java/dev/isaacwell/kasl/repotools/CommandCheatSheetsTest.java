package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Dispatcher;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * 명령 치트 시트 둘이 실제 명령 목록과 빠짐없이 맞는지 본다. {@code docs/dev-setup/commands.md}는 {@code ./kasl-repo --list}와,
 * {@code docs/site-guide/commands.md}는 권장 인프라 사이트의 {@code ./kasl --list}와 비교한다.
 *
 * <p>
 * 문서의 글 안 코드({@code `./kasl-repo build backend --rerun-tests`})에서 실행 스크립트 뒤의 낱말을 읽어 가장 긴 명령 경로를 찾는다. 맞는 명령이 없는 것과 문서에 한
 * 번도 나오지 않는 명령을 실패로 알린다. 명령을 더하거나 이름을 바꾸면 치트 시트도 함께 고친다.
 */
class CommandCheatSheetsTest {

    /** 글 안 코드. */
    private static final Pattern INLINE_CODE = Pattern.compile("`([^`\\n]+)`");

    /** 명령 경로의 낱말(디스패처와 같은 규칙). */
    private static final Pattern WORD = Pattern.compile("[a-z0-9][a-z0-9-]*");

    /** 디스패처가 직접 받는 것: 명령 목록과 사용법. */
    private static final Set<String> BUILT_IN = Set.of("help", "--list", "--help");

    /** 낱말 사이의 빈칸. */
    private static final Pattern SPACES = Pattern.compile("\\s+");

    /** 경로 사이의 빈칸(두 칸 이상)으로 {@code --list}의 줄을 나눈다. */
    private static final Pattern LIST_SEPARATOR = Pattern.compile(" {2,}");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 실제 실행 스크립트와 같은 명령들로 {@code --list}를 돌려 경로를 읽는다. */
    static List<String> listedPaths(String program, List<Command> commands, Workspace.Kind kind) {
        Path root = repoRoot();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
        Context context = new Context(new Workspace(root, kind), root, Map.of(), out, sink, new Cleanups());
        int code = new Dispatcher(program, commands).dispatch(context, "--list");
        assertThat(code).isZero();
        List<String> paths = new ArrayList<>();
        for (String line : bytes.toString(StandardCharsets.UTF_8)
                .split("\n", -1)) {
            if (!line.isBlank()) {
                paths.add(LIST_SEPARATOR.split(line.strip(), 2)[0]);
            }
        }
        return paths;
    }

    /**
     * 문서의 글 안 코드에서 {@code program} 뒤의 낱말들(낱말이 아닌 인자에서 멈춘다)을 차례대로 돌려준다. 첫 자리부터 낱말이 아닌 것({@code ./kasl <동사> …}처럼 사용법의
     * 형식)은 명령이 아니라 넘어간다.
     */
    static List<List<String>> invocations(String program, String markdown) {
        List<List<String>> found = new ArrayList<>();
        Matcher matcher = INLINE_CODE.matcher(markdown);
        while (matcher.find()) {
            String code = matcher.group(1)
                    .strip();
            if (!code.startsWith(program + " ")) {
                continue;
            }
            String[] tokens = SPACES.split(code.substring(program.length())
                    .strip(), -1);
            List<String> words = new ArrayList<>();
            for (String token : tokens) {
                if (words.isEmpty() && BUILT_IN.contains(token)) {
                    words.add(token);
                    break;
                }
                if (!WORD.matcher(token)
                        .matches()) {
                    break;
                }
                words.add(token);
            }
            if (!words.isEmpty()) {
                found.add(words);
            }
        }
        return found;
    }

    /** 낱말들을 가장 긴 명령 경로로 푼다. 디스패처가 직접 받는 것은 그대로, 풀리지 않으면 null이다. */
    static @Nullable String resolve(List<String> words, Set<String> paths) {
        if (words.size() == 1 && BUILT_IN.contains(words.getFirst())) {
            return words.getFirst();
        }
        for (int size = words.size(); size > 0; size--) {
            String candidate = String.join(" ", words.subList(0, size));
            if (paths.contains(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    /** 문서와 명령 목록의 차이: 풀리지 않는 것(문서의 글 그대로)과 문서에 없는 명령 경로. */
    record Mismatch(List<String> unknown, List<String> missing) {
    }

    static Mismatch compare(String program, String markdown, List<String> listed) {
        Set<String> paths = new LinkedHashSet<>(listed);
        Set<String> documented = new LinkedHashSet<>();
        List<String> unknown = new ArrayList<>();
        for (List<String> words : invocations(program, markdown)) {
            String path = resolve(words, paths);
            if (path == null) {
                unknown.add(program + " " + String.join(" ", words));
            } else {
                documented.add(path);
            }
        }
        List<String> missing = new ArrayList<>();
        for (String path : listed) {
            if (!documented.contains(path)) {
                missing.add(path);
            }
        }
        return new Mismatch(unknown, missing);
    }

    @Nested
    @DisplayName("compare 테스트")
    class CompareTest {

        @Test
        @DisplayName("인자와 옵션은 건너뛰고 가장 긴 경로로 풀며, 없는 명령과 문서에 없는 명령을 알린다")
        void compare_mixedDocument_reportsUnknownAndMissing() {
            // Given
            String markdown = """
                    | `./kasl build backend --rerun-tests` | 백엔드 |
                    | `./kasl pull images browsers` | 이미지 |
                    | `./kasl new feature <이름> --type post\\|page` | 기능 |
                    | `./kasl help`, `./kasl --list` | 목록 |
                    | `./kasl test ui` | 그룹만 |
                    | `./kasl make site` | 없는 명령 |
                    `./kasl <동사> [인자…]`는 사용법의 모양이다
                    `./kasl-repo build`, `kasl-cmd demo list-commands`는 다른 프로그램이다
                    """;
            List<String> listed = List.of("build", "build backend", "pull images", "new feature", "test ui core",
                    "check all");

            // When
            Mismatch mismatch = compare("./kasl", markdown, listed);

            // Then
            assertThat(mismatch.unknown()).containsExactly("./kasl test ui", "./kasl make site");
            assertThat(mismatch.missing()).containsExactly("build", "test ui core", "check all");
        }
    }

    @Nested
    @DisplayName("repository 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("docs/dev-setup/commands.md는 ./kasl-repo --list의 명령을 빠짐없이 싣고 없는 명령을 적지 않는다")
        void repository_devSetupCheatSheet_matchesRepoList() throws IOException {
            // Given
            List<Command> commands = new ArrayList<>(KaslDevtools.commands());
            commands.addAll(RepoCommands.all());
            List<String> listed = listedPaths("./kasl-repo", commands, Workspace.Kind.KASL);
            String markdown = Files.readString(repoRoot().resolve("docs/dev-setup/commands.md"));

            // When
            Mismatch mismatch = compare("./kasl-repo", markdown, listed);

            // Then
            assertThat(listed).as("--list가 비어 있으면 이 테스트가 아무것도 확인하지 않습니다")
                    .contains("build backend", "check all");
            assertThat(mismatch.unknown()).as("치트 시트에 적은, ./kasl-repo --list에 없는 명령")
                    .isEmpty();
            assertThat(mismatch.missing()).as("./kasl-repo --list에 있지만 치트 시트에 없는 명령")
                    .isEmpty();
        }

        @Test
        @DisplayName("docs/site-guide/commands.md는 권장 인프라 사이트의 ./kasl --list의 명령을 빠짐없이 싣고 없는 명령을 적지 않는다")
        void repository_siteCheatSheet_matchesSiteList() throws IOException {
            // Given: 사이트의 실행 스크립트처럼 클래스패스의 제공자만 쓴다. 권장 인프라의 명령(ops …)도 들어 있다
            List<String> listed = listedPaths("./kasl", KaslDevtools.commands(), Workspace.Kind.SITE);
            String markdown = Files.readString(repoRoot().resolve("docs/site-guide/commands.md"));

            // When
            Mismatch mismatch = compare("./kasl", markdown, listed);

            // Then
            assertThat(listed).as("--list가 비어 있거나 권장 인프라의 명령이 빠지면 이 테스트가 빠진 명령을 확인하지 못합니다")
                    .contains("build", "ops deploy");
            assertThat(mismatch.unknown()).as("치트 시트에 적은, 사이트의 ./kasl --list에 없는 명령")
                    .isEmpty();
            assertThat(mismatch.missing()).as("사이트의 ./kasl --list에 있지만 치트 시트에 없는 명령")
                    .isEmpty();
        }
    }
}
