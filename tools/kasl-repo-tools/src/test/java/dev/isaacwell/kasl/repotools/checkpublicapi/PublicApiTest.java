package dev.isaacwell.kasl.repotools.checkpublicapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** 비교, 고정, 두 명령. 일부러 깨뜨린 변경에 검사가 실패하는지 본다. */
class PublicApiTest {

    private static final Lists EMPTY = new Lists(List.of(), List.of(), List.of());

    @TempDir
    private Path dir;

    private static Lists java(String... lines) {
        return new Lists(List.of(lines), List.of(), List.of());
    }

    private static Lists frontend(String... lines) {
        return new Lists(List.of(), List.of(lines), List.of());
    }

    private static Lists settings(String... lines) {
        return new Lists(List.of(), List.of(), List.of(lines));
    }

    private void writeNotes(String version, String text) throws IOException {
        Files.writeString(dir.resolve(version + ".txt"), text, StandardCharsets.UTF_8);
    }

    private PublicApi.Result compare(String from, Lists before, String to, Lists after) throws IOException {
        return PublicApi.compare(new PublicApi.Released(from, before), after, to, dir);
    }

    private static String text(PublicApi.Result result) {
        return String.join("\n", result.lines());
    }

    /** 깨지는 변경의 이름. 없으면 빈 목록. */
    private static List<String> breaks(Lists before, Lists after) {
        return Breaks.find(before, after)
                .stream()
                .map(Breaks.Break::name)
                .toList();
    }

    @Nested
    @DisplayName("compare 테스트")
    class CompareTest {

        private final Lists before = java("m p.Tool class", "m p.Tool#run(int):void");
        private final Lists after = java("m p.Tool class", "m p.Tool#run(long):void");

        @Test
        @DisplayName("릴리스한 버전이 없으면 줄 수를 보이고 건너뛴다")
        void compare_noRelease_isSkipped() throws IOException {
            // When
            PublicApi.Result result = PublicApi.compare(null, before, "0.1.0", dir);

            // Then
            assertThat(result.ok()).isTrue();
            assertThat(result.skipped()).isTrue();
            assertThat(text(result)).contains("Java 2줄, 프론트 0줄, 설정 0줄");
        }

        @Test
        @DisplayName("직전 릴리스와 같으면 버전이 그대로여도 통과한다")
        void compare_same_passes() throws IOException {
            // When, Then
            assertThat(compare("0.1.0", before, "0.1.0", before)).satisfies(result -> {
                assertThat(result.ok()).isTrue();
                assertThat(result.skipped()).isFalse();
            });
        }

        @Test
        @DisplayName("달라졌는데 버전이 릴리스한 버전 그대로면 더하기만 했어도 실패한다")
        void compare_changedWithSameVersion_fails() throws IOException {
            // When
            PublicApi.Result result = compare("0.1.0", EMPTY, "0.1.0", before);

            // Then
            assertThat(result.ok()).isFalse();
            assertThat(text(result)).contains("버전 번호를 높이세요");
        }

        @Test
        @DisplayName("더해지기만 했으면 안내 없이 통과한다")
        void compare_onlyAdded_passes() throws IOException {
            // When, Then
            assertThat(compare("0.1.0", EMPTY, "0.2.0", before).ok()).isTrue();
        }

        @Test
        @DisplayName("시그니처가 바뀌었는데 이 버전의 안내가 없으면 이름을 알리고 실패한다")
        void compare_breakWithoutNotes_fails() throws IOException {
            // Given: 다른 버전의 안내는 세지 않는다
            writeNotes("0.1.0", "== required 고칠 것\nTool.run\n");

            // When
            PublicApi.Result result = compare("0.1.0", before, "0.2.0", after);

            // Then
            assertThat(result.ok()).isFalse();
            assertThat(text(result)).contains("없어진 멤버: m p.Tool#run(int):void", "0.2.0.txt", "\n  - Tool.run\n");
        }

        @Test
        @DisplayName("안내가 있어도 그 이름이 없거나 주석과 검사 줄에만 있으면 실패한다")
        void compare_notesWithoutName_fails() throws IOException {
            // Given
            writeNotes("0.2.0",
                    "# Tool.run\n== required 고칠 것\nTool.runAll과 MyTool.run을 바꾼다\n? not-contains a.java \"Tool.run\"\n");

            // When
            PublicApi.Result result = compare("0.1.0", before, "0.2.0", after);

            // Then
            assertThat(result.ok()).isFalse();
            assertThat(text(result)).contains("에 다음 이름이 없습니다", "\n  - Tool.run\n");
        }

