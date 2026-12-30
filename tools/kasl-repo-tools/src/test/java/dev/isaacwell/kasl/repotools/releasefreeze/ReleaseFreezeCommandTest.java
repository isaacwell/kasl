package dev.isaacwell.kasl.repotools.releasefreeze;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

class ReleaseFreezeCommandTest {

    private static final String MIGRATIONS = "scripts/migrations-released.txt";
    private static final String SKELETON = "scripts/skeleton-released.txt";
    private static final String PUBLIC_API = "scripts/public-api-released.txt";
    private static final String BASELINE = "scripts/upgrade/baselines/0.1.0.sql";

    /** OS 확인 조건을 통과하는 가짜. */
    private static final ReleaseFreezeCommand.Gate PASS = root -> List.of();

    /** 법령 확인 조건을 통과하는 가짜. */
    private static final ReleaseFreezeCommand.Laws LAWS_PASS = (root, version) -> List.of();

    /** 버전 글 조건을 통과하는 가짜. */
    private static final ReleaseFreezeCommand.Texts TEXTS_PASS = (root, version) -> List.of();

    private static Context createContext(Path root, ByteArrayOutputStream err) {
        PrintStream out = new PrintStream(OutputStream.nullOutputStream(), true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out,
                new PrintStream(err, true, StandardCharsets.UTF_8), new Cleanups());
    }

    private static Path createRoot(Path root) throws IOException {
        Files.createDirectories(root.resolve("scripts/upgrade/baselines"));
        Files.writeString(root.resolve(MIGRATIONS), "# 옛 목록\n", StandardCharsets.UTF_8);
        Files.writeString(root.resolve(SKELETON), "# 옛 지문\n", StandardCharsets.UTF_8);
        Files.writeString(root.resolve(PUBLIC_API), "# 옛 API\n", StandardCharsets.UTF_8);
        return root;
    }

