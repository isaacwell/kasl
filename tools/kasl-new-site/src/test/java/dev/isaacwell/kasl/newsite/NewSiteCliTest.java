package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.newsite.text.GuideText;

/** 명령줄의 종료 코드와 만든 폴더. git은 부르지 않는다(--no-git). */
class NewSiteCliTest {

    /** 묻지 않는 실행에 꼭 주는 기관의 법적 성격의 답, 보관 기간과 이유, CI. 기본값이 없다. */
    private static final List<String> RETENTION = List.of("--set", "ci=github", "--set",
            "legal_child_protection=none", "--set", "legal_sensitive_membership=no", "--set",
            "legal_telecom_business=no", "--set", "legal_damage_guarantee=below", "--set", "legal_ciso=not-provider",
            "--set",
            "legal_records_retention_years=3", "--set",
            "legal_records_retention_reason=분쟁에 답하기 위해", "--set", "legal_request_documents_retention_months=later",
            "--set", "legal_review_records_retention_years=3", "--set",
            "legal_review_records_retention_reason=이행을 보이기 위해");

    private static final List<String> REQUIRED = Stream.concat(Stream.of("--set", "site_code=church", "--set",
            "site_domain=example.org", "--set", "legal_organization_type=nonprofit", "--set",
            "legal_processor_name=데모교회", "--yes", "--no-git"), RETENTION.stream())
            .toList();

    private static Map<String, String> createAnswers() {
        Map<String, String> answers = new LinkedHashMap<>(SiteRequest.SAMPLE_CHOICES);
        answers.put("site_code", "a1");
        answers.put("site_domain", "a.org");
        answers.put("legal_organization_type", "nonprofit");
        answers.put("legal_processor_name", "에이");
        return answers;
    }

    /** 인자 뒤에 보관 기간과 이유를 붙인다. */
    private static List<String> withRetention(List<String> args) {
        List<String> all = new ArrayList<>(args);
        all.addAll(RETENTION);
        return all;
    }