        @Test
        @DisplayName("안내의 제목이나 본문에 멤버나 타입의 이름이 있으면 통과한다")
        void compare_notesWithName_passes() throws IOException {
            for (String note : List.of("Tool.run(long)으로 바꾼다", "p.Tool#run을 바꾼다", "Tool의 메서드를 바꾼다")) {
                // Given
                writeNotes("0.2.0", "== required " + note + "\n본문\n");

                // When, Then
                assertThat(compare("0.1.0", before, "0.2.0", after).ok()).as(note)
                        .isTrue();
            }
        }

        @Test
        @DisplayName("한 멤버만 적은 안내로 같은 타입의 다른 멤버까지 통과하지 않는다")
        void compare_otherMemberInNotes_doesNotCount() throws IOException {
            // Given
            writeNotes("0.2.0", "== required Tool.stop을 없앴다\n본문\n");

            // When, Then
            assertThat(compare("0.1.0", before, "0.2.0", after).ok()).isFalse();
        }

        @Test
        @DisplayName("1.0.0부터는 직전 릴리스에서 @Deprecated가 아니었으면 안내가 있어도 실패하고, @Deprecated였으면 통과한다")
        void compare_afterOne_needsDeprecation() throws IOException {
            // Given
            writeNotes("1.1.0", "== required Tool.run을 없앴다\n본문\n");
            Lists marked = java("m p.Tool class", "m p.Tool#run(int):void @Deprecated");
            Lists markedType = java("m p.Tool class @Deprecated", "m p.Tool#run(int):void");

            // When, Then
            PublicApi.Result result = compare("1.0.0", before, "1.1.0", after);
            assertThat(result.ok()).isFalse();
            assertThat(text(result)).contains("@Deprecated가 아니었던 API입니다", "  - Tool.run");
            assertThat(compare("1.0.0", marked, "1.1.0", after).ok()).isTrue();
            assertThat(compare("1.0.0", markedType, "1.1.0", after).ok()).isTrue();
        }

        @Test
        @DisplayName("0.x와 메이저 버전이 오를 때는 @Deprecated를 요구하지 않는다")
        void compare_beforeOneOrMajor_needsNotesOnly() throws IOException {
            for (List<String> versions : List.of(List.of("0.1.0", "0.2.0"), List.of("0.9.0", "1.0.0"), List.of("1.4.0",
                    "2.0.0"))) {
                // Given
                writeNotes(versions.get(1), "== required Tool.run을 없앴다\n본문\n");

                // When, Then
                assertThat(compare(versions.get(0), before, versions.get(1), after).ok()).as("%s", versions)
                        .isTrue();
            }
        }
    }

    @Nested
    @DisplayName("깨지는 변경 추리기 테스트")
    class BreaksTest {

        /** 견본 소스 둘을 컴파일해 비교한다. */
        private List<String> compiled(String before, String after) throws IOException {
            return breaks(java(CompiledSources.lines(dir, before)
                    .toArray(String[]::new)), java(
                            CompiledSources.lines(dir, after)
                                    .toArray(String[]::new)));
        }

        @Test
        @DisplayName("빠진 타입은 멤버와 안의 타입까지 하나로 알린다")
        void find_removedType_isOneBreak() throws IOException {
            // When, Then
            assertThat(compiled("package p.a; public class Gone { public void run() {} public static class In {} }",
                    "package p.a; public class Other {}")).containsExactly("Gone");
            assertThat(compiled("package p.a; public class Kept { public static class In {} }",
                    "package p.a; public class Kept {}")).containsExactly("Kept.In");
        }

        @Test
        @DisplayName("internal로 옮기거나 @ModuleApi를 붙인 타입도 빠진 타입이다")
        void find_hiddenType_isBreak() throws IOException {
            // When, Then
            assertThat(compiled("package p.a; public interface Port {}",
                    "package p.a.internal; public interface Port {}")).containsExactly("Port");
            assertThat(compiled("package p.a; public interface Port {}",
                    "package p.a; @dev.isaacwell.kasl.core.ModuleApi public interface Port {}"))
                    .containsExactly("Port");
        }

