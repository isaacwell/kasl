package dev.isaacwell.kasl.repotools.checkmigrations;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.FileOps;

/**
 * {@code check schema-sql}: 규칙을 어긴 스키마 변경 폴더에서 검사가 실패하는지 본다. squawk는 없는 것으로 돌린다. squawk 설정이 규칙을 잡는지는 명령이 squawk를 돌리기 전에
 * 스스로 확인한다.
 */
class CheckMigrationsCommandTest {

    private static final String DB = "backend/kasl-x/src/main/resources/db/migration";

    private static final String COMPATIBLE = "-- kasl:compatible-with-previous-app: ";

    private record Result(int code, String out) {
    }

    /** 멀쩡한 스키마 변경 폴더: V1, V2와 빈 제외 목록·릴리스 목록. */
    private static Path createMigrations(Path root) throws IOException {
        Files.createDirectories(root.resolve(DB));
        Files.createDirectories(root.resolve("examples/demo-site/backend"));
        Files.createDirectories(root.resolve("scripts"));
        Files.writeString(root.resolve("scripts/squawk-baseline.txt"), "# 제외 목록\n");
        Files.writeString(root.resolve("scripts/migrations-released.txt"), "# 릴리스된 파일\n");
        Files.writeString(root.resolve(DB + "/V1__first.sql"), "CREATE TABLE a (id bigint);\n");
        Files.writeString(root.resolve(DB + "/V2__second.sql"), "CREATE TABLE b (id bigint);\n");
        return root;
    }

    private static void release(Path root, String name) throws IOException {
        String path = DB + "/" + name;
        Files.writeString(root.resolve("scripts/migrations-released.txt"),
                FileOps.sha256(root.resolve(path)) + "  " + path + "\n", StandardOpenOption.APPEND);
    }

