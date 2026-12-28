package dev.isaacwell.kasl.repotools.checkleaks;

import dev.isaacwell.kasl.repotools.SymbolicLinks;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code check leaks}의 규칙 검사와 종료 코드. 규칙을 어긴 내용을 임시 저장소에 만들어 돌린다. 검사용 낱말과 값은 지어낸 것이고, 실제 금지 단어 목록은 읽지 않는다. 이 파일 자체가
 * {@code check leaks}에 걸리지 않게 값을 둘로 나눠 적는다.
 */
class CheckLeaksCommandTest {

    private static final String WORD = "금지낱말시험용";
    /** 공개하지 않는 문서의 이름. 이 파일이 private-doc 규칙에 걸리지 않게 둘로 나눠 적는다. */
    private static final String MD = ".md";
    private static final String PLAN = "plan" + MD;
    private static final CheckLeaksCommand.Options DEFAULT = CheckLeaksCommand.DEFAULT;

    private record Result(int code, String out) {
    }

    /** 멀쩡한 가짜 저장소: 공개하지 않는 설계 문서에만 금지 단어가 있다. */
    private static Path createRepo(Path root) throws IOException {
        assumeTrue(Tools.has("git"), "git이 없습니다");
        Files.createDirectories(root.resolve("scripts/public"));
        Files.createDirectories(root.resolve("internal-docs/design"));
        Files.createDirectories(root.resolve("src"));
        Proc.of("git", "init", "--quiet", "--initial-branch=main", root.toString())
                .quiet()
                .check();
        Files.writeString(root.resolve("scripts/public/allow.txt"), "# 허용 목록\n");
        Files.writeString(root.resolve("scripts/public/exclude.txt"),
                "internal-docs/\n");
        Files.writeString(root.resolve("internal-docs/forbidden-words.txt"), WORD + "\n");
        Files.writeString(root.resolve("internal-docs/design/note.md"), "공개하지 않는 설계 문서: " + WORD + "\n");
        Files.writeString(root.resolve("src/readme.md"), "공개하는 파일\n");
        return root;
    }

    /** 내부 저장소로 보고 규칙 검사를 돌린다({@link #createRepo}는 내부 문서를 추적하는 내부 저장소를 흉내 낸다). */
    private static Result scan(Path root, CheckLeaksCommand.Options options) {
        return scan(root, options, true);
    }

    private static Result scan(Path root, CheckLeaksCommand.Options options, boolean internalRepo) {
        Proc.of("git", "-C", root.toString(), "add", "-A")
                .quiet()
                .check();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        int code = new CheckLeaksCommand.Scan(root, options, out, internalRepo).run();
        return new Result(code, buffer.toString(StandardCharsets.UTF_8));
    }

    /** 명령 전체를 돌린다: gitleaks는 정한 코드를 내는 가짜, 규칙 검사는 진짜다. {@code required}에 gitleaks에 넘긴 --require-gitleaks를 적는다. */
    private static Result runCommand(Path root, int gitleaksCode, List<Boolean> required, List<String> args)
            throws IOException {
        return runCommand(root, gitleaksCode, required, new ArrayList<>(), args);
    }

