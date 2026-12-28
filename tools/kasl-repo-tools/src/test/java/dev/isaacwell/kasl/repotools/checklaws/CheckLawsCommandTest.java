package dev.isaacwell.kasl.repotools.checklaws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
import dev.isaacwell.kasl.repotools.checkpins.Http;

/** 법령 확인({@code check laws}). 바깥 출처는 가짜이고 네트워크를 쓰지 않는다. */
class CheckLawsCommandTest {

    private static final LawSource.Version CURRENT = version("21445", "2026-09-11");

    private static final LawSource.Version KNOWN_NEXT = version("21445", "2027-03-09");

    /** 부르면 실패하는 출처. */
    private static final LawSource NEVER = row -> {
        throw new AssertionError("출처를 부르지 않아야 합니다");
    };

    private record Run(int code, String out) {
    }

    private static LawSource.Version version(String number, String effective) {
        return new LawSource.Version(number, LocalDate.of(2026, 3, 10), LocalDate.parse(effective));
    }

    private static Path repo(Path root) throws IOException {
        Files.createDirectories(root.resolve("scripts"));
        Files.writeString(root.resolve(LawList.FILE), LawFixtures.LAWS, StandardCharsets.UTF_8);
        Files.writeString(root.resolve(LawGate.CHANGELOG), "## 0.2.0\n\n### 법령 반영\n\n- 법령 확인 기준일: 2027-01-12\n",
                StandardCharsets.UTF_8);
        return root;
    }