    private static Result check(Path root, boolean require, @Nullable String freeze) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        int code = new CheckMigrationsCommand.Check(root, out, out, Optional.empty(), "uv가 없습니다",
                root.resolve("squawk.toml"),
                require,
                freeze).run();
        return new Result(code, buffer.toString(StandardCharsets.UTF_8));
    }

    private static Result check(Path root) {
        return check(root, false, null);
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("멀쩡한 폴더는 통과하고, squawk가 없거나 릴리스 목록이 비면 건너뜀을 한 줄로 낸다")
        void run_healthyFolder_passesWithSkips(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("스키마 변경 검사 통과", "SKIPPED: squawk:", "SKIPPED: 릴리스된 파일의 고정:")
                    .doesNotContain("실패:");
        }

        @Test
        @DisplayName("V1과 V01은 같은 번호다(수로 비교한다)")
        void run_sameNumberWithLeadingZero_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.writeString(root.resolve(DB + "/V01__same_number.sql"), "CREATE TABLE c (id bigint);\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("V1__first.sql: 번호가 V01__same_number.sql 와 겹칩니다");
        }

        @Test
        @DisplayName("이름이 틀린 파일은 실패한다")
        void run_badName_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.writeString(root.resolve(DB + "/V3-Bad Name.sql"), "CREATE TABLE c (id bigint);\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("이름이 V<번호>__");
        }

        @Test
        @DisplayName("권한 문장에 역할 이름을 직접 쓰면 실패한다(사이트마다 이름이 다를 수 있다)")
        void run_literalRoleInGrant_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.writeString(root.resolve(DB + "/V3__grant.sql"), "GRANT SELECT ON kasl_audit.x TO app;\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("V3__grant.sql: 권한 문장에 역할 이름(app)을 직접 썼습니다", "${app_role}");
        }

        @Test
        @DisplayName("역할 이름을 Flyway 자리로 쓰면 통과하고, 줄 주석 안의 역할 이름은 보지 않는다")
        void run_rolePlaceholder_passes(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.writeString(root.resolve(DB + "/V3__grant.sql"), """
                    -- 예전에는 GRANT SELECT ON x TO app; 이었다
                    GRANT SELECT ON kasl_audit.x TO ${app_role};
                    REVOKE ALL ON kasl.t FROM ${app_role}, ${ops_role};
                    """);

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isZero();
        }

        @Test
        @DisplayName("모르는 Flyway 자리는 실패한다(실행할 때 Flyway가 멈춘다)")
        void run_unknownPlaceholder_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.writeString(root.resolve(DB + "/V3__grant.sql"), "GRANT SELECT ON kasl_audit.x TO ${apps_role};\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("V3__grant.sql: 모르는 Flyway 자리 ${apps_role}");
        }

        @Test
        @DisplayName("릴리스한 그대로면 통과한다")
        void run_releasedUnchanged_passes(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V1__first.sql");
            release(root, "V2__second.sql");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("릴리스된 파일 2개: 바뀌거나 없어진 것 0개")
                    .doesNotContain("실패:");
        }

        @Test
        @DisplayName("릴리스한 파일을 고치면 실패한다")
        void run_releasedModified_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V1__first.sql");
            release(root, "V2__second.sql");
            Files.writeString(root.resolve(DB + "/V1__first.sql"), "-- 고쳤다\n", StandardOpenOption.APPEND);

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("릴리스된 스키마 변경 파일이 바뀌었습니다");
        }

        @Test
        @DisplayName("릴리스된 번호보다 작은 새 파일(V1)은 실패한다")
        void run_newFileBelowReleased_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V2__second.sql");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("번호가 릴리스된 파일(V2까지)보다 커야 합니다");
        }

        @Test
        @DisplayName("릴리스한 파일을 지우면 실패한다")
        void run_releasedDeleted_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V2__second.sql");
            Files.delete(root.resolve(DB + "/V2__second.sql"));

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("릴리스된 스키마 변경 파일이 없어졌습니다");
        }

        @Test
        @DisplayName("squawk를 요구하면(--require-squawk) 없을 때 실패한다")
        void run_requireSquawkMissing_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);

            // When
            Result result = check(root, true, null);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("실패: squawk를 준비하지 못했습니다: uv가 없습니다");
        }

        @Test
        @DisplayName("제외 목록의 파일과 점검 표시가 있는 파일은 squawk 대상에서 빠진다")
        void run_baselineAndMaintenanceMark_excludedFromTargets(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.writeString(root.resolve("scripts/squawk-baseline.txt"), DB + "/V1__first.sql\n",
                    StandardOpenOption.APPEND);
            Files.writeString(root.resolve(DB + "/V3__maint.sql"),
                    "-- kasl:maintenance-required\r\nCREATE INDEX i ON a (id);\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.out()).contains("== ② squawk (대상 1개, 초기 스키마 제외 1개, 점검 표시 1개)");
        }

        @Test
        @DisplayName("릴리스하지 않은 KASL 모듈의 파일에 표시가 없거나 이유가 없으면 실패하고, 릴리스한 파일과 견본 사이트의 파일은 보지 않는다")
        void run_unreleasedWithoutMark_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V1__first.sql");
            Files.writeString(root.resolve(DB + "/V3__no_reason.sql"), COMPATIBLE + "\nCREATE TABLE c (id bigint);\n");
            Files.writeString(root.resolve(DB + "/V4__reason.sql"),
                    COMPATIBLE + "새 테이블뿐이다\nCREATE TABLE d (id bigint);\n");
            Files.createDirectories(root.resolve("examples/demo-site/backend/src/main/resources/db/site"));
            Files.writeString(root.resolve("examples/demo-site/backend/src/main/resources/db/site/V1__site.sql"),
                    "CREATE TABLE e (id bigint);\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("V2__second.sql: 첫 줄에 표시가 없습니다", "V3__no_reason.sql: 첫 줄에 표시가 없습니다")
                    .doesNotContain("V1__first.sql: 첫 줄", "V4__reason.sql: 첫 줄", "V1__site.sql: 첫 줄");
        }

        @Test
        @DisplayName("점검 표시가 있는 새 파일이 있으면 이 버전의 업그레이드 안내에 점검 모드 배포 항목이 있어야 한다")
        void run_maintenanceMark_requiresUpgradeNote(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V1__first.sql");
            Files.writeString(root.resolve(DB + "/V2__second.sql"),
                    "-- kasl:maintenance-required\nALTER TABLE a DROP COLUMN id;\n");
            Files.writeString(root.resolve("gradle.properties"), "version=0.3.0\n");

            // When
            Result withoutNote = check(root);
            Path notes = root.resolve(CheckMigrationsCommand.UPGRADE_NOTES)
                    .resolve("0.3.0.txt");
            Files.createDirectories(notes.getParent());
            Files.writeString(notes, "== required 이 버전은 점검 모드로 배포합니다\n설명\n");
            Result withNote = check(root);

            // Then
            assertThat(withoutNote.code()).isEqualTo(1);
            assertThat(withoutNote.out()).contains("업그레이드 안내(0.3.0.txt)에 점검 모드로 배포해야 한다는 항목", "V2__second.sql");
            assertThat(withNote.code()).isZero();
        }

        @Test
        @DisplayName("squawk의 무시 주석이 있으면 견본 사이트의 파일도 실패한다")
        void run_squawkIgnore_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.createDirectories(root.resolve("examples/demo-site/backend/src/main/resources/db/site"));
            Files.writeString(root.resolve("examples/demo-site/backend/src/main/resources/db/site/V1__site.sql"),
                    "-- squawk-ignore ban-drop-column\nALTER TABLE a DROP COLUMN b;\n");

            // When
            Result result = check(root);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("V1__site.sql: squawk의 무시 주석(squawk-ignore)을 사용할 수 없습니다");
        }

        @Test
        @DisplayName("릴리스 고정(release freeze)은 KASL 모듈의 새 파일을 버전 머리줄과 함께 목록에 더한다")
        void run_freeze_appendsBackendFiles(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            release(root, "V1__first.sql");
            Files.writeString(root.resolve(DB + "/V2__second.sql"),
                    COMPATIBLE + "새 테이블뿐이다\nCREATE TABLE b (id bigint);\n");
            Files.createDirectories(root.resolve("examples/demo-site/backend/src/main/resources/db/site"));
            Files.writeString(root.resolve("examples/demo-site/backend/src/main/resources/db/site/V1__site.sql"),
                    "x\n");

            // When
            Result result = check(root, false, "0.1.0");

            // Then
            assertThat(result.code()).isZero();
            assertThat(Files.readString(root.resolve("scripts/migrations-released.txt"))).isEqualTo("# 릴리스된 파일\n"
                    + FileOps.sha256(root.resolve(DB + "/V1__first.sql")) + "  " + DB + "/V1__first.sql\n" + "# 0.1.0\n"
                    + FileOps.sha256(root.resolve(DB + "/V2__second.sql")) + "  " + DB + "/V2__second.sql\n");
        }
    }

    @Nested
    @DisplayName("fillPlaceholders 테스트")
    class FillPlaceholdersTest {

        @Test
        @DisplayName("역할 자리는 squawk가 읽게 기본 역할 이름으로 채우고 모르는 자리는 그대로 둔다")
        void fillPlaceholders_roleAndUnknown_fillsRolesOnly() {
            // Given
            String sql = "GRANT SELECT ON t TO ${app_role}, ${ops_role}; -- ${other}";

            // When
            String filled = CheckMigrationsCommand.fillPlaceholders(sql);

            // Then
            assertThat(filled).isEqualTo("GRANT SELECT ON t TO app, ops; -- ${other}");
        }
    }

    @Nested
    @DisplayName("findMigrations 테스트")
    class FindMigrationsTest {

        @Test
        @DisplayName("build 폴더와 부트스트랩 SQL은 빼고 db 폴더의 .sql만 찾는다")
        void findMigrations_skipsBuildAndBootstrap(@TempDir Path temp) throws IOException {
            // Given
            Path root = createMigrations(temp);
            Files.createDirectories(root.resolve("backend/kasl-x/build/src/main/resources/db/x"));
            Files.writeString(root.resolve("backend/kasl-x/build/src/main/resources/db/x/V1__ignored.sql"), "x\n");
            Files.createDirectories(root.resolve("backend/kasl-x/src/main/resources/db/bootstrap"));
            Files.writeString(root.resolve("backend/kasl-x/src/main/resources/db/bootstrap/bootstrap.sql"), "x\n");

            // When
            List<String> files = CheckMigrationsCommand.findMigrations(root);

            // Then
            assertThat(files).containsExactly(DB + "/V1__first.sql", DB + "/V2__second.sql");
        }
    }

    @Nested
    @DisplayName("releasedEntries 테스트")
    class ReleasedEntriesTest {

        @Test
        @DisplayName("칸이 하나뿐인 줄은 그 칸을 경로로, 체크섬을 빈 것으로 읽는다")
        void releasedEntries_singleField_readsAsPath() {
            // When
            List<CheckMigrationsCommand.Released> entries = CheckMigrationsCommand
                    .releasedEntries(List.of("abc  x/V1__a.sql", "only"));

            // Then
            assertThat(entries).containsExactly(new CheckMigrationsCommand.Released("x/V1__a.sql", "abc"),
                    new CheckMigrationsCommand.Released("only", ""));
        }
    }
}