        @Test
        @DisplayName("반환 타입, 인자, 이름, static, 접근 수준, 생성자, record 구성 요소가 바뀌면 깨진 것이다")
        void find_changedSignature_isBreak() throws IOException {
            // Given
            String before = "package p.a; public class Tool { public Tool() {} public int run(int n) { return n; } }";

            // When, Then
            for (String member : List.of("public long run(int n)", "public int run(long n)", "public int go(int n)",
                    "public static int run(int n)", "protected int run(int n)", "public final int run(int n)")) {
                assertThat(compiled(before, "package p.a; public class Tool { public Tool() {} " + member
                        + " { return 1; } }")).as(member)
                        .containsExactly("Tool.run");
            }
            assertThat(compiled(before,
                    "package p.a; public class Tool { public Tool(int n) {} public int run(int n) { return n; } }"))
                    .containsExactly("Tool");
            assertThat(compiled("package p.a; public record Point(int x) {}",
                    "package p.a; public record Point(int x, int y) {}")).containsExactly("Point");
        }

        @Test
        @DisplayName("타입에 제한이 붙거나 상위 타입이 빠지거나 다른 모듈로 옮기면 깨진 것이고, 제한을 떼는 것은 아니다")
        void find_changedDeclaration_isBreak() throws IOException {
            // Given
            String open = "package p.a; public class Tool implements Runnable { public void run() {} }";

            // When, Then
            assertThat(
                    compiled(open, "package p.a; public final class Tool implements Runnable { public void run() {} }"))
                    .containsExactly("Tool");
            assertThat(compiled(open, "package p.a; public class Tool { public void run() {} }"))
                    .containsExactly("Tool");
            assertThat(breaks(java("m p.Tool class"), java("n p.Tool class"))).containsExactly("Tool");
            assertThat(compiled("package p.a; public final class Tool {}", "package p.a; public class Tool {}"))
                    .isEmpty();
        }

        @Test
        @DisplayName("구현할 수 있는 타입에 추상 메서드나 상위 타입이 더해지면 깨진 것이고, 기본 구현이 있거나 sealed면 아니다")
        void find_addedAbstractMethod_isBreak() throws IOException {
            // Given
            String before = "package p.a; public interface Port { void open(); }";

            // When, Then
            assertThat(compiled(before, "package p.a; public interface Port { void open(); void close(); }"))
                    .containsExactly("Port.close");
            assertThat(compiled(before, "package p.a; public interface Port extends Runnable { void open(); }"))
                    .containsExactly("Port");
            assertThat(compiled(before, "package p.a; public interface Port { void open(); default void close() {} }"))
                    .isEmpty();
            assertThat(compiled(
                    "package p.a; public sealed interface Port { void open(); record A() implements Port { public void open() {} } }",
                    "package p.a; public sealed interface Port { void open(); void close(); record A() implements Port { public void open() {} public void close() {} } }"))
                    .isEmpty();
        }

        @Test
        @DisplayName("추상 메서드에 기본 구현을 주거나, @Deprecated를 붙이거나, 멤버를 목록의 상위 타입으로 올린 것은 깨진 것이 아니다")
        void find_compatibleChange_isNotBreak() throws IOException {
            // When, Then
            assertThat(compiled("package p.a; public interface Port { void open(); }",
                    "package p.a; public interface Port { @Deprecated default void open() {} }")).isEmpty();
            assertThat(breaks(java("m p.Base class", "m p.Tool class extends:p.Base", "m p.Tool#run():void"), java(
                    "m p.Base class", "m p.Base#run():void", "m p.Tool class extends:p.Base"))).isEmpty();
        }

        @Test
        @DisplayName("사라진 export, 값에서 타입으로 바뀐 export, 사라진 진입점·파일·명령을 찾는다")
        void find_frontend_removedNames() {
            // Given
            Lists before = frontend("@k/a ./site entry", "@k/a ./site type Props", "@k/a ./site value Body",
                    "@k/a ./site value Old @Deprecated", "@k/a ./old entry", "@k/a ./old value Lost",
                    "@k/a ./styles/a.css file", "@k/a bin k-check", "@k/a swizzle layout a.tsx");

            // When, Then
            assertThat(breaks(before, frontend("@k/a ./site entry", "@k/a ./site type Body",
                    "@k/a ./site type Props @Deprecated", "@k/a ./site value New"))).containsExactly(
                            "@k/a/site의 Body", "@k/a/site의 Old", "@k/a/old", "@k/a/styles/a.css", "k-check",
                            "swizzle layout");
        }

