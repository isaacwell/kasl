package dev.isaacwell.kasl.replay;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestReplayHandlers;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@code replay} 서버 명령을 실제 인자로 실행해 확인한다: 복원된 DB에 되살아난 글을 기록대로 다시 지운다
 * ({@code docs/manual/operator/05-server-commands.md} "replay").
 */
@ExtendWith(OutputCaptureExtension.class)
class ReplayOpsCommandTest {

    private static final String SINCE = "--since=2025-12-31T00:00:00+09:00";

    @TempDir
    private Path dir;

    /** 서버 명령 앱의 업로드 폴더와 내장 Tomcat 작업 폴더. 다시 적용 기록 폴더와 섞지 않는다(임시 폴더 검사). */
    @TempDir
    private Path appTempDir;

    @BeforeEach
    void cleanUp() {
        database().truncateAll();
    }

    private static KaslTestDatabase database() {
        return KaslPostgres.shared()
                .database();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(database().superuserDataSource());
    }

    private String[] createArgs(String... commandArgs) {
        List<String> args = new ArrayList<>();
        args.add("--kasl.ops=replay");
        args.add("--kasl.replay.dir=" + dir);
        args.addAll(database().commandLineArgs(appTempDir));
        args.addAll(List.of(commandArgs));
        return args.toArray(String[]::new);
    }

    /** 복원으로 되살아난 글. */
    private static long createRestoredNote(String title) {
        return superuser().sql("""
                INSERT INTO site.test_note (created_at, updated_at, version, title)
                VALUES (now(), now(), 0, :title)
                RETURNING id
                """)
                .param("title", title)
                .query(Long.class)
                .single();
    }

    /** 백업 뒤에 그 글을 지웠다는 기록(과 처리기 없는 종류의 기록)을 파일로 남긴다. */
    private String writeRecords(long noteId, String... extraKinds) {
        ReplayLog log = new ReplayLog(new MutableClock(), dir, "app-blue", null);
        new TransactionTemplate(new DataSourceTransactionManager(database().appDataSource()))
                .executeWithoutResult(status -> {
                    log.record(TestReplayHandlers.NOTE_DELETE, ReplayTarget.of("note", noteId), Map.of());
                    for (String kind : extraKinds) {
                        log.record(kind, new ReplayTarget("thing", "1"), Map.of());
                    }
                });
        log.destroy();
        return log.writerId();
    }

    /** 백업에 있던 최고관리자 한 명. 백업 뒤에 만든 다른 최고관리자는 복원으로 사라졌다. */
    private static long createRestoredSuperAdmin() {
        superuser().sql("""
                INSERT INTO kasl.admin_role (created_at, updated_at, version, name, system)
                SELECT now(), now(), 0, '최고관리자', true
                 WHERE NOT EXISTS (SELECT FROM kasl.admin_role WHERE system)
                """)
                .update();
        return superuser()
                .sql("""
                        INSERT INTO kasl.admin_user (webauthn_user_handle, created_at, updated_at, version, username, display_name,
                                                     email, status, admin_role_id)
                        SELECT '\\x01'::bytea, now(), now(), 0, 'restored', '복원된 최고관리자', 'restored@example.com', 'ACTIVE', id
                          FROM kasl.admin_role WHERE system
                        RETURNING id
                        """)
                .query(Long.class)
                .single();
    }

    /** 백업 뒤에 그 관리자를 중지했다는 기록. */
    private String writeSuspension(long adminId) {
        ReplayLog log = new ReplayLog(new MutableClock(), dir, "app-blue", null);
        new TransactionTemplate(new DataSourceTransactionManager(database().appDataSource()))
                .executeWithoutResult(status -> log.record("admin.account.suspend", ReplayTarget.of("admin", adminId),
                        Map.of()));
        log.destroy();
        return log.writerId();
    }

    private static List<@Nullable String> findNoteTitles() {
        return superuser().sql("SELECT title FROM site.test_note ORDER BY id")
                .query(String.class)
                .list();
    }