    private static Run run(Path root, @Nullable LawSource source, String today, String... args) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, out,
                new Cleanups());
        Clock clock = Clock.fixed(LocalDate.parse(today)
                .atStartOfDay(LawGate.ZONE)
                .toInstant(), LawGate.ZONE);
        int code = new CheckLawsCommand(source, clock).run(context, List.of(args));
        return new Run(code, bytes.toString(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("조회 테스트")
    class LookUpTest {

        @Test
        @DisplayName("현행이 기준과 같고 시행 예정이 모두 아는 것이면 통과한다")
        void run_same_passes(@TempDir Path dir) throws IOException {
            // When
            Run result = run(repo(dir), row -> List.of(KNOWN_NEXT, CURRENT), "2027-02-02");

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            assertThat(result.out()).contains("자료 2건", "통과:");
        }

        @Test
        @DisplayName("현행의 번호나 시행일이 다르면 실패하고 볼 파일을 알린다")
        void run_changed_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);

            // When
            Run number = run(root, row -> List.of(version("21999", "2026-09-11")), "2027-02-02");
            Run effective = run(root, row -> List.of(CURRENT, version("21445", "2027-02-01")), "2027-02-02");

            // Then
            assertThat(number.code()).isEqualTo(Exit.FAIL);
            assertThat(number.out()).contains(
                    "[다름] R-PIPA law 개인정보 보호법: 제21445호(2026-09-11 시행) → 제21999호(2026-09-11 시행). 볼 곳: README.md");
            assertThat(effective.code()).isEqualTo(Exit.FAIL);
            assertThat(effective.out()).contains("→ 제21445호(2027-02-01 시행)");
        }

        @Test
        @DisplayName("목록에 없는 시행 예정이 있으면 실패한다")
        void run_unknownNext_fails(@TempDir Path dir) throws IOException {
            // When
            Run result = run(repo(dir), row -> List.of(CURRENT, KNOWN_NEXT, version("22100", "2027-07-01")),
                    "2027-02-02");

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[모르는 시행 예정] R-PIPA law 개인정보 보호법: 제22100호가 2027-07-01에 시행됩니다")
                    .doesNotContain("2027-03-09에 시행됩니다");
        }

        @Test
        @DisplayName("번호를 적지 않은 시행 예정은 시행일이 같아도 응답의 번호를 알리며 적으라고 한다(같은 날의 다른 개정을 놓치지 않는다)")
        void run_nextWithoutNumber_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);
            Files.writeString(root.resolve(LawList.FILE), LawFixtures.LAWS.replace("no=21445 todo", "no=- todo"),
                    StandardCharsets.UTF_8);

            // When
            Run result = run(root, row -> List.of(CURRENT, KNOWN_NEXT, version("22100", "2027-03-09")), "2027-02-02");

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("모르는 시행 예정 2", "제21445호가 2027-03-09에 시행됩니다",
                    "제22100호가 2027-03-09에 시행됩니다", "번호를 적으세요");
        }

        @Test
        @DisplayName("같은 시행일이라도 적어 둔 번호와 다른 개정은 알린다")
        void run_sameDayOtherNumber_fails(@TempDir Path dir) throws IOException {
            // When
            Run result = run(repo(dir), row -> List.of(CURRENT, KNOWN_NEXT, version("22100", "2027-03-09")),
                    "2027-02-02");

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("모르는 시행 예정 1", "제22100호가 2027-03-09에 시행됩니다");
        }

        @Test
        @DisplayName("아직 시행 전인 예정이 응답에 없으면 확인하지 못한 것으로 적는다. 시행 예정을 주지 않는 행정규칙은 적지 않는다")
        void run_knownNextMissing_unchecked(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);

            // When
            Run law = run(root, row -> List.of(CURRENT), "2027-02-02");
            Files.writeString(root.resolve(LawList.FILE), LawFixtures.LAWS.replace("law    id", "admrul id"),
                    StandardCharsets.UTF_8);
            Run notice = run(root, row -> List.of(CURRENT), "2027-02-02");

            // Then
            assertThat(law.code()).isEqualTo(Exit.ENVIRONMENT);
            assertThat(law.out()).contains("[확인 못함] R-PIPA law 개인정보 보호법: 시행 예정(제21445호, 2027-03-09)이 응답에 없습니다");
            assertThat(notice.code()).isEqualTo(Exit.OK);
        }

        @Test
        @DisplayName("확인하지 못한 것만 있으면 4로 끝난다(닿지 못함, 현행이 없는 응답, 인증 값 없음)")
        void run_unchecked_endsWithFour(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);

            // When
            Run unreachable = run(root, row -> {
                throw new Http.Unreachable("www.law.go.kr에 닿지 못했습니다");
            }, "2027-02-02");
            Run noCurrent = run(root, row -> List.of(KNOWN_NEXT), "2027-02-02");
            Run noKey = run(root, null, "2027-02-02");

            // Then
            for (Run result : List.of(unreachable, noCurrent, noKey)) {
                assertThat(result.code()).isEqualTo(Exit.ENVIRONMENT);
                assertThat(result.out()).contains("[확인 못함]")
                        .doesNotContain("통과:");
            }
            assertThat(noKey.out()).contains("KASL_LAW_API_KEY");
        }
    }

    @Nested
    @DisplayName("날짜 테스트")
    class DatesTest {

        @Test
        @DisplayName("--offline은 출처를 부르지 않고 조회하지 않았음을 적는다")
        void run_offline_neverCallsSource(@TempDir Path dir) throws IOException {
            // When
            Run result = run(repo(dir), NEVER, "2027-02-02", "--offline");

            // Then
            assertThat(result.code()).isEqualTo(Exit.OK);
            assertThat(result.out()).contains("조회하지 않음(--offline)");
        }

        @Test
        @DisplayName("시행일이 된 시행 예정이 남아 있으면 실패한다")
        void run_nextInForce_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);

            // When, Then
            assertThat(run(root, NEVER, "2027-03-08", "--offline").code()).isEqualTo(Exit.OK);
            Run result = run(root, NEVER, "2027-03-09", "--offline");
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("[시행일 지남] R-PIPA law 개인정보 보호법: 2027-03-09에 시행되었습니다");
        }

        @Test
        @DisplayName("원문 대조의 기한(7월 12일)이 다음 월간 실행(8월 2일) 전에 오는 7월 2일부터 알리고 6월 2일에는 알리지 않는다")
        void run_dueBeforeNextRun_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);
            Files.writeString(root.resolve(LawList.FILE), LawFixtures.LAWS.replaceFirst("(?m)^  next.*\n", ""),
                    StandardCharsets.UTF_8);

            // When, Then
            assertThat(run(root, NEVER, "2027-06-02", "--offline").code()).isEqualTo(Exit.OK);
            Run result = run(root, NEVER, "2027-07-02", "--offline");
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("정기 점검 때 2", "기한 2027-07-12(원문을 대조한 날 2027-01-12)");
        }

        @Test
        @DisplayName("--summary는 결과 표를 파일 끝에 덧붙인다")
        void run_summary_appendsTable(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);
            Files.writeString(root.resolve("summary.md"), "앞\n", StandardCharsets.UTF_8);

            // When
            run(root, NEVER, "2027-03-09", "--offline", "--summary", "summary.md");

            // Then
            assertThat(root.resolve("summary.md")).content(StandardCharsets.UTF_8)
                    .startsWith("앞\n## 법령 확인")
                    .contains("| 구분 | 자료 | 내용 |", "| 시행일 지남 | R-PIPA law 개인정보 보호법 |");
        }
    }

    @Nested
    @DisplayName("릴리스 조건 테스트")
    class ReleaseTest {

        @Test
        @DisplayName("--release는 릴리스 조건만 본다: 다가온 기한은 막지 않고, 지난 기한과 빠진 법령 반영은 막는다")
        void run_release_checksGateOnly(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);

            // When, Then
            assertThat(run(root, NEVER, "2027-02-02", "--offline", "--release", "0.2.0").code()).isEqualTo(Exit.OK);
            assertThat(run(root, NEVER, "2027-02-02", "--offline", "--release", "0.2.1")).satisfies(result -> {
                assertThat(result.code()).isEqualTo(Exit.FAIL);
                assertThat(result.out()).contains("0.2.1 구역");
            });
            assertThat(run(root, NEVER, "2027-07-13", "--offline", "--release", "0.2.0").code()).isEqualTo(Exit.FAIL);
        }

        @Test
        @DisplayName("모르는 인자, 값이 없는 옵션, --offline 없는 --release는 사용법 오류다")
        void run_badArguments_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = repo(dir);

            // When, Then
            for (String[] args : List.of(new String[]{"--online"}, new String[]{"--summary"}, new String[]{
                    "--release", "0.2.0"}, new String[]{"--offline", "--release", "0.2"})) {
                assertThatThrownBy(() -> run(root, NEVER, "2027-02-02", args)).isInstanceOfSatisfying(
                        DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            }
        }
    }
}