        @Test
        @DisplayName("프론트의 안내는 export 이름과 진입점이 한 항목에 함께 있어야 한다")
        void compare_frontendNotes_needNameAndEntry() throws IOException {
            // Given
            Lists before = frontend("@k/a ./site entry", "@k/a ./site value Body");
            Lists after = frontend("@k/a ./site entry");

            // When, Then
            for (Map.Entry<String, Boolean> note : Map.of("@k/a/site의 Body를 뺐다", true, "./site에서 Body를 뺐다", true,
                    "Body를 뺐다", false, "@k/a/site-ui의 Body를 뺐다", false, "@k/a/site/admin의 Body를 뺐다", false)
                    .entrySet()) {
                writeNotes("0.2.0", "== required " + note.getKey() + "\n본문\n== advice @k/a/site를 본다\n본문\n");
                assertThat(compare("0.1.0", before, "0.2.0", after).ok()).as(note.getKey())
                        .isEqualTo(note.getValue());
            }
        }

        @Test
        @DisplayName("이름이나 타입이 바뀐 설정을 찾고, 모듈만 옮긴 설정은 깨진 것이 아니다. 안내에는 그 이름이 있어야 한다")
        void find_settings_changedNames() throws IOException {
            // Given
            Lists before = settings("m kasl.a.name java.lang.String", "m kasl.a.size java.lang.Integer",
                    "m kasl.b java.util.Map<java.lang.String,java.lang.String>");
            Lists after = settings("m kasl.a.names java.lang.String", "m kasl.a.size java.time.Duration",
                    "n kasl.b java.util.Map<java.lang.String,java.lang.String>");

            // When, Then
            assertThat(breaks(before, after)).containsExactly("kasl.a.name", "kasl.a.size");
            writeNotes("0.2.0", "== required 설정\nkasl.a.names와 kasl.a.size\n");
            assertThat(text(compare("0.1.0", before, "0.2.0", after))).contains("\n  - kasl.a.name\n")
                    .doesNotContain("\n  - kasl.a.size\n");
        }
    }

    @Nested
    @DisplayName("설정 목록 테스트")
    class SettingsTest {

        @Test
        @DisplayName("kasl.* 설정만 적고 KASL 타입은 패키지를 뗀다. 설명 파일이 없는 모듈은 건너뛴다")
        void lines_readsMetadata() throws IOException {
            // Given
            Path file = Files.writeString(dir.resolve("metadata.json"),
                    """
                            {"properties": [
                              {"name": "kasl.b", "type": "java.util.Map<java.lang.String,dev.isaacwell.kasl.a.internal.Props$Item>"},
                              {"name": "kasl.a", "type": "java.lang.String", "deprecated": true, "deprecation": {}},
                              {"name": "spring.x", "type": "java.lang.String"}
                            ]}
                            """,
                    StandardCharsets.UTF_8);

            // When, Then
            assertThat(PublicApiSettings.lines(Map.of("m", file, "n", dir.resolve("none.json")))).containsExactly(
                    "m kasl.a java.lang.String @Deprecated", "m kasl.b java.util.Map<java.lang.String,Props.Item>");
        }
    }

    @Nested
    @DisplayName("명령과 고정 테스트")
    class CommandsTest {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        private Context context() {
            PrintStream print = new PrintStream(out, true, StandardCharsets.UTF_8);
            return new Context(new Workspace(dir, Workspace.Kind.KASL), dir, Map.of(), print, print, new Cleanups());
        }

        private String printed() {
            return out.toString(StandardCharsets.UTF_8);
        }

        /** 모듈 하나와 BOM이 있는 저장소. */
        private void createRepo(String version) throws IOException {
            for (String module : List.of("kasl-core", "kasl-bom")) {
                Files.createDirectories(dir.resolve("backend")
                        .resolve(module));
                Files.writeString(dir.resolve("backend")
                        .resolve(module)
                        .resolve("build.gradle.kts"), "", StandardCharsets.UTF_8);
            }
            Files.createDirectories(dir.resolve("frontend/node_modules"));
            Files.createDirectories(dir.resolve("scripts"));
            Files.createDirectories(dir.resolve(PublicApi.NOTES));
            Files.writeString(dir.resolve(PublicApi.RELEASED), "# 머리 주석\n", StandardCharsets.UTF_8);
            setVersion(version);
        }