    /** {@code ranges}에 gitleaks에 넘긴 커밋 범위(주지 않았으면 빈 글자)를 적는다. */
    private static Result runCommand(Path root, int gitleaksCode, List<Boolean> required, List<String> ranges,
            List<String> args) throws IOException {
        Proc.of("git", "-C", root.toString(), "add", "-A")
                .quiet()
                .check();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, out,
                new Cleanups());
        CheckLeaksCommand command = new CheckLeaksCommand((given, scanned, requireGitleaks, commits, log) -> {
            required.add(requireGitleaks);
            ranges.add(commits == null ? "" : commits);
            return gitleaksCode;
        }, path -> true);
        int code = command.run(context, args);
        return new Result(code, buffer.toString(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("run 테스트 (명령: gitleaks와 규칙 검사의 종료 코드)")
    class CommandRunTest {

        @Test
        @DisplayName("gitleaks를 건너뛰고(77) 규칙 검사가 통과하면 0이다(건너뛴 것은 SKIPPED 줄로만 드러난다)")
        void run_gitleaksSkippedRulesPass_zero(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);

            // When
            Result result = runCommand(root, Exit.SKIPPED, new ArrayList<>(), List.of());

            // Then
            assertThat(result.code()).isZero();
        }

        @Test
        @DisplayName("gitleaks가 실패하면 규칙 검사가 통과해도 1이고 규칙 검사는 끝까지 돈다")
        void run_gitleaksFailsRulesPass_one(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);

            // When
            Result result = runCommand(root, Exit.FAIL, new ArrayList<>(), List.of());

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(result.out()).contains("규칙 검사 통과", "gitleaks 검사가 실패했습니다");
        }

        @Test
        @DisplayName("gitleaks가 통과해도 규칙 검사가 실패하면 1이다")
        void run_gitleaksPassesRulesFail_one(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/leak.md"), "여기에 " + WORD + " 이 있다\n");

            // When
            Result result = runCommand(root, Exit.OK, new ArrayList<>(), List.of());

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
        }

        @Test
        @DisplayName("gitleaks를 건너뛰고 규칙 검사가 실패하면 1이다")
        void run_gitleaksSkippedRulesFail_one(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/leak.md"), "여기에 " + WORD + " 이 있다\n");

            // When
            Result result = runCommand(root, Exit.SKIPPED, new ArrayList<>(), List.of());

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
        }

        @Test
        @DisplayName("--require-gitleaks를 gitleaks에 넘기고, 그때 gitleaks가 이미지를 못 받아 낸 실패(1)는 명령의 실패다")
        void run_requireGitleaksAndImageMissing_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            List<Boolean> required = new ArrayList<>();

            // When
            Result result = runCommand(root, Exit.FAIL, required, List.of("--require-gitleaks"));

            // Then
            assertThat(result.code()).isEqualTo(Exit.FAIL);
            assertThat(required).containsExactly(true);
        }

        @Test
        @DisplayName("gitleaks가 중단 신호로 끝나면(143) 실패(1)로 바꾸지 않고 그 코드로 끝낸다")
        void run_gitleaksSignal_keepsSignalCode(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);

            // When
            Result result = runCommand(root, Exit.signal(15), new ArrayList<>(), List.of());