    private static NewSiteCli createCli(Path cwd, String stdin, ByteArrayOutputStream out, ByteArrayOutputStream err) {
        return new NewSiteCli(new ByteArrayInputStream(stdin.getBytes(StandardCharsets.UTF_8)),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8),
                cwd, NewSiteCli.BeforeWrite.NONE, "UTF-8", StandardCharsets.UTF_8);
    }

    private static List<String> args(String target, String... extra) {
        List<String> args = new ArrayList<>();
        args.add(target);
        args.addAll(REQUIRED);
        args.addAll(List.of(extra));
        return args;
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("값을 주고 --yes면 묻지 않고 만들며, 비밀 값은 이 PC에서 채운다")
        void run_validValues_createsSite(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err).run(args("site", "--kasl-repo", "repo", "--npm-dir", "npm"),
                    "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            Path site = cwd.resolve("site");
            String yaml = Files.readString(site.resolve("backend/src/main/resources/application.yaml"));
            assertThat(yaml).doesNotContain("KASL-INIT")
                    .containsPattern("path: /mgr-[0-9a-f]{24}");
            assertThat(Files.readString(site.resolve("gradle.properties"))).contains("kaslVersion=0.9.0",
                    "kaslInfra=recommended", "kaslRepo=" + cwd.resolve("repo")
                            .toUri());
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("deploy/site.conf를 만들었습니다",
                    "./kasl ops check site-conf", "./kasl ops add server <별칭>",
                    "Java 패키지: org.example.church (도메인에서 만들었습니다)", "개발용 도메인에서 패키지를 만들었습니다");
            assertThat(Files.readString(site.resolve("gradle.properties"))).contains("group=org.example.church\n");
            assertThat(site.resolve("deploy/site.conf")).exists();
            assertThat(Files.readString(site.resolve("frontend/package.json")))
                    .contains("file:" + cwd.resolve("npm")
                            .toString()
                            .replace('\\', '/') + "/isaacwell-kasl-0.9.0.tgz");
            // repo-walk-allowed: 이 테스트의 임시 폴더에 만든 사이트
            try (Stream<Path> all = Files.walk(site)) {
                assertThat(all.filter(Files::isRegularFile)
                        .count()).isEqualTo(SiteGenerator
                                .generate(SiteRequest.of(
                                        SiteQuestions.resolve(createAnswers(), null),
                                        "0.9.0", null))
                                .size());
            }
            PosixFileAttributeView view = Files.getFileAttributeView(site.resolve("gradlew"),
                    PosixFileAttributeView.class);
            if (view != null) {
                assertThat(view.readAttributes()
                        .permissions()).contains(PosixFilePermission.OWNER_EXECUTE);
            }
        }

        @Test
        @DisplayName("--set package_name으로 준 패키지는 도메인에서 만들지 않고 그대로 쓰며 만든 패키지 안내도 찍지 않는다")
        void run_packageNameGiven_usesItWithoutDeriving(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err).run(args("site", "--set", "package_name=kr.or.church"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(cwd.resolve("site/backend/src/main/java/kr/or/church/SiteApplication.java")).exists();
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("Java 패키지:");
        }

        @Test
        @DisplayName("도메인에서 패키지를 만들 수 없으면(IP 주소 모양) 사이트를 만들지 않고 값 검증 오류(4)로 --set package_name을 안내한다")
        void run_ipDomain_invalidWithOverrideHint(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err).run(args("site", "--set", "site_domain=203.0.113.1"), "0.9.0");

            // Then
            assertThat(code).isEqualTo(NewSiteException.INVALID);
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("IP 주소 모양", "--set package_name=");
            assertThat(cwd.resolve("site")).doesNotExist();
        }

        @Test
        @DisplayName("물으면 표준 입력의 답을 쓴다")
        void run_interactive_readsAnswers(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            String stdin = """
                    church
                    데모 교회
                    church.example.org

                    /mgr-church
                    owner-church

                    github
                    ko,en
                    system
                    nonprofit
                    재단법인 데모교회
                    none
                    no
                    no
                    below
                    designate
                    """;

            // When
            int code = createCli(cwd, stdin, out, err).run(List.of("site", "--no-git"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            Path site = cwd.resolve("site");
            assertThat(Files.readString(site.resolve("backend/src/main/resources/application.yaml")))
                    .contains("path: /mgr-church", "\"owner-church\"", "base-url: https://media.church.example.org",
                            "processor-name: \"재단법인 데모교회\"", "backup-retention-days: 60", "locales: [ko, en]\n",
                            "dark: \"system\"\n");
            assertThat(site.resolve("backend/src/main/resources/messages/site_en.properties")).exists();
            assertThat(site.resolve("deploy/site.conf")).content()
                    .contains("SITE=church\n");
            assertThat(site.resolve("backend/src/main/java/org/example/church/SiteApplication.java")).exists();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("Java 패키지: org.example.church (도메인에서 만들었습니다)")
                    .doesNotContain("package_name [");
        }

        @Test
        @DisplayName("표준 입력이 MS949(한국어 Windows 콘솔)이면 그 문자셋으로 읽어 한글 답이 깨지지 않는다")
        void run_interactiveMs949Input_readsKorean(@TempDir Path cwd) throws IOException {
            // Given
            Charset ms949 = Charset.forName("MS949");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            String stdin = """
                    church
                    데모 교회
                    example.org




                    github


                    nonprofit
                    재단법인 데모교회
                    none
                    no
                    no
                    below
                    designate
                    """;
            NewSiteCli cli = new NewSiteCli(new ByteArrayInputStream(stdin.getBytes(ms949)),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8),
                    cwd, NewSiteCli.BeforeWrite.NONE, "MS949", ms949);

            // When
            int code = cli.run(List.of("site", "--no-git"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(cwd.resolve("site/README.md"))).startsWith("# 데모 교회\n");
            assertThat(Files.readString(cwd.resolve("site/backend/src/main/resources/application.yaml")))
                    .contains("processor-name: \"재단법인 데모교회\"");
        }

        @Test
        @DisplayName("infra=none이면 kaslInfra=none을 적고, 다음 할 일로 infra 명령 대신 운영 환경 조건 문서를 알린다")
        void run_infraNone_guidesEnvironment(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err).run(args("site", "--set", "infra=none", "--set",
                    "legal_backup_retention_days=30"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(cwd.resolve("site/gradle.properties"))).contains("\nkaslInfra=none\n");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("kaslInfra=none", "docs/environment/README.md")
                    .doesNotContain("site-conf");
            assertThat(cwd.resolve("site/deploy")).doesNotExist();
        }

        @Test
        @DisplayName("ci=none이면 kaslCi=none을 적고 CI 파일을 만들지 않으며, 다음 할 일로 push 전 ./kasl check all을 알린다")
        void run_ciNone_guidesCheckAll(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err).run(args("site", "--set", "ci=none"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(cwd.resolve("site/gradle.properties"))).contains("\nkaslCi=none\n");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("kaslCi=none", "./kasl check all");
            assertThat(cwd.resolve("site/.github")).doesNotExist();
            assertThat(cwd.resolve("site/.forgejo")).doesNotExist();
        }

        @Test
        @DisplayName("답변 파일을 읽고 --set이 이긴다")
        void run_answersFile_setWins(@TempDir Path cwd) throws IOException {
            // Given
            Files.writeString(cwd.resolve("answers.txt"),
                    "# 답\r\nsite_code=church\r\nsite_domain=example.org\r\nsite_name=파일 이름\r\nlegal_organization_type=commercial\r\nlegal_processor_name=파일상회\r\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err)
                    .run(withRetention(List.of("site", "--answers", "answers.txt", "--set",
                            "site_name=명령 이름", "--yes", "--no-git")), "0.9.0");

            // Then
            assertThat(code).isZero();
            assertThat(Files.readString(cwd.resolve("site/README.md"))).startsWith("# 명령 이름\n");
        }

        @Test
        @DisplayName("명령줄 인코딩이 UTF-8이 아니면(Windows MS949) '?'가 든 --set 값은 바뀌었을 수 있어 값 검증 오류(4)이고 답변 파일을 안내한다")
        void run_questionMarkWithNonUtf8Arguments_invalid(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            NewSiteCli cli = new NewSiteCli(new ByteArrayInputStream(new byte[0]),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8),
                    cwd, NewSiteCli.BeforeWrite.NONE, "MS949", StandardCharsets.UTF_8);

            // When
            int question = cli.run(args("site", "--set", "site_name=폭?없음"), "0.9.0");
            int replacement = cli.run(args("site", "--set=site_name=폭\uFFFD없음"), "0.9.0");

            // Then
            assertThat(question).isEqualTo(4);
            assertThat(replacement).isEqualTo(4);
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("--set site_name의 값에 '?'가 있습니다", "MS949",
                    "--answers <파일>");
            assertThat(cwd.resolve("site")).doesNotExist();
        }

        @Test
        @DisplayName("명령줄 인코딩이 UTF-8이 아니어도 한글 --set 값과 답변 파일의 '?'는 받는다")
        void run_nonUtf8ArgumentsWithoutQuestionMark_creates(@TempDir Path cwd) throws IOException {
            // Given
            Files.writeString(cwd.resolve("answers.txt"), "site_name=무엇이 궁금하세요?\n", StandardCharsets.UTF_8);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            NewSiteCli cli = new NewSiteCli(new ByteArrayInputStream(new byte[0]),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8),
                    cwd, NewSiteCli.BeforeWrite.NONE, "MS949", StandardCharsets.UTF_8);

            // When
            int code = cli.run(args("site", "--answers", "answers.txt"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(cwd.resolve("site/README.md"))).startsWith("# 무엇이 궁금하세요?\n");
        }

        @Test
        @DisplayName("명령줄 인코딩이 UTF-8이면 '?'가 든 --set 값도 받는다")
        void run_questionMarkWithUtf8Arguments_creates(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            NewSiteCli cli = new NewSiteCli(new ByteArrayInputStream(new byte[0]),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8),
                    cwd, NewSiteCli.BeforeWrite.NONE, "UTF-8", StandardCharsets.UTF_8);

            // When
            int code = cli.run(args("site", "--set", "site_name=무엇이 궁금하세요?"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(cwd.resolve("site/README.md"))).startsWith("# 무엇이 궁금하세요?\n");
        }

        @Test
        @DisplayName("종료 코드: 사용법 2, 값 검증 4, 비어 있지 않은 폴더 1")
        void run_errors_exitCodes(@TempDir Path cwd) throws IOException {
            // Given
            Files.createDirectories(cwd.resolve("full"));
            Files.writeString(cwd.resolve("full/x"), "x");
            ByteArrayOutputStream sink = new ByteArrayOutputStream();

            // When, Then
            assertThat(createCli(cwd, "", sink, sink).run(List.of(), "0.9.0")).isEqualTo(2);
            assertThat(createCli(cwd, "", sink, sink).run(args("a", "--bogus"), "0.9.0")).isEqualTo(2);
            assertThat(createCli(cwd, "", sink, sink).run(List.of("a", "--set", "site_code=church", "--yes"), "0.9.0"))
                    .isEqualTo(2);
            assertThat(createCli(cwd, "", sink, sink).run(args("a", "--set", "kasl_version=1.0.0"), "0.9.0"))
                    .isEqualTo(2);
            assertThat(createCli(cwd, "", sink, sink).run(args("a", "--set", "site_code=class"), "0.9.0")).isEqualTo(4);
            assertThat(createCli(cwd, "", sink, sink).run(args("a", "--set", "infra=external"), "0.9.0")).isEqualTo(4);
            assertThat(createCli(cwd, "", sink, sink).run(args("full"), "0.9.0")).isEqualTo(1);
            assertThat(cwd.resolve("a")).doesNotExist();
        }

        @Test
        @DisplayName("--yes인데 기관의 법적 성격의 답이 없으면 일곱 질문을 한 번에 모두 알리고 아무것도 쓰지 않고 사용법 오류(2)로 멈춘다")
        void run_yesWithoutOrganizationType_usage(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "", out, err).run(List.of("site", "--set", "site_code=church", "--set",
                    "site_domain=example.org", "--yes", "--no-git"), "0.9.0");

            // Then
            assertThat(code).isEqualTo(2);
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("legal_organization_type",
                    "legal_child_protection", "legal_sensitive_membership", "legal_telecom_business",
                    "legal_damage_guarantee", "legal_ciso", "legal_preventive_measure_operator");
            assertThat(cwd.resolve("site")).doesNotExist();
        }

        @Test
        @DisplayName("--answers-template은 폴더 없이 모든 질문의 답변 파일 견본을 UTF-8로 쓰고, 있는 파일은 덮어쓰지 않는다(1)")
        void run_answersTemplate_writesOnceWithoutTarget(@TempDir Path cwd) throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int first = createCli(cwd, "", out, err).run(List.of("--answers-template", "answers.txt"), "0.9.0");
            int second = createCli(cwd, "", out, err).run(List.of("--answers-template", "answers.txt"), "0.9.0");

            // Then
            assertThat(first).isZero();
            assertThat(Files.readString(cwd.resolve("answers.txt"), StandardCharsets.UTF_8))
                    .isEqualTo(SiteQuestions.answersTemplate());
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("답변 파일 견본을 만들었습니다");
            assertThat(second).isEqualTo(1);
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("덮어쓰지 않습니다");
        }

        @Test
        @DisplayName("--answers-template을 폴더나 다른 인자와 함께 주면 사용법 오류(2)이고 아무것도 만들지 않는다")
        void run_answersTemplateWithOtherArgs_usage(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream sink = new ByteArrayOutputStream();

            // When
            int withFolder = createCli(cwd, "", sink, sink).run(List.of("site", "--answers-template", "a.txt"),
                    "0.9.0");
            int withYes = createCli(cwd, "", sink, sink).run(List.of("--answers-template", "a.txt", "--yes"), "0.9.0");

            // Then
            assertThat(withFolder).isEqualTo(2);
            assertThat(withYes).isEqualTo(2);
            assertThat(cwd.resolve("a.txt")).doesNotExist();
            assertThat(cwd.resolve("site")).doesNotExist();
        }

        @Test
        @DisplayName("대화형에서 질문 4에 no로 답하면 질문 7을 묻지 않은 까닭을 화면에 한 줄로 알린다")
        void run_interactiveTelecomNo_printsSkippedQuestion7(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = createCli(cwd, "\n".repeat(40), out, err)
                    .run(List.of("site", "--set", "site_code=church", "--set",
                            "site_domain=example.org", "--set", "legal_organization_type=commercial", "--set",
                            "legal_processor_name=예시상회", "--set", "legal_child_protection=none", "--set",
                            "legal_sensitive_membership=no", "--set", "legal_telecom_business=no", "--set",
                            "legal_damage_guarantee=below", "--set", "legal_ciso=designate", "--set", "ci=github",
                            "--no-git"), "0.9.0");

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n")).contains(
                    GuideText.fold(LegalQuestionTexts.PREVENTIVE_MEASURE_SKIPPED), "기관의 법적 성격으로 선택한 답\n",
                    "  1 기관의 종류            commercial\n", "공개 전에 고객과 확인하고")
                    .doesNotContain("[기관의 법적 성격 7/7] 사전조치의무사업자인가요?");
        }

        @Test
        @DisplayName("물을 때 기관의 종류를 비우면 다시 묻고, 입력이 끝나면 만들지 않는다")
        void run_interactiveWithoutOrganizationType_stops(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            String stdin = "church\n\nexample.org\n\n\n\n\ngithub\n\n\n\n\n";

            // When
            int code = createCli(cwd, stdin, out, err).run(List.of("site", "--no-git"), "0.9.0");

            // Then
            assertThat(code).isEqualTo(2);
            assertThat(err.toString(StandardCharsets.UTF_8))
                    .contains("값이 필요합니다", "legal_organization_type", "입력이 끝나 답하지 않은 값",
                            GuideText.fold("모든 질문의 설명·값·기본값을 답변 파일 견본으로 받으려면 --answers-template <파일>"))
                    .doesNotContain("--yes 없이");
            assertThat(cwd.resolve("site")).doesNotExist();
        }

        @Test
        @DisplayName("--set으로 public을 주면 묻지 않든(--yes) 묻든 근거를 안내하고 준비도 쓰기도 하지 않고 값 검증 오류(4)로 멈춘다")
        void run_setPublic_stopsWithoutWriting(@TempDir Path cwd) {
            for (boolean yes : List.of(true, false)) {
                // Given
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ByteArrayOutputStream err = new ByteArrayOutputStream();
                List<String> calls = new ArrayList<>();
                List<String> args = new ArrayList<>(withRetention(List.of("site", "--set", "site_code=church", "--set",
                        "site_domain=example.org", "--set", "legal_organization_type=public", "--set",
                        "legal_processor_name=데모교회", "--no-git")));
                if (yes) {
                    args.add("--yes");
                }

                // When
                int code = new NewSiteCli(new ByteArrayInputStream(new byte[0]), new PrintStream(out, true,
                        StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8), cwd, () -> {
                            calls.add("prepare");
                            return 0;
                        }).run(args, "0.9.0");

                // Then
                assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                        .isEqualTo(4);
                assertThat(err.toString(StandardCharsets.UTF_8)).containsIgnoringWhitespaces(
                        "KASL의 지원 대상이 아니어서 사이트를 만들지 않고",
                        "https://www.egovframe.go.kr/", "https://www.krds.go.kr/", "제27조 ①", "시행령 제3조");
                assertThat(err.toString(StandardCharsets.UTF_8)).doesNotContain("그래도 계속");
                assertThat(calls).isEmpty();
                assertThat(cwd.resolve("site")).doesNotExist();
            }
        }

        @Test
        @DisplayName("물을 때 public을 고르면 근거를 안내하고 계속할지 묻지 않고 그 자리에서 멈추며 아무것도 쓰지 않는다")
        void run_interactivePublic_stopsWithoutWriting(@TempDir Path cwd) {
            // Given
            String answers = "church\n\nexample.org\n\n\n\n\ngithub\n\n\n\npublic\n데모교회\n";
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            List<String> calls = new ArrayList<>();

            // When
            int code = new NewSiteCli(new ByteArrayInputStream(answers.getBytes(StandardCharsets.UTF_8)),
                    new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true,
                            StandardCharsets.UTF_8),
                    cwd, () -> {
                        calls.add("prepare");
                        return 0;
                    }).run(List.of("site", "--no-git"), "0.9.0");

            // Then
            assertThat(code).isEqualTo(4);
            assertThat(out.toString(StandardCharsets.UTF_8)).containsIgnoringWhitespaces("왜 묻나요?", "시행령 제3조")
                    .doesNotContain("legal_processor_name", "그래도 계속");
            assertThat(err.toString(StandardCharsets.UTF_8)).containsIgnoringWhitespaces(
                    "KASL의 지원 대상이 아니어서 사이트를 만들지 않고",
                    "https://www.krds.go.kr/", "제27조 ①");
            assertThat(calls).isEmpty();
            assertThat(cwd.resolve("site")).doesNotExist();
        }
    }

    @Nested
    @DisplayName("쓰기 전 준비 테스트")
    class BeforeWriteTest {

        @Test
        @DisplayName("질문을 마친 뒤 준비를 돌리고, 준비가 채울 폴더는 \"아직 없습니다\"를 알리지 않는다")
        void run_beforeWrite_runsAfterQuestionsWithoutNotice(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            List<String> calls = new ArrayList<>();
            NewSiteCli.BeforeWrite prepare = new NewSiteCli.BeforeWrite() {
                @Override
                public int run() {
                    calls.add("prepare");
                    return 0;
                }

                @Override
                public boolean fills(Path dir) {
                    return true;
                }
            };

            // When
            int code = new NewSiteCli(new ByteArrayInputStream(new byte[0]), new PrintStream(out, true,
                    StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8), cwd, prepare).run(args(
                            "site", "--kasl-repo", "repo", "--npm-dir", "npm"), "0.9.0");

            // Then
            assertThat(code).as(err.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(calls).containsExactly("prepare");
            assertThat(err.toString(StandardCharsets.UTF_8)).doesNotContain("아직 없습니다");
            assertThat(cwd.resolve("site/gradle.properties")).exists();
        }

        @Test
        @DisplayName("준비가 실패하면 사이트를 쓰지 않고 그 종료 코드로 끝낸다")
        void run_beforeWriteFails_writesNothing(@TempDir Path cwd) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            int code = new NewSiteCli(new ByteArrayInputStream(new byte[0]), new PrintStream(out, true,
                    StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8), cwd, () -> 1).run(
                            args("site"), "0.9.0");

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(cwd.resolve("site")).doesNotExist();
        }
    }
}