        private void setVersion(String version) throws IOException {
            Files.writeString(dir.resolve("gradle.properties"), "version=" + version + "\n", StandardCharsets.UTF_8);
        }

        /** Gradle 대신 {@code source}를 컴파일하고 프론트 스크립트 대신 {@code exports}를 쓰는 가짜. */
        private PublicApiFiles.Steps steps(String source, String exports) {
            return (command, where) -> {
                try {
                    if (command.getFirst()
                            .equals("node")) {
                        Files.writeString(Path.of(command.getLast()), "# 머리\n" + exports, StandardCharsets.UTF_8);
                    } else {
                        assertThat(command).endsWith("--quiet", ":kasl-core:classes");
                        Path build = dir.resolve("backend/kasl-core/build");
                        deleteClasses(build.resolve("classes/java/main"));
                        CompiledSources.compile(build.resolve("src"), build.resolve("classes/java/main"), source);
                    }
                    return Exit.OK;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            };
        }

        private void deleteClasses(Path classes) throws IOException {
            if (Files.isDirectory(classes)) {
                // repo-walk-allowed: 테스트의 임시 폴더
                try (Stream<Path> files = Files.walk(classes)) {
                    for (Path file : files.filter(Files::isRegularFile)
                            .toList()) {
                        Files.delete(file);
                    }
                }
            }
        }

        private int update(PublicApiFiles.Steps steps) throws IOException {
            return new UpdatePublicApiCommand(steps).run(context(), List.of());
        }

        private int check() throws IOException {
            return new CheckPublicApiCommand().run(context(), List.of());
        }

        private static final String V1 = "package p.a; public class Tool { public void run() {} }";
        private static final String V2 = "package p.a; public class Tool { public void go() {} }";
        private static final String EXPORTS = "@k/a ./site entry\n";

        @Test
        @DisplayName("목록이 하나도 없으면 빌드의 작업은 만들지 않고 검사는 건너뛴다")
        void check_notStarted_isSkipped() throws IOException {
            // Given
            createRepo("0.1.0");

            // When
            PublicApiFiles.main(new String[]{dir.toString()});
            int code = check();

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(dir.resolve(PublicApiFiles.DIR)).doesNotExist();
            assertThat(printed()).contains("SKIPPED: 사이트용 API 목록의 비교: 목록을 아직 만들지 않았습니다");
        }

        @Test
        @DisplayName("처음 만든 뒤 첫 릴리스 전에는 비교를 건너뛰고, 빌드의 작업이 지워진 목록을 다시 만든다")
        void check_startedBeforeRelease_isSkippedAndBuildRewrites() throws IOException {
            // Given
            createRepo("0.1.0");
            assertThat(update(steps(V1, EXPORTS))).isEqualTo(Exit.OK);
            Path java = dir.resolve("scripts/public-api/java.txt");
            String text = Files.readString(java);

            // When, Then
            assertThat(check()).isEqualTo(Exit.OK);
            assertThat(printed()).contains("SKIPPED: 사이트용 API 목록의 비교: 릴리스한 버전이 없습니다");
            Files.delete(java);
            assertThat(check()).isEqualTo(Exit.FAIL);
            PublicApiFiles.main(new String[]{dir.toString()});
            assertThat(Files.readString(java)).isEqualTo(text)
                    .contains("kasl-core p.a.Tool#run():void");
        }

        @Test
        @DisplayName("고정 → 버전 올림 → 깨지는 변경 → 안내의 차례로 돌면 안내를 적은 뒤에만 검사와 다음 고정이 통과한다")
        void freeze_wholeRound_needsNotes() throws IOException {
            // Given
            createRepo("0.1.0");
            update(steps(V1, EXPORTS));

            // When, Then: 첫 고정
            assertThat(PublicApi.freeze(context(), "0.1.0", steps(V1, EXPORTS))).isEqualTo(Exit.OK);
            Path released = dir.resolve(PublicApi.RELEASED);
            String first = Files.readString(released);
            assertThat(first).startsWith("# 머리 주석\nrelease 0.1.0\n== java\n")
                    .contains("\nkasl-core p.a.Tool#run():void\n== frontend\n@k/a ./site entry\n== settings\n");
            assertThat(check()).isEqualTo(Exit.OK);

            // When, Then: 다음 버전에서 메서드의 이름을 바꾼다
            setVersion("0.2.0");
            update(steps(V2, EXPORTS));
            assertThat(check()).isEqualTo(Exit.FAIL);
            assertThat(printed()).contains("  - Tool.run");
            assertThat(PublicApi.freeze(context(), "0.2.0", steps(V2, EXPORTS))).isEqualTo(Exit.FAIL);
            assertThat(Files.readString(released)).isEqualTo(first);

            // When, Then: 안내를 적는다
            Files.writeString(dir.resolve(PublicApi.NOTES)
                    .resolve("0.2.0.txt"), "== required Tool.run을 Tool.go로 바꾼다\n본문\n", StandardCharsets.UTF_8);
            assertThat(check()).isEqualTo(Exit.OK);
            assertThat(PublicApi.freeze(context(), "0.2.0", steps(V2, EXPORTS))).isEqualTo(Exit.OK);
            assertThat(Files.readString(released)).startsWith("# 머리 주석\nrelease 0.2.0\n")
                    .contains("p.a.Tool#go()")
                    .doesNotContain("p.a.Tool#run()");
        }

        @Test
        @DisplayName("고정할 때 목록이 없거나 지금 코드와 다르면 멈추고 아무것도 고치지 않는다")
        void freeze_missingOrStaleLists_fails() throws IOException {
            // Given
            createRepo("0.1.0");

            // When, Then
            assertThat(PublicApi.freeze(context(), "0.1.0", steps(V1, EXPORTS))).isEqualTo(Exit.FAIL);
            assertThat(printed()).contains("사이트용 API 목록이 없습니다", "./kasl-repo update public-api");

            update(steps(V1, EXPORTS));
            String java = Files.readString(dir.resolve("scripts/public-api/java.txt"));
            assertThat(PublicApi.freeze(context(), "0.1.0", steps(V2, EXPORTS))).isEqualTo(Exit.FAIL);
            assertThat(printed()).contains("지금 코드와 다릅니다(scripts/public-api/java.txt)");
            assertThat(Files.readString(dir.resolve("scripts/public-api/java.txt"))).isEqualTo(java);
            assertThat(Files.readString(dir.resolve(PublicApi.RELEASED))).isEqualTo("# 머리 주석\n");
        }

        @Test
        @DisplayName("릴리스한 뒤에는 목록을 모두 지워도 건너뛰지 않고 실패한다")
        void check_listsDeletedAfterRelease_fails() throws IOException {
            // Given
            createRepo("0.1.0");
            update(steps(V1, EXPORTS));
            PublicApi.freeze(context(), "0.1.0", steps(V1, EXPORTS));
            for (String name : PublicApiFiles.NAMES) {
                Files.delete(dir.resolve(PublicApiFiles.DIR)
                        .resolve(name));
            }

            // When, Then
            assertThat(check()).isEqualTo(Exit.FAIL);
            assertThat(printed()).doesNotContain("SKIPPED: 사이트용 API 목록의 비교: 목록을");
        }

        @Test
        @DisplayName("컴파일이 실패하면 그 종료 코드로 끝나고, 인자를 주면 사용법 오류다")
        void run_failures() throws IOException {
            // Given
            createRepo("0.1.0");

            // When, Then
            assertThat(update((command, where) -> 3)).isEqualTo(3);
            assertThatThrownBy(() -> new CheckPublicApiCommand().run(context(), List.of("x")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            Exit.USAGE));
        }

        @Test
        @DisplayName("커밋된 고정 파일은 읽을 수 있고, 저장소의 모듈은 BOM을 뺀 backend/kasl-*다")
        void repository_files_areReadable() throws IOException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();

            // When
            PublicApi.@Nullable Released released = PublicApi.released(root.resolve(PublicApi.RELEASED));

            // Then
            assertThat(root.resolve(PublicApi.RELEASED)).exists();
            if (released != null) {
                assertThat(released.lists()
                        .java()).isNotEmpty();
            }
            assertThat(PublicApiFiles.modules(root)).contains("kasl-core", "kasl-test")
                    .doesNotContain("kasl-bom");
        }
    }
}