            // Then
            assertThat(result.code()).isEqualTo(Exit.signal(15));
        }

        @Test
        @DisplayName("--commits의 범위를 gitleaks에 넘긴다(주지 않으면 넘기지 않는다)")
        void run_commitsOption_passesRangeToGitleaks(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            TestGit.commitAll(root, "첫 커밋");
            List<String> ranges = new ArrayList<>();

            // When
            Result withRange = runCommand(root, Exit.OK, new ArrayList<>(), ranges, List.of("--commits", "HEAD"));
            Result without = runCommand(root, Exit.OK, new ArrayList<>(), ranges, List.of());

            // Then
            assertThat(withRange.code()).isZero();
            assertThat(without.code()).isZero();
            assertThat(ranges).containsExactly("HEAD", "");
        }

        @Test
        @DisplayName("--rule이면 gitleaks를 돌리지 않는다")
        void run_ruleOption_skipsGitleaks(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            List<Boolean> required = new ArrayList<>();

            // When
            Result result = runCommand(root, Exit.FAIL, required, List.of("--rule", "token"));

            // Then
            assertThat(result.code()).isZero();
            assertThat(required).isEmpty();
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("멀쩡한 저장소는 통과한다(공개하지 않는 경로의 낱말은 보지 않는다)")
        void run_healthyRepo_passes(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("규칙 검사 통과")
                    .doesNotContain("SKIPPED");
        }

        @Test
        @DisplayName("공개할 파일의 금지 단어를 찾되 단어는 찍지 않는다")
        void run_forbiddenWordInPublicFile_failsWithoutPrintingWord(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/leak.md"), "여기에 " + WORD + " 이 있다\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("forbidden-word: 1곳", "  src/leak.md:1")
                    .doesNotContain(WORD);
        }

        @Test
        @DisplayName("금지 단어 목록이 없으면 실패한다(단어 없이 통과하지 않는다)")
        void run_missingWordList_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.delete(root.resolve("internal-docs/forbidden-words.txt"));

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("금지 단어 목록")
                    .doesNotContain("규칙 검사 통과");
        }

        @Test
        @DisplayName("금지 단어 목록이 주석뿐이면 실패한다")
        void run_emptyWordList_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("internal-docs/forbidden-words.txt"), "# 주석뿐\n\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("금지 단어 목록");
        }

        @Test
        @DisplayName("공개 트리(공개하지 않는 경로가 없다)는 목록이 없어도 금지 단어 규칙이 해당 없음이다(건너뛴 검사가 아니다)")
        void run_publicTree_reportsNotApplicable(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.delete(root.resolve("internal-docs/design/note.md"));
            Files.delete(root.resolve("internal-docs/forbidden-words.txt"));

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("금지 단어: 해당 없음", "규칙 검사 통과")
                    .doesNotContain("SKIPPED");
        }

        @Test
        @DisplayName("공개하지 않는 경로 목록이 비어 있으면 공개 트리로 보지 않는다(목록 없이 통과하지 않는다)")
        void run_noExcludedPathsAndNoWords_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("scripts/public/exclude.txt"), "# 비어 있음\n");
            Files.delete(root.resolve("internal-docs/design/note.md"));
            Files.delete(root.resolve("internal-docs/forbidden-words.txt"));

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("금지 단어 목록");
        }

        @Test
        @DisplayName("내부 허용 목록(internal-docs/leaks-allow.txt)의 줄도 쓰인다")
        void run_internalAllowFile_used(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("internal-docs/design/phones.md"), "문의 02-" + "777-1234\n");
            Files.writeString(root.resolve("internal-docs/leaks-allow.txt"),
                    "phone | internal-docs/design/phones.md | 02-777-\\d{4} | 지어낸 번호\n");

            // When
            Result result = scan(root, new CheckLeaksCommand.Options(false, false, true, null, null));

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.out()).contains("1  phone | internal-docs/design/phones.md");
        }

        @Test
        @DisplayName("internal-ref는 공개할 모든 파일(코드 주석, 테스트 이름, 설정, 문서)에 걸리고 공개하지 않는 경로는 보지 않는다")
        void run_internalRef_allPublicFiles(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            String number = "O" + "70";
            Map<String, String> planted = Map.of(
                    "backend/kasl-core/src/main/java/Foo.java", "/** 이름을 바꿨다(" + number + "). */\nclass Foo {}\n",
                    "backend/kasl-core/src/test/java/FooTest.java", "@DisplayName(\"이름을 바꾼다 (" + number + ")\")\n",
                    "backend/kasl-core/src/main/resources/db/V1__core.sql", "-- 이름을 바꿨다(" + number + ")\n",
                    "frontend/packages/kasl/src/a.tsx", "{/* 이름을 바꿨다(" + number + ") */}\n",
                    "infra/server/tools/kasl-deploy", "# 이름을 바꿨다(" + number + ")\n",
                    ".github/workflows/ci.yml", "# 이름을 바꿨다(" + number + ")\n",
                    "docs/guide.md", "이름을 바꿨습니다(" + number + ").\n",
                    "NOTICE", number + "\n");
            for (Map.Entry<String, String> file : planted.entrySet()) {
                Path path = root.resolve(file.getKey());
                Files.createDirectories(path.getParent());
                Files.writeString(path, file.getValue());
            }
            Files.writeString(root.resolve("internal-docs/design/note.md"), "결정 " + number + "\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("internal-ref: " + planted.size() + "곳")
                    .doesNotContain("internal-docs/design/note.md", number);
            for (String name : planted.keySet()) {
                assertThat(result.out()).contains("  " + name + ":1");
            }
        }

        @Test
        @DisplayName("internal-ref: 문서의 설계 문서 이름은 찾고 버전·공개 문서의 경로·SVG 경로·잠금 파일은 넘기며, 허용 줄은 적은 파일의 적은 글자만 받는다")
        void run_internalRef_lookalikes_pass(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.createDirectories(root.resolve("docs"));
            Files.writeString(root.resolve("docs/guide.md"), "자세한 것은 08-build" + MD + "\n버전 1.4.3, v1.65, E2E, H2O\n"
                    + "운영자 설명서 docs/manual/01-overview" + MD + "\n");
            Files.writeString(root.resolve("docs/icon.svg"), "<path d=\"M12 4L" + "20 Q" + "5\"/>\n");
            Files.writeString(root.resolve("package-lock.json"), "{ \"a\": \"O" + "70\" }\n");
            Files.writeString(root.resolve("docs/storage.md"), "R" + "2에 올립니다.\nR" + "3에 올립니다.\n");
            Files.writeString(root.resolve("docs/other.md"), "R" + "2에 올립니다.\n");
            Files.writeString(root.resolve("scripts/public/allow.txt"),
                    "internal-ref | docs/storage.md | R" + "2 | 저장소 서비스 R" + "2의 이름\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("internal-ref: 3곳", "  docs/guide.md:1", "  docs/storage.md:2",
                    "  docs/other.md:1");
        }

        @Test
        @DisplayName("internal-ref: 허용 목록의 주석과 근거 칸도 본다(그 줄이 허용하는 글자를 이르는 것은 통과한다)")
        void run_internalRef_allowFileReasons(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/readme.md"), "R" + "2에 올립니다. 문의 02-" + "777-1234\n");
            Files.writeString(root.resolve("scripts/public/allow.txt"), "# 지어낸 값(O" + "70)\n"
                    + "internal-ref | src/readme.md | R" + "2 | 저장소 서비스 R" + "2의 이름\n"
                    + "phone | src/readme.md | 02-777-\\d{4} | 지어낸 번호(L" + "92)\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("internal-ref: 2곳", "  scripts/public/allow.txt:1",
                    "  scripts/public/allow.txt:3");
        }

        @Test
        @DisplayName("internal-ref: 공개하지 않는 경로 목록에 적은 경로는 통과하고 그 파일의 주석은 본다")
        void run_internalRef_excludeFile(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("scripts/public/exclude.txt"), "# 내부 문서(O" + "70)\ninternal-docs/\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("internal-ref: 1곳", "  scripts/public/exclude.txt:1");
        }

        @Test
        @DisplayName("internal-ref: 같은 폴더에 있는 NN-이름.md(설명서의 장 파일)는 통과하고, 없는 것은 설계 문서 이름으로 찾는다")
        void run_internalRef_siblingChapterPasses(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.createDirectories(root.resolve("docs/manual"));
            Files.writeString(root.resolve("docs/manual/04-deploy.md"), "# 배포\n");
            Files.writeString(root.resolve("docs/manual/01-overview.md"), "[배포](04-deploy" + MD + ")\n"
                    + "설계는 08-build-ci-deploy" + MD + "\n");
            Files.writeString(root.resolve("docs/other.md"), "[배포](04-deploy" + MD + ")\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("internal-ref: 2곳", "  docs/manual/01-overview.md:2", "  docs/other.md:1")
                    .doesNotContain("docs/manual/01-overview.md:1");
        }

        @Test
        @DisplayName("공개할 파일이 공개하지 않는 설계 문서(이름만이나 설계 폴더 아래)를 가리키면 찾는다")
        void run_privateDocReferenceInPublicFile_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/guide.md"), "계획은 `" + PLAN + "`에 있다\n결정은 ../design/decisions"
                    + MD + " 참고\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("private-doc: 2곳", "  src/guide.md:1", "  src/guide.md:2");
        }

        @Test
        @DisplayName("다른 폴더의 같은 이름 파일과 공개하지 않는 경로 안의 참조는 보지 않는다")
        void run_privateDocNameElsewhere_passes(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/tools.md"), "작업 계획 파일 build/work/" + PLAN + ", myplan" + MD + "\n");
            Files.writeString(root.resolve("internal-docs/design/topic.md"), "계획은 " + PLAN + "\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isZero();
        }

        @Test
        @DisplayName("심볼릭 링크는 대상 경로의 글자를 본다")
        void run_symlinkTargetWithWord_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            SymbolicLinks.create(root.resolve("src/link"), Path.of("../" + WORD + "/target.txt"));

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.out()).contains("  src/link:1");
        }

        @Test
        @DisplayName("잠금 파일의 내부 주소를 찾는다")
        void run_lockFileInternalHost_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/package-lock.json"),
                    "{\"resolved\": \"https://registry.build." + "internal/pkg.tgz\"}\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.out()).contains("internal-host: 1곳");
        }

        @Test
        @DisplayName("개인 키의 머리줄을 찾는다")
        void run_privateKeyHeader_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/id_test"), "-----BEGIN OPENSSH PRIV" + "ATE KEY-----\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.out()).contains("private-key: 1곳");
        }

        @Test
        @DisplayName("허용하지 않은 바이너리 파일은 실패한다")
        void run_binaryFile_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.write(root.resolve("src/blob.bin"), new byte[]{0, 1, 2});

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.out()).contains("binary: 1곳", "  src/blob.bin:0");
        }

        @Test
        @DisplayName("\\f에서도 줄을 나눠 줄 번호를 센다")
        void run_formFeed_countsPythonLines(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("src/lines.txt"), "a\fb 192.168." + "7.7\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.out()).contains("  src/lines.txt:2");
        }

        @Test
        @DisplayName("쓰이지 않은 허용 줄은 실패로 알린다")
        void run_unusedAllowLine_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("scripts/public/allow.txt"), "phone | nowhere/* | * | 쓰이지 않는다\n");

            // When
            Result result = scan(root, DEFAULT);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("쓰이지 않은 허용 줄(지우세요): phone | nowhere/*", "쓰이지 않은 허용 줄 1개");
        }

        @Test
        @DisplayName("--rule이면 다른 규칙의 쓰이지 않은 허용 줄은 알리지 않는다")
        void run_ruleOption_ignoresOtherUnusedAllowLines(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.writeString(root.resolve("scripts/public/allow.txt"), "phone | nowhere/* | * | 쓰이지 않는다\n");

            // When
            Result result = scan(root, new CheckLeaksCommand.Options(false, false, false, "email", null));

            // Then
            assertThat(result.code()).isZero();
        }
    }

    @Nested
    @DisplayName("private-path 테스트")
    class PrivatePathTest {

        @Test
        @DisplayName("내부 저장소가 아니면 추적하는 내부 문서 폴더의 파일을 찾는다(줄 번호 0)")
        void scan_internalDocsInPublicRepo_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);

            // When
            Result result = scan(root, DEFAULT, false);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("private-path: 2곳", "  internal-docs/design/note.md:0",
                    "  internal-docs/forbidden-words.txt:0");
        }

        @Test
        @DisplayName("내부 저장소에서는 내부 문서 폴더를 보지 않지만 사전 검증 코드와 내부 문서 저장소 폴더는 본다")
        void scan_internalRepo_checksOtherPrivatePaths(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);
            Files.createDirectories(root.resolve("spikes"));
            Files.writeString(root.resolve("spikes/a.txt"), "사전 검증\n");
            Files.createDirectories(root.resolve("kasl-internal/design"));
            Files.writeString(root.resolve("kasl-internal/design/b.md"), "내부 문서\n");

            // When
            Result result = scan(root, DEFAULT, true);

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.out()).contains("private-path: 2곳", "  spikes/a.txt:0", "  kasl-internal/design/b.md:0")
                    .doesNotContain("internal-docs/design/note.md:0");
        }

        @Test
        @DisplayName("--commits면 지금 트리에서 지운 내부 문서도 범위의 커밋이 더했으면 찾고, 범위 밖의 커밋은 보지 않는다")
        void scan_commitsTouchingPrivatePath_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = TestGit.init(temp.resolve("repo"));
            Files.createDirectories(root.resolve("scripts/public"));
            Files.writeString(root.resolve("scripts/public/allow.txt"), "# 허용 목록\n");
            // 공개 커밋 #1처럼 공개하지 않는 경로 목록은 있고 그 경로는 없다(금지 단어 규칙은 해당 없음)
            Files.writeString(root.resolve("scripts/public/exclude.txt"), "internal-docs/\n");
            Files.writeString(root.resolve("readme.md"), "공개하는 파일\n");
            TestGit.commitAll(root, "첫 커밋");
            Files.createDirectories(root.resolve("internal-docs"));
            Files.writeString(root.resolve("internal-docs/plan-notes.md"), "내부 계획\n");
            TestGit.commitAll(root, "내부 문서를 잘못 넣음");
            Files.delete(root.resolve("internal-docs/plan-notes.md"));
            TestGit.commitAll(root, "지움");

            // When
            Result tree = scan(root, DEFAULT, false);
            Result range = scan(root, new CheckLeaksCommand.Options(false, false, false, null, "HEAD~2..HEAD"),
                    false);
            Result lastOnly = scan(root, new CheckLeaksCommand.Options(false, false, false, Rules.PRIVATE_PATH,
                    "HEAD~1..HEAD"), false);
            Result before = scan(root, new CheckLeaksCommand.Options(false, false, false, null, "HEAD~2"), false);

            // Then
            assertThat(tree.code()).isZero();
            assertThat(range.code()).isEqualTo(1);
            assertThat(range.out()).contains("private-path: 1곳", "  internal-docs/plan-notes.md:0");
            assertThat(lastOnly.code()).isEqualTo(1);
            assertThat(lastOnly.out()).contains("  internal-docs/plan-notes.md:0");
            assertThat(before.code()).isZero();
        }

        @Test
        @DisplayName("--commits의 범위를 풀지 못하면 통과하지 않고 멈춘다")
        void scan_unknownRange_fails(@TempDir Path temp) throws IOException {
            // Given
            Path root = createRepo(temp);

            // When / Then
            assertThatThrownBy(() -> scan(root, new CheckLeaksCommand.Options(false, false, false, null,
                    "nosuch..HEAD"), true)).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("커밋 범위를 풀지 못했습니다");
        }

        @Test
        @DisplayName("내부 저장소의 첫 커밋이 없는 저장소(공개 저장소, 커밋이 없는 저장소)는 내부 저장소가 아니다")
        void internalRepo_otherHistory_false(@TempDir Path temp) throws IOException {
            // Given
            Path empty = TestGit.init(temp.resolve("empty"));
            Path other = TestGit.init(temp.resolve("other"));
            Files.writeString(other.resolve("a.txt"), "a\n");
            TestGit.commitAll(other, "첫 커밋");

            // When
            boolean emptyInternal = CheckLeaksCommand.internalRepo(empty);
            boolean otherInternal = CheckLeaksCommand.internalRepo(other);

            // Then
            assertThat(emptyInternal).isFalse();
            assertThat(otherInternal).isFalse();
        }
    }

    @Nested
    @DisplayName("loadAllow 테스트")
    class LoadAllowTest {

        @Test
        @DisplayName("private-path는 허용 목록에 적을 수 없다")
        void loadAllow_privatePath_fails() {
            // When / Then
            assertThatThrownBy(() -> CheckLeaksCommand.loadAllow(List.of("private-path | internal-docs/* | * | 이유")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("허용 목록에 적을 수 없습니다");
        }

        @Test
        @DisplayName("근거가 없거나 모르는 규칙이면 줄을 읽을 수 없다고 멈춘다")
        void loadAllow_missingReason_fails() {
            // When / Then
            assertThatThrownBy(() -> CheckLeaksCommand.loadAllow(List.of("phone | x | *")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("줄을 읽을 수 없습니다");
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("옵션 이름의 앞부분만 준 것과 --rule=<규칙>을 받는다")
        void parse_abbreviationsAndEquals_accepted() {
            // Given
            PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

            // When
            CheckLeaksCommand.Options options = CheckLeaksCommand.parse(List.of("--with", "--list", "--rule=phone"),
                    sink);

            // Then
            assertThat(options).isEqualTo(new CheckLeaksCommand.Options(false, true, true, "phone", null));
        }

        @Test
        @DisplayName("--require-gitleaks는 gitleaks 옵션으로 받고, 앞부분만 줘도 받는다")
        void parse_requireGitleaks_accepted() {
            // Given
            PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

            // When
            CheckLeaksCommand.Options full = CheckLeaksCommand.parse(List.of("--require-gitleaks"), sink);
            CheckLeaksCommand.Options prefix = CheckLeaksCommand.parse(List.of("--req"), sink);

            // Then
            assertThat(full).isEqualTo(new CheckLeaksCommand.Options(true, false, false, null, null));
            assertThat(prefix).isEqualTo(full);
        }

        @Test
        @DisplayName("--commits <범위>와 --commits=<범위>를 받고, -로 시작하거나 빈칸이 든 범위는 사용법 오류(2)다")
        void parse_commits_acceptedAndValidated() {
            // Given
            PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

            // When
            CheckLeaksCommand.Options spaced = CheckLeaksCommand.parse(List.of("--commits", "origin/main..HEAD"), sink);
            CheckLeaksCommand.Options equals = CheckLeaksCommand.parse(List.of("--commits=origin/main..HEAD"), sink);

            // Then
            assertThat(spaced).isEqualTo(new CheckLeaksCommand.Options(false, false, false, null, "origin/main..HEAD"));
            assertThat(equals).isEqualTo(spaced);
            for (List<String> bad : List.of(List.of("--commits=--all"), List.of("--commits=a b"),
                    List.of("--commits"), List.of("--commits", "--all"))) {
                assertThatThrownBy(() -> CheckLeaksCommand.parse(bad, sink)).isInstanceOf(DevToolException.class)
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(2);
            }
        }

        @Test
        @DisplayName("모르는 규칙은 사용법 오류(2)다")
        void parse_unknownRule_usageError() {
            // Given
            PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

            // When / Then
            assertThatThrownBy(() -> CheckLeaksCommand.parse(List.of("--rule", "bogus"), sink))
                    .isInstanceOf(DevToolException.class)
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Glob.matches 테스트")
    class MatchesTest {

        @Test
        @DisplayName("fnmatch처럼 *는 /도 넘고, ?는 한 글자, [!…]는 부정 집합이다")
        void matches_fnmatchRules_crossesSlash() {
            // When / Then
            assertThat(Glob.matches("backend/*/src/test/*", "backend/a/b/src/test/x/y.java")).isTrue();
            assertThat(Glob.matches("src/ne?.txt", "src/net.txt")).isTrue();
            assertThat(Glob.matches("src/[!ab]*.md", "src/a.md")).isFalse();
            assertThat(Glob.matches("src/[ab]*.md", "src/b.md")).isTrue();
            assertThat(Glob.matches("x[", "x[")).isTrue();
        }
    }
}