    /** 단계마다 부른 차례를 적고 파일을 쓰는 가짜. {@code failAt}의 단계에서 실패한다. */
    private static ReleaseFreezeCommand.Steps createSteps(List<String> calls, String failAt) {
        return new ReleaseFreezeCommand.Steps() {

            @Override
            public int schemaSql(Context context, String version) throws IOException {
                calls.add("schema-sql " + version);
                if (failAt.equals("schema-sql")) {
                    return Exit.FAIL;
                }
                Files.writeString(context.root()
                        .resolve(MIGRATIONS), "# 새 목록\n", StandardCharsets.UTF_8);
                return Exit.OK;
            }

            @Override
            public void baseline(Context context, String version) throws IOException {
                calls.add("baseline " + version);
                Files.writeString(context.root()
                        .resolve(BASELINE), "-- 덤프\n", StandardCharsets.UTF_8);
                if (failAt.equals("baseline")) {
                    throw DevToolException.fail("기준선 실패");
                }
            }

            @Override
            public int skeleton(Context context, String version) throws IOException {
                calls.add("skeleton " + version);
                Files.writeString(context.root()
                        .resolve(SKELETON), "# 새 지문\n", StandardCharsets.UTF_8);
                return failAt.equals("skeleton") ? Exit.FAIL : Exit.OK;
            }

            @Override
            public int publicApi(Context context, String version) throws IOException {
                calls.add("public-api " + version);
                Files.writeString(context.root()
                        .resolve(PUBLIC_API), "# 새 API\n", StandardCharsets.UTF_8);
                return failAt.equals("public-api") ? Exit.FAIL : Exit.OK;
            }
        };
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("스키마 변경 파일 고정 → 기준선 → 템플릿 지문 → 사이트용 API 목록의 차례로 돌고 넷을 모두 남긴다")
        void run_allStepsPass_keepsAllFiles(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            List<String> calls = new ArrayList<>();

            // When
            int code = new ReleaseFreezeCommand(createSteps(calls, ""), PASS, LAWS_PASS, TEXTS_PASS)
                    .run(createContext(root,
                            new ByteArrayOutputStream()), List.of("0.1.0"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(calls).containsExactly("schema-sql 0.1.0", "baseline 0.1.0", "skeleton 0.1.0",
                    "public-api 0.1.0");
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 새 목록\n");
            assertThat(Files.readString(root.resolve(SKELETON))).isEqualTo("# 새 지문\n");
            assertThat(Files.readString(root.resolve(PUBLIC_API))).isEqualTo("# 새 API\n");
            assertThat(root.resolve(BASELINE)).exists();
        }

        @Test
        @DisplayName("스키마 변경 SQL 검사가 실패하면 기준선과 지문을 만들지 않고 1로 끝난다")
        void run_schemaSqlFails_stopsBeforeBaseline(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            List<String> calls = new ArrayList<>();

            // When
            int code = new ReleaseFreezeCommand(createSteps(calls, "schema-sql"), PASS, LAWS_PASS, TEXTS_PASS)
                    .run(createContext(root,
                            new ByteArrayOutputStream()), List.of("0.1.0"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).containsExactly("schema-sql 0.1.0");
            assertThat(root.resolve(BASELINE)).doesNotExist();
        }

        @Test
        @DisplayName("기준선을 만들다 실패하면 고정한 스키마 변경 파일 목록을 되돌리고 반쯤 만든 기준선을 지운다")
        void run_baselineFails_restoresMigrationsAndDeletesBaseline(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(new ArrayList<>(), "baseline"), PASS,
                    LAWS_PASS, TEXTS_PASS);

            // When, Then
            assertThatThrownBy(() -> command.run(createContext(root, err), List.of("0.1.0")))
                    .isInstanceOf(DevToolException.class);
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 옛 목록\n");
            assertThat(root.resolve(BASELINE)).doesNotExist();
            assertThat(err.toString(StandardCharsets.UTF_8))
                    .contains("실패해 쓴 것을 되돌렸습니다: migrations-released.txt, 0.1.0.sql(지움)");
        }

        @Test
        @DisplayName("템플릿 지문을 적지 못하면 셋을 모두 되돌린다")
        void run_skeletonFails_restoresAll(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);

            // When
            int code = new ReleaseFreezeCommand(createSteps(new ArrayList<>(), "skeleton"), PASS, LAWS_PASS, TEXTS_PASS)
                    .run(createContext(root,
                            new ByteArrayOutputStream()), List.of("0.1.0"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 옛 목록\n");
            assertThat(Files.readString(root.resolve(SKELETON))).isEqualTo("# 옛 지문\n");
            assertThat(root.resolve(BASELINE)).doesNotExist();
        }

        @Test
        @DisplayName("사이트용 API 목록을 고정하지 못하면 넷을 모두 되돌린다")
        void run_publicApiFails_restoresAll(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = new ReleaseFreezeCommand(createSteps(new ArrayList<>(), "public-api"), PASS, LAWS_PASS,
                    TEXTS_PASS)
                    .run(createContext(root, err), List.of("0.1.0"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 옛 목록\n");
            assertThat(Files.readString(root.resolve(SKELETON))).isEqualTo("# 옛 지문\n");
            assertThat(Files.readString(root.resolve(PUBLIC_API))).isEqualTo("# 옛 API\n");
            assertThat(root.resolve(BASELINE)).doesNotExist();
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("사이트용 API 목록을 고정하지 못했습니다");
        }

        @Test
        @DisplayName("기준선을 만드는 중에 중단되면(정리 목록이 돈다) 고정한 목록을 되돌리고 기준선과 임시 파일을 지운다")
        void run_interruptedDuringBaseline_cleanupRestores(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            Context context = createContext(root, new ByteArrayOutputStream());
            ReleaseFreezeCommand.Steps steps = createSteps(new ArrayList<>(), "");
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(new ReleaseFreezeCommand.Steps() {

                @Override
                public int schemaSql(Context context, String version) throws Exception {
                    return steps.schemaSql(context, version);
                }

                @Override
                public void baseline(Context context, String version) throws IOException {
                    Files.writeString(context.root()
                            .resolve(BASELINE + ".tmp"), "-- 반쯤\n", StandardCharsets.UTF_8);
                    // Ctrl+C를 받은 것처럼 정리 목록을 돌린다
                    context.cleanups()
                            .runAll();
                    throw DevToolException.fail("중단");
                }

                @Override
                public int skeleton(Context context, String version) throws Exception {
                    return steps.skeleton(context, version);
                }

                @Override
                public int publicApi(Context context, String version) throws Exception {
                    return steps.publicApi(context, version);
                }
            }, PASS, LAWS_PASS, TEXTS_PASS);

            // When, Then
            assertThatThrownBy(() -> command.run(context, List.of("0.1.0"))).isInstanceOf(DevToolException.class);
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 옛 목록\n");
            assertThat(root.resolve(BASELINE + ".tmp")).doesNotExist();
        }

        @Test
        @DisplayName("끝까지 가면 되돌리기를 정리 목록에서 지운다(뒤에 정리 목록이 돌아도 고정한 것이 남는다)")
        void run_success_unregistersRollback(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            Context context = createContext(root, new ByteArrayOutputStream());

            // When
            new ReleaseFreezeCommand(createSteps(new ArrayList<>(), ""), PASS, LAWS_PASS, TEXTS_PASS).run(context,
                    List.of("0.1.0"));
            context.cleanups()
                    .runAll();

            // Then
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 새 목록\n");
            assertThat(root.resolve(BASELINE)).exists();
        }

        @Test
        @DisplayName("기준선이 이미 있는 버전이면 아무 단계도 돌리지 않고 멈춘다")
        void run_baselineExists_runsNothing(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            Files.writeString(root.resolve(BASELINE), "-- 릴리스된 기준선\n", StandardCharsets.UTF_8);
            List<String> calls = new ArrayList<>();
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(calls, ""), PASS, LAWS_PASS,
                    TEXTS_PASS);

            // When, Then
            assertThatThrownBy(() -> command.run(createContext(root, new ByteArrayOutputStream()), List.of("0.1.0")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("이미 고정한 버전입니다");
            assertThat(calls).isEmpty();
            assertThat(Files.readString(root.resolve(BASELINE))).isEqualTo("-- 릴리스된 기준선\n");
        }

        @Test
        @DisplayName("버전이 없거나 형식이 다르면 사용법 오류(2)로 끝난다")
        void run_badVersion_usageError(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(new ArrayList<>(), ""), PASS,
                    LAWS_PASS, TEXTS_PASS);

            // When, Then
            for (List<String> args : List.of(List.<String>of(), List.of("v0.1.0"), List.of("0.1"), List.of("0.1.0.1"),
                    List.of("0.1.0", "0.2.0"))) {
                assertThatThrownBy(() -> command.run(createContext(root, new ByteArrayOutputStream()), args))
                        .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                                Exit.USAGE));
            }
        }
        @Test
        @DisplayName("마이너 릴리스는 OS 확인 조건이 걸리면 아무 단계도 돌리지 않고 1로 끝나며 이유를 알린다")
        void run_minorWithGateProblems_stopsBeforeSteps(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            List<String> calls = new ArrayList<>();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(calls, ""),
                    gateRoot -> List.of("macOS의 OS 확인 기록이 없습니다."), LAWS_PASS, TEXTS_PASS);

            // When
            int code = command.run(createContext(root, err), List.of("0.2.0"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).isEmpty();
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("  - macOS의 OS 확인 기록이 없습니다.");
        }

        @Test
        @DisplayName("패치 릴리스는 OS 확인 조건을 보지 않고 고정한다")
        void run_patchRelease_skipsGate(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            List<String> calls = new ArrayList<>();
            List<Path> gateCalls = new ArrayList<>();
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(calls, ""), gateRoot -> {
                gateCalls.add(gateRoot);
                return List.of("걸려야 하지 않는다");
            }, LAWS_PASS, TEXTS_PASS);

            // When
            int code = command.run(createContext(root, new ByteArrayOutputStream()), List.of("0.1.1"));

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(gateCalls).isEmpty();
            assertThat(calls).containsExactly("schema-sql 0.1.1", "baseline 0.1.1", "skeleton 0.1.1",
                    "public-api 0.1.1");
        }

        @Test
        @DisplayName("법령 확인 조건이 걸리면 패치 릴리스도 아무 단계도 돌리지 않고 아무것도 쓰지 않으며 이유를 알린다")
        void run_lawProblems_stopsBeforeSteps(@TempDir Path dir) throws Exception {
            for (String version : List.of("0.2.0", "0.1.1")) {
                // Given
                Path root = createRoot(dir);
                List<String> calls = new ArrayList<>();
                ByteArrayOutputStream err = new ByteArrayOutputStream();
                ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(calls, ""), PASS,
                        (lawRoot, lawVersion) -> List.of(lawVersion + " 법령 반영이 없습니다."), TEXTS_PASS);

                // When
                int code = command.run(createContext(root, err), List.of(version));

                // Then
                assertThat(code).isEqualTo(Exit.FAIL);
                assertThat(calls).isEmpty();
                assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 옛 목록\n");
                assertThat(err.toString(StandardCharsets.UTF_8)).contains("  - " + version + " 법령 반영이 없습니다.");
            }
        }

        @Test
        @DisplayName("지금 버전을 적은 글이 릴리스할 버전과 다르면 아무 단계도 돌리지 않고 이유를 알린다")
        void run_textProblems_stopsBeforeSteps(@TempDir Path dir) throws Exception {
            // Given
            Path root = createRoot(dir);
            List<String> calls = new ArrayList<>();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            ReleaseFreezeCommand command = new ReleaseFreezeCommand(createSteps(calls, ""), PASS, LAWS_PASS,
                    (textRoot, textVersion) -> List.of("README.md: 적힌 버전 0.1.0, 릴리스할 버전 " + textVersion));

            // When
            int code = command.run(createContext(root, err), List.of("0.2.0"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(calls).isEmpty();
            assertThat(Files.readString(root.resolve(MIGRATIONS))).isEqualTo("# 옛 목록\n");
            assertThat(err.toString(StandardCharsets.UTF_8))
                    .contains("  - README.md: 적힌 버전 0.1.0, 릴리스할 버전 0.2.0");
        }
    }
}