    @Nested
    @DisplayName("replay 명령 테스트")
    class ReplayCommandTest {

        @Test
        @DisplayName("복원으로 되살아난 글을 기록대로 다시 지우고 마무리 작업까지 한 뒤 0으로 끝난다")
        void replay_restoredNote_deletesAgainAndRunsFinisher() {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
            assertThat(findNoteTitles()).containsExactly("finisher-ran");
        }

        @Test
        @DisplayName("결과 요약을 표준 출력에 쓴다")
        void replay_restoredNote_printsSummary(CapturedOutput output) {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);

            // When
            KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // Then
            assertThat(output.getOut()).contains("결과: 적용 1, 더 닫힌 쪽으로 적용 0, 건너뜀 0, 실패 0, 처리기 없음 0, 제외 0");
        }

        @Test
        @DisplayName("적용하면 사용할 최고관리자가 남지 않는 기록은 미리 보기가 경고하며 그 기록을 알려 주고, 제외하면 경고하지 않는다")
        void replay_dryRunLeavingNoSuperAdmin_warnsUntilExcluded(CapturedOutput output) {
            // Given
            String writerId = writeSuspension(createRestoredSuperAdmin());

            // When
            KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련", "--dry-run"));
            String warned = output.getOut();
            KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련", "--dry-run", "--exclude="
                    + writerId + "#1"));
            String excluded = output.getOut()
                    .substring(warned.length());

            // Then
            assertThat(warned).contains("사용할 수 있는 최고관리자가 한 명도 남지 않습니다", "최고관리자를 줄이는 기록: " + writerId + "#1");
            assertThat(excluded).contains("제외 1")
                    .doesNotContain("[경고]");
        }

        @Test
        @DisplayName("적용한 결과 사용할 최고관리자가 없으면 앱을 시작하지 말라고 경고한다")
        void replay_leavingNoSuperAdmin_warnsNotToStartApp(CapturedOutput output) {
            // Given
            writeSuspension(createRestoredSuperAdmin());

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
            assertThat(output.getOut()).contains("사용할 수 있는 최고관리자가 한 명도 없습니다. 앱을 시작하지 말고 다시 복원합니다");
        }

        @Test
        @DisplayName("미리 보기는 아무것도 바꾸지 않고 적용할 기록을 보여 준다")
        void replay_dryRun_changesNothing(CapturedOutput output) {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            String writerId = writeRecords(noteId);

            // When
            KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--dry-run", "--reason=복원 훈련"));

            // Then
            assertThat(findNoteTitles()).containsExactly("되살아난 글");
            assertThat(output.getOut()).contains(writerId + "#1")
                    .contains("미리 보기: 적용 예정 1");
        }

        @Test
        @DisplayName("미리 보기에 나온 표시로 기록을 빼면 그 기록은 적용하지 않는다")
        void replay_excludeRecord_keepsThatTarget() {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            String writerId = writeRecords(noteId);

            // When
            KaslApplication.ops(TestApplication.class,
                    createArgs(SINCE, "--exclude=" + writerId + "#1", "--reason=침해 기간 기록 제외"));

            // Then
            assertThat(findNoteTitles()).contains("되살아난 글");
        }

        @Test
        @DisplayName("처리기 없는 종류의 기록이 있으면 보고하고 0이 아닌 코드로 끝나 복원 스크립트가 멈춘다")
        void replay_kindWithoutHandler_returnsFailedCode(CapturedOutput output) {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId, "removed-module.thing");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
            assertThat(output.getOut()).contains("removed-module.thing")
                    .contains("처리기 없음 1");
        }

        @Test
        @DisplayName("시작 시각을 읽을 수 없으면 아무것도 적용하지 않고 사용법 오류로 끝난다")
        void replay_badSince_returnsUsageCode() {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);

            // When
            int exitCode = KaslApplication.ops(TestApplication.class,
                    createArgs("--since=yesterday", "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("시작 시각이 없으면 실행하지 않는다")
        void replay_missingSince_returnsUsageCode() {
            // Given
            String[] args = createArgs("--reason=복원 훈련");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("내려받은 기록의 이름이 규칙에 맞지 않으면 미리 보기도 0이 아닌 코드로 끝나고 그 파일을 알린다")
        void replay_unrecognizedFileDryRun_returnsFailedCode(CapturedOutput output) throws IOException {
            // Given
            Files.writeString(dir.resolve("replay.jsonl"), "{}\n");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class,
                    createArgs(SINCE, "--dry-run", "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
            assertThat(output.getOut()).contains("읽지 못함(확인 필요): replay.jsonl");
        }

        @Test
        @DisplayName("시작 시각 이후의 기록 파일이 하나도 없으면 그 사실을 분명히 알린다")
        void replay_noFilesInRange_printsNotice(CapturedOutput output) {
            // Given
            String[] args = createArgs(SINCE, "--dry-run", "--reason=복원 훈련");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(output.getOut()).contains("이후의 기록 파일이 폴더에 하나도 없습니다");
        }

        @Test
        @DisplayName("값을 붙인 --dry-run은 스크립트와 앱이 다르게 읽을 수 있어 아무것도 적용하지 않고 거부한다")
        void replay_dryRunWithValue_returnsUsageCodeWithoutApplying() {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);

            // When
            int exitCode = KaslApplication.ops(TestApplication.class,
                    createArgs(SINCE, "--dry-run", "--dry-run=false", "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
            assertThat(findNoteTitles()).containsExactly("되살아난 글");
        }

        @Test
        @DisplayName("점검 모드 표시 파일이 없으면 실제 적용을 거부한다")
        void replay_noMaintenanceMarker_refusesToApply() {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련",
                    "--kasl.maintenance.marker=" + dir.resolve("maint-on")));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
            assertThat(findNoteTitles()).containsExactly("되살아난 글");
        }

        @Test
        @DisplayName("점검 모드 표시 파일이 있으면 적용한다")
        void replay_maintenanceMarkerPresent_applies(@TempDir Path maint) throws IOException {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);
            Path marker = Files.createFile(maint.resolve("on"));

            // When
            int exitCode = KaslApplication.ops(TestApplication.class,
                    createArgs(SINCE, "--reason=복원 훈련", "--kasl.maintenance.marker=" + marker));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }

        @Test
        @DisplayName("점검 모드 표시 파일이 없어도 미리 보기는 된다")
        void replay_noMaintenanceMarkerDryRun_previews() {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--dry-run", "--reason=복원 훈련",
                    "--kasl.maintenance.marker=" + dir.resolve("maint-on")));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }

        @Test
        @DisplayName("같은 명령을 다시 실행하면 앞서 끝낸 기록은 적용하지 않고 그 사실을 알린다")
        void replay_secondRun_reportsStale(CapturedOutput output) {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);
            KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
            assertThat(output.getOut()).contains("앞서 끝냈거나 앱 가동 전의 기록 1")
                    .contains("--reapply");
        }

        @Test
        @DisplayName("다시 적용하지 않고 앱을 띄운 뒤에 실행하면 앱 가동 전의 기록은 적용하지 않고 그 사실을 알린다")
        void replay_afterAppStart_reportsAppStarted(CapturedOutput output) {
            // Given
            long noteId = createRestoredNote("되살아난 글");
            writeRecords(noteId);
            superuser().sql("INSERT INTO kasl.app_start (id, started_at) VALUES (true, TIMESTAMPTZ '2999-01-01Z')")
                    .update();

            // When
            KaslApplication.ops(TestApplication.class, createArgs(SINCE, "--reason=복원 훈련"));

            // Then
            assertThat(output.getOut()).contains("앞서 끝냈거나 앱 가동 전의 기록 1")
                    .contains("--after-app-start");
        }
    }
}
