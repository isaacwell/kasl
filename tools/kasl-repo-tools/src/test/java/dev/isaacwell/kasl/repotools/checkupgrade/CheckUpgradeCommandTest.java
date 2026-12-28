package dev.isaacwell.kasl.repotools.checkupgrade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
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
import dev.isaacwell.kasl.repotools.CheckoutId;

/**
 * {@code test upgrade}의 계산: 인자, 기준선 만들기의 앞 조건, 행 수 비교. 행 수를 조회하지 못했거나 값이 수가 아니거나 테이블이 없으면, "없어진 테이블"로 넘기지 않고 실패하는지 본다.
 * 컨테이너를 띄우는 확인은 하지 않는다.
 */
class CheckUpgradeCommandTest {

    private static PrintStream createSink(ByteArrayOutputStream buffer) {
        return new PrintStream(buffer, true, StandardCharsets.UTF_8);
    }

    private static Context createContext(Path root) {
        PrintStream sink = createSink(new ByteArrayOutputStream());
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), sink, sink, new Cleanups());
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("하위 명령을 받지 않는다(run·down·selftest·make-baseline은 사용법 오류)")
        void run_withArgs_usageError(@TempDir Path root) {
            // Given
            CheckUpgradeCommand command = new CheckUpgradeCommand();

            // When, Then
            for (String arg : List.of("run", "down", "selftest", "make-baseline")) {
                assertThatThrownBy(() -> command.run(createContext(root), List.of(arg)))
                        .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                                Exit.USAGE));
            }
        }
    }

    @Nested
    @DisplayName("makeBaseline 테스트")
    class MakeBaselineTest {

        @Test
        @DisplayName("그 버전의 기준선이 이미 있으면 컨테이너를 띄우지 않고 멈추며 파일을 그대로 둔다")
        void makeBaseline_existing_failsWithoutTouching(@TempDir Path root) throws IOException {
            // Given
            Path baseline = CheckUpgradeCommand.baseline(root, "0.1.0");
            Files.createDirectories(root.resolve("scripts/upgrade/baselines"));
            Files.writeString(baseline, "-- 릴리스된 기준선\n", StandardCharsets.UTF_8);

            // When, Then
            assertThatThrownBy(() -> CheckUpgradeCommand.makeBaseline(createContext(root), "0.1.0"))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("릴리스된 기준선은 고치지 마세요");
            assertThat(Files.readString(baseline)).isEqualTo("-- 릴리스된 기준선\n");
        }
    }

    @Nested
    @DisplayName("dbContainer 테스트")
    class DbContainerTest {

        @Test
        @DisplayName("DB 컨테이너는 dev-services가 띄우는 이름(demoupg-<작업 트리 id>-dev-db)이다")
        void dbContainer_root_matchesDevServices(@TempDir Path root) {
            // When
            String db = CheckUpgradeCommand.dbContainer(root);

            // Then
            assertThat(db).isEqualTo("demoupg-" + CheckoutId.of(root) + "-dev-db");
        }
    }

    @Nested
    @DisplayName("rowCounts 테스트")
    class RowCountsTest {

        @Test
        @DisplayName("행 수 조회가 실패하면 빈 값으로 넘어가지 않고 실패(null)를 돌려준다")
        void rowCounts_countQueryFails_returnsNull() {
            // Given
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            List<String> rows = CheckUpgradeCommand.rowCounts(sql -> sql.contains("count(*)") ? null : "kasl.a\nkasl.b",
                    createSink(err));

            // Then
            assertThat(rows).isNull();
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("행 수를 세지 못했습니다: kasl.a");
        }

        @Test
        @DisplayName("수가 아닌 행 수를 받으면 실패한다")
        void rowCounts_notNumber_returnsNull() {
            // When
            List<String> rows = CheckUpgradeCommand.rowCounts(sql -> sql.contains("count(*)") ? "ERROR" : "kasl.a",
                    createSink(new ByteArrayOutputStream()));

            // Then
            assertThat(rows).isNull();
        }

        @Test
        @DisplayName("테이블이 하나도 없으면 실패한다")
        void rowCounts_noTables_returnsNull() {
            // When
            List<String> rows = CheckUpgradeCommand.rowCounts(sql -> "", createSink(new ByteArrayOutputStream()));

            // Then
            assertThat(rows).isNull();
        }

        @Test
        @DisplayName("정상 조회면 테이블마다 '<테이블> <수>'를 돌려준다")
        void rowCounts_normal_returnsLines() {
            // When
            List<String> rows = CheckUpgradeCommand.rowCounts(sql -> sql.contains("count(*)") ? "3" : "kasl.a\nkasl.b",
                    createSink(new ByteArrayOutputStream()));

            // Then
            assertThat(rows).containsExactly("kasl.a 3", "kasl.b 3");
        }
    }

    @Nested
    @DisplayName("appliedMigrations 테스트")
    class AppliedMigrationsTest {

        @Test
        @DisplayName("조회가 실패하면 실패(null)를 돌려준다")
        void appliedMigrations_countQueryFails_returnsNull() {
            // When
            Long applied = CheckUpgradeCommand.appliedMigrations(
                    sql -> sql.contains("count(*)") ? null : "kasl.schema_history",
                    createSink(new ByteArrayOutputStream()));

            // Then
            assertThat(applied).isNull();
        }

        @Test
        @DisplayName("이력 테이블마다 성공한 변경의 수를 더한다")
        void appliedMigrations_twoTables_sumsCounts() {
            // Given
            List<String> queries = new ArrayList<>();

            // When
            Long applied = CheckUpgradeCommand.appliedMigrations(sql -> {
                queries.add(sql);
                return sql.contains("count(*)") ? "4" : "kasl.schema_history\nsite.flyway_schema_history";
            }, createSink(new ByteArrayOutputStream()));

            // Then
            assertThat(applied).isEqualTo(8L);
            assertThat(queries.getFirst()).contains("LIKE 'schema\\_history%'");
        }
    }

    @Nested
    @DisplayName("lostRows 테스트")
    class LostRowsTest {

        @Test
        @DisplayName("행이 줄어든 테이블을 돌려주고, 없어진 테이블과 허용한 테이블은 넘어간다")
        void lostRows_mixed_returnsOnlyUnallowedLoss() {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            List<String> lost = CheckUpgradeCommand.lostRows(List.of("kasl.a 3", "kasl.b 5", "kasl.c 2", "kasl.d 1"),
                    List.of("kasl.a 3", "kasl.b 4", "kasl.d 0"), List.of("kasl.d"), createSink(out));

            // Then
            assertThat(lost).containsExactly("kasl.b");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("없어진 테이블: kasl.c (행 2개)",
                    "행이 줄었습니다: kasl.b 5 → 4");
        }
    }

    @Nested
    @DisplayName("VERSION_ORDER 테스트")
    class VersionOrderTest {

        @Test
        @DisplayName("sort -V처럼 버전 번호의 숫자 칸을 수로 비교한다")
        void versionOrder_numbers_sortsNumerically() {
            // Given
            List<String> names = new ArrayList<>(List.of("0.10.sql", "0.2.sql", "1.0.sql", "0.2.1.sql"));

            // When
            names.sort(CheckUpgradeCommand.VERSION_ORDER);

            // Then
            assertThat(names).containsExactly("0.2.sql", "0.2.1.sql", "0.10.sql", "1.0.sql");
        }
    }

    @Nested
    @DisplayName("demoJar 테스트")
    class DemoJarTest {

        @Test
        @DisplayName("버전을 gradle.properties의 version에서 가져온다")
        void demoJar_versionFromGradleProperties_resolvesJar(@TempDir Path root) throws IOException {
            // Given
            Files.writeString(root.resolve("gradle.properties"), "org.gradle.jvmargs=-Xmx1g\nversion=1.2.3\n");

            // When
            Path jar = CheckUpgradeCommand.demoJar(root);

            // Then
            assertThat(jar).isEqualTo(root.resolve("examples/demo-site/backend/build/libs/demo-site-1.2.3.jar"));
        }

        @Test
        @DisplayName("version이 없으면 멈춘다")
        void demoJar_noVersion_fails(@TempDir Path root) {
            // When / Then
            assertThatThrownBy(() -> CheckUpgradeCommand.demoJar(root)).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("version");
        }
    }
}
