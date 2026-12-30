package dev.isaacwell.kasl.devtools.site.samples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.site.SiteFixture;

class NewFeatureTest {

    private static SiteInfo createSite(boolean comment, boolean member, List<String> locales) {
        return new SiteInfo("kr.or.church", "SiteApplication", locales, comment, member, 4);
    }

    private static String file(NewFeature.Plan plan, String path) {
        String text = plan.files()
                .get(path);
        if (text == null) {
            throw new AssertionError("파일이 없습니다: " + path + " (있는 것: " + plan.files()
                    .keySet() + ")");
        }
        return text;
    }

    @Nested
    @DisplayName("FeatureNames 테스트")
    class FeatureNamesTest {

        @Test
        @DisplayName("붙임표 이름에서 여섯 형태(붙임표, 밑줄, 파스칼, 카멜, 패키지, 대문자 상수)를 만든다")
        void of_kebabName_derivesAllForms() {
            // When
            FeatureNames names = FeatureNames.of("staff-member");

            // Then
            assertThat(names).isEqualTo(new FeatureNames("staff-member", "staff_member", "StaffMember", "staffMember",
                    "staffmember", "STAFF_MEMBER"));
        }

        @Test
        @DisplayName("대문자·밑줄·숫자로 시작, 견본의 이름, 자바 예약어, 너무 긴 이름은 사용법 오류다")
        void of_badNames_rejected() {
            for (String bad : List.of("Notice", "staff_member", "1st", "-notice", "notice-", "example-news", "new",
                    "a".repeat(41))) {
                assertThatThrownBy(() -> FeatureNames.of(bad)).as(bad)
                        .isInstanceOf(DevToolException.class);
            }
        }

        @Test
        @DisplayName("자바 예약어인 패키지·변수 형태와 자바스크립트 예약어인 변수 형태는 거부하고, YAML 낱말과 예약어가 든 여러 낱말 이름은 받는다")
        void of_reservedForms_rejected() {
            for (String bad : List.of("delete", "function", "export", "typeof", "internal", "class", "in-stance-of")) {
                assertThatThrownBy(() -> FeatureNames.of(bad)).as(bad)
                        .isInstanceOf(DevToolException.class);
            }
            for (String good : List.of("type-of", "on", "yes", "notice", "is-new")) {
                assertThat(FeatureNames.of(good)
                        .kebab()).as(good)
                        .isEqualTo(good);
            }
        }

        @Test
        @DisplayName("견본 이름이 든 식별자를 바꾼 결과가 그 파일이 가져오는 이름과 겹치면 쓸 수 없다고 알린다(body·publish-status·image-description, 이름 그대로인 page)")
        void unavailable_importCollisions() {
            // Given
            SampleBundle bundle = SampleBundle.bundled();

            // Then
            assertThat(NewFeature.unavailable(bundle, FeatureType.PAGE, FeatureNames.of("body"), List.of("ko")))
                    .contains("BodyRequest");
            assertThat(NewFeature.unavailable(bundle, FeatureType.POST, FeatureNames.of("publish-status"), List.of(
                    "ko"))).contains("PublishStatus");
            assertThat(NewFeature.unavailable(bundle, FeatureType.ORDERED, FeatureNames.of("image-description"),
                    List.of("ko"))).contains("ImageDescription");
            assertThat(NewFeature.unavailable(bundle, FeatureType.POST, FeatureNames.of("page"), List.of("ko")))
                    .contains("Page");
            assertThat(NewFeature.unavailable(bundle, FeatureType.POST, FeatureNames.of("notice"), List.of("ko",
                    "en"))).isNull();
        }

        @Test
        @DisplayName("공개 주소가 코어·템플릿·선택 모듈의 주소나 언어 접두어와 같으면 쓸 수 없다고 알린다")
        void unavailable_reservedPublicPaths() {
            // Given
            SampleBundle bundle = SampleBundle.bundled();

            // Then
            assertThat(NewFeature.unavailable(bundle, FeatureType.ORDERED, FeatureNames.of("about"), List.of("ko")))
                    .contains("/about");
            assertThat(NewFeature.unavailable(bundle, FeatureType.PAGE, FeatureNames.of("privacy"), List.of("ko")))
                    .contains("/privacy");
            assertThat(NewFeature.unavailable(bundle, FeatureType.POST, FeatureNames.of("board"), List.of("ko")))
                    .contains("/boards");
            assertThat(NewFeature.unavailable(bundle, FeatureType.PAGE, FeatureNames.of("copyright"), List.of("ko")))
                    .contains("/copyright");
            assertThat(NewFeature.unavailable(bundle, FeatureType.PAGE, FeatureNames.of("member"), List.of("ko")))
                    .contains("/member");
            assertThat(NewFeature.unavailable(bundle, FeatureType.PAGE, FeatureNames.of("en"), List.of("ko", "en")))
                    .contains("언어 접두어");
            assertThat(NewFeature.unavailable(bundle, FeatureType.PAGE, FeatureNames.of("en"), List.of("ko")))
                    .isNull();
        }
    }

    @Nested
    @DisplayName("rename 테스트")
    class RenameTest {

        @Test
        @DisplayName("견본 이름의 모든 형태와 데모의 패키지·시작 클래스를 바꾸고, 복수형의 s는 남긴다")
        void rename_allForms_replaced() {
            // Given
            String text = """
                    package org.example.demo.examplepost;
                    import org.example.demo.DemoApplication;
                    class ExamplePostService { ExamplePost examplePost; }
                    static final String EXAMPLE_POSTS_PATH = "/example-posts";
                    @Table(name = "example_post") site.example-post.title""";

            // When
            String renamed = NewFeature.rename(text, FeatureType.POST.sample(), FeatureNames.of("staff-member"),
                    createSite(true, true, List.of("ko")));

            // Then
            assertThat(renamed).isEqualTo("""
                    package kr.or.church.staffmember;
                    import kr.or.church.SiteApplication;
                    class StaffMemberService { StaffMember staffMember; }
                    static final String STAFF_MEMBERS_PATH = "/staff-members";
                    @Table(name = "staff_member") site.staff-member.title""");
        }
    }

    @Nested
    @DisplayName("plan 테스트")
    class PlanTest {

        @Test
        @DisplayName("세 유형 모두 견본 이름이 남지 않고, 스키마 변경 파일은 사이트의 다음 번호이며, 경로가 새 이름과 사이트 패키지로 바뀐다")
        void plan_allTypes_noLeftovers() {
            for (FeatureType type : FeatureType.values()) {
                // When
                NewFeature.Plan plan = NewFeature.plan(SampleBundle.bundled(), type, FeatureNames.of("staff-member"),
                        createSite(true, true, List.of("ko", "en")), false);

                // Then
                assertThat(plan.notes()).as(type.option())
                        .noneMatch(note -> note.contains("샘플의 이름이 남았습니다"));
                assertThat(plan.files()
                        .values()).as(type.option())
                        .noneMatch(text -> text.contains("견본") || text.contains("# Sample "));
                assertThat(plan.migration()).isEqualTo(
                        "backend/src/main/resources/db/site/V4__staff_member.sql");
                assertThat(file(plan, plan.migration())).contains("site.staff_member");
                assertThat(plan.files()
                        .keySet()).as(type.option())
                        .contains("backend/src/main/java/kr/or/church/staffmember/StaffMemberFeature.java",
                                "backend/src/main/java/kr/or/church/staffmember/package-info.java",
                                "backend/src/main/resources/messages/site/staff-member.properties",
                                "backend/src/main/resources/messages/site/staff-member_en.properties",
                                "frontend/src/features/staff-member/index.ts",
                                "frontend/src/features/staff-member/messages.ts",
                                "frontend/src/features/staff-member/admin/index.ts",
                                "frontend/test/staff-member.test.tsx", NewFeature.FIXTURES)
                        .allMatch(path -> !path.toLowerCase(Locale.ROOT)
                                .contains("example"));
                assertThat(plan.files()
                        .keySet()).anyMatch(path -> path.startsWith("backend/src/test/java/kr/or/church/staffmember/"));
                assertThat(file(plan, "backend/src/main/java/kr/or/church/staffmember/StaffMemberFeature.java"))
                        .startsWith("package kr.or.church.staffmember;");
                assertThat(file(plan, "frontend/src/features/staff-member/messages.ts")).contains("koStaffMember",
                        "'site.staff-member.");
                assertThat(file(plan, "frontend/test/staff-member.test.tsx")).contains(
                        "from '../src/features/staff-member/admin/index.ts'");
                assertThat(plan.sitePatterns()).allMatch(pattern -> pattern.startsWith("/staff-member"));
            }
        }

        @Test
        @DisplayName("게시물형은 샘플에만 있는 항목(행사 날짜와 장소)을 함께 복사했다고 알리고, 다른 유형은 알리지 않는다")
        void plan_sampleFields_notedForPost() {
            for (FeatureType type : FeatureType.values()) {
                // When
                NewFeature.Plan plan = NewFeature.plan(SampleBundle.bundled(), type, FeatureNames.of("staff-member"),
                        createSite(false, false, List.of("ko")), false);

                // Then
                assertThat(plan.notes()).as(type.option())
                        .filteredOn(note -> note.startsWith("샘플에만 있는 항목"))
                        .hasSize(type == FeatureType.POST ? 1 : 0)
                        .allSatisfy(note -> assertThat(note).contains("startsOn, endsOn, venue", "recipes/post.md"));
            }
        }

        @Test
        @DisplayName("견본의 글(메뉴 이름 등)이 남은 문구 파일과 화면 테스트를 유형마다 한 줄로 알린다")
        void plan_sampleTexts_noted() {
            for (FeatureType type : FeatureType.values()) {
                // When
                NewFeature.Plan plan = NewFeature.plan(SampleBundle.bundled(), type, FeatureNames.of("staff-member"),
                        createSite(false, false, List.of("ko")), false);

                // Then
                assertThat(plan.notes()).as(type.option())
                        .filteredOn(note -> note.startsWith("샘플의 글이 남았습니다"))
                        .singleElement()
                        .asString()
                        .contains(type.sampleTexts()
                                .getFirst(), "backend/src/main/resources/messages/site/staff-member.properties",
                                "frontend/src/features/staff-member/messages.ts",
                                "frontend/test/staff-member.test.tsx")
                        .doesNotContain("StaffMemberService.java");
            }
        }

        @Test
        @DisplayName("새 기능의 이름이 견본의 글과 같아도(greeting) 이름이 든 자바 파일은 견본의 글이 남은 파일로 알리지 않는다")
        void plan_nameEqualsSampleText_javaFilesNotNoted() {
            // When
            NewFeature.Plan plan = NewFeature.plan(SampleBundle.bundled(), FeatureType.PAGE,
                    FeatureNames.of("greeting"),
                    createSite(false, false, List.of("ko")), false);

            // Then
            assertThat(plan.notes()).filteredOn(note -> note.startsWith("샘플의 글이 남았습니다"))
                    .singleElement()
                    .asString()
                    .contains("frontend/src/features/greeting/messages.ts")
                    .doesNotContain(".java");
        }

        @Test
        @DisplayName("견본이 맡는 공개 주소의 패턴은 견본의 공개 라우트에 그대로 있다")
        void plan_sitePatterns_matchSampleRoutes() {
            for (FeatureType type : FeatureType.values()) {
                String index = new String(SampleBundle.bundled()
                        .files()
                        .get("frontend/src/features/" + type.sample()
                                .kebab() + "/index.ts"),
                        StandardCharsets.UTF_8);
                String api = new String(SampleBundle.bundled()
                        .files()
                        .get("frontend/src/features/" + type.sample()
                                .kebab() + "/api.ts"),
                        StandardCharsets.UTF_8);
                for (String pattern : type.sitePatterns()) {
                    assertThat(index + api).as(pattern)
                            .contains(pattern.replace("/:id", "")
                                    .replace("/:tag", ""));
                }
            }
        }

        @Test
        @DisplayName("댓글 모듈이 없으면 게시물형의 댓글 연결과 그 테스트를 빼고, 켠 언어가 아니면 그 언어의 문구 파일을 뺀다")
        void plan_noCommentModuleKoreanOnly_dropsCommentFilesAndEnglish() {
            // When
            NewFeature.Plan plan = NewFeature.plan(SampleBundle.bundled(), FeatureType.POST, FeatureNames.of("notice"),
                    createSite(false, false, List.of("ko")), true);

            // Then
            assertThat(plan.files()
                    .keySet()).noneMatch(path -> path.contains("Comment"))
                    .doesNotContain("backend/src/main/resources/messages/site/notice_en.properties",
                            NewFeature.FIXTURES)
                    .contains("backend/src/main/resources/messages/site/notice.properties");
            assertThat(plan.files()
                    .values()).noneMatch(text -> text.contains("dev.isaacwell.kasl.comment."));
            assertThat(plan.notes()).anyMatch(note -> note.contains("NoticeComments.java") || note.contains(
                    "ExamplePostComments.java"));
        }

        @Test
        @DisplayName("댓글 모듈은 있고 회원 모듈이 없으면 댓글의 기본값을 비회원만(GUESTS)으로 바꾼다")
        void plan_commentWithoutMember_guestsOnly() {
            // When
            NewFeature.Plan plan = NewFeature.plan(SampleBundle.bundled(), FeatureType.POST, FeatureNames.of("notice"),
                    createSite(true, false, List.of("ko")), true);

            // Then
            assertThat(file(plan, "backend/src/main/java/kr/or/church/notice/NoticeComments.java")).contains(
                    "CommentAudience.GUESTS")
                    .doesNotContain("CommentAudience.BOTH");
        }

        @Test
        @DisplayName("견본에서 댓글 모듈의 패키지나 댓글 계약 테스트를 쓰는 파일은 유형의 댓글 파일 목록과 같다")
        void plan_commentFiles_matchSamplesUsingCommentModule() {
            for (FeatureType type : FeatureType.values()) {
                String flat = type.sample()
                        .flat();
                List<String> using = SampleBundle.bundled()
                        .files()
                        .entrySet()
                        .stream()
                        .filter(entry -> entry.getKey()
                                .contains("/" + flat + "/"))
                        .filter(entry -> {
                            String text = new String(entry.getValue(), StandardCharsets.UTF_8);
                            return text.contains("dev.isaacwell.kasl.comment.") || text.contains(
                                    "CommentTargetContractTest");
                        })
                        .map(entry -> entry.getKey()
                                .substring(entry.getKey()
                                        .lastIndexOf('/') + 1))
                        .toList();
                assertThat(using).as(type.option())
                        .containsExactlyInAnyOrderElementsOf(type.commentFiles());
            }
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("밑줄로 시작하는 낱말이 든 패키지(숫자로 시작하는 도메인에서 만든 kr._2026expo)의 사이트에서도 기능을 그 패키지 아래에 만든다")
        void run_underscorePackage_createsUnderPackage(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir, "kr._2026expo");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new NewFeatureCommand().run(SiteFixture.createContext(root, out), List.of("notice", "--type",
                    "post"));

            // Then
            assertThat(code).as(out.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("샘플의 이름이 남았습니다");
            assertThat(root.resolve("backend/src/main/java/kr/_2026expo/notice/NoticeService.java")).content()
                    .startsWith("package kr._2026expo.notice;");
        }

        @Test
        @DisplayName("새 사이트에서 기능을 만들고 할 일을 알리며, 같은 이름으로 다시 하면 아무것도 쓰지 않고 거부한다")
        void run_newSite_createsThenRejectsDuplicate(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream again = new ByteArrayOutputStream();

            // When
            int code = new NewFeatureCommand().run(SiteFixture.createContext(root, out), List.of("notice", "--type",
                    "post"));
            String before = Files.readString(root.resolve("frontend/src/features/notice/index.ts"));
            int second = new NewFeatureCommand().run(SiteFixture.createContext(root, again), List.of("notice",
                    "--type=ordered"));

            // Then
            assertThat(code).as(out.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("새 기능 notice을(를) 만들었습니다",
                    "import notice from './features/notice/index.ts'", "import { koNotice } from",
                    "'/notices', '/notices/:id'", "댓글 모듈(kasl-comment)을 사용하지 않아")
                    .doesNotContain("샘플의 이름이 남았습니다");
            assertThat(root.resolve("backend/src/main/resources/db/site/V1__notice.sql")).exists();
            assertThat(root.resolve("backend/src/main/java/kr/or/church/notice/NoticeService.java")).exists();
            assertThat(root.resolve(NewFeature.FIXTURES)).exists();
            assertThat(second).isEqualTo(1);
            assertThat(again.toString(StandardCharsets.UTF_8)).contains("이미 있는 이름입니다",
                    "frontend/src/features/notice/ (기능의 폴더)", "V1__notice.sql");
            assertThat(Files.readString(root.resolve("frontend/src/features/notice/index.ts"))).isEqualTo(before);
            assertThat(root.resolve("backend/src/main/resources/db/site/V2__notice.sql")).doesNotExist();
        }

        @Test
        @DisplayName("다른 이름이라도 그 테이블을 이미 만드는 스키마 변경 파일이 있으면 거부하고, 다음 번호는 가장 큰 번호 + 1이다")
        void run_tableTaken_rejected(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path migrations = root.resolve(SiteInfo.MIGRATIONS);
            Files.writeString(migrations.resolve("V7__people.sql"), "CREATE TABLE site.staff (id bigint);\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new NewFeatureCommand().run(SiteFixture.createContext(root, out), List.of("staff", "--type",
                    "page"));

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("V7__people.sql (테이블 site.staff을(를) 이미 다룹니다)");
            assertThat(SiteInfo.read(root)
                    .nextMigration()).isEqualTo(8);
        }

        @Test
        @DisplayName("쓰다가 실패하면 이번에 만든 파일과 폴더를 지우고, 먼저 있던 폴더와 파일은 남긴다")
        void write_failsMidway_removesCreated(@TempDir Path dir) throws Exception {
            // Given
            Files.createDirectories(dir.resolve("kept"));
            Files.writeString(dir.resolve("kept/old.txt"), "먼저 있던 파일");
            Files.writeString(dir.resolve("blocker"), "폴더 자리를 막는 파일");
            Map<String, String> files = new LinkedHashMap<>();
            files.put("kept/new/a.txt", "a");
            files.put("fresh/deep/b.txt", "b");
            files.put("blocker/c.txt", "c");
            NewFeature.Plan plan = new NewFeature.Plan(files, "fresh/deep/b.txt", List.of(), List.of());

            // When / Then
            assertThatThrownBy(() -> NewFeatureCommand.write(dir, plan)).isInstanceOf(IOException.class);
            assertThat(dir.resolve("kept/old.txt")).hasContent("먼저 있던 파일");
            assertThat(dir.resolve("kept/new")).doesNotExist();
            assertThat(dir.resolve("fresh")).doesNotExist();
            assertThat(dir.resolve("blocker")).isRegularFile();
        }

        @Test
        @DisplayName("쓰는 자리에 그 사이에 파일이 생겼으면 덮어쓰지 않고 실패하고, 이번에 만든 것만 지운다")
        void write_targetAppeared_keepsItAndRemovesCreated(@TempDir Path dir) throws Exception {
            // Given
            Files.createDirectories(dir.resolve("feature"));
            Files.writeString(dir.resolve("feature/taken.txt"), "다른 사람이 만든 파일");
            Map<String, String> files = new LinkedHashMap<>();
            files.put("feature/a.txt", "a");
            files.put("feature/taken.txt", "새 내용");
            NewFeature.Plan plan = new NewFeature.Plan(files, "feature/a.txt", List.of(), List.of());

            // When / Then
            assertThatThrownBy(() -> NewFeatureCommand.write(dir, plan)).isInstanceOf(IOException.class);
            assertThat(dir.resolve("feature/taken.txt")).hasContent("다른 사람이 만든 파일");
            assertThat(dir.resolve("feature/a.txt")).doesNotExist();
            assertThat(dir.resolve("feature")).isDirectory();
        }

        @Test
        @DisplayName("이름이나 유형이 없거나 모르는 유형이면 사용법 오류다")
        void parse_badArgs_usage() {
            for (List<String> args : List.of(List.<String>of(), List.of("notice"), List.of("--type", "post"),
                    List.of("notice", "--type", "board"), List.of("notice", "--type", "post", "extra"))) {
                assertThatThrownBy(() -> NewFeatureCommand.parse(args)).as(args.toString())
                        .isInstanceOf(DevToolException.class);
            }
        }
    }

    @Nested
    @DisplayName("SiteInfo 테스트")
    class SiteInfoTest {

        @Test
        @DisplayName("새 사이트의 패키지, 시작 클래스, 언어, 꺼진 선택 모듈, 첫 스키마 변경 번호 1을 읽는다")
        void read_newSite_facts(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);

            // When
            SiteInfo site = SiteInfo.read(root);

            // Then
            assertThat(site).isEqualTo(new SiteInfo("kr.or.church", "SiteApplication", List.of("ko"), false, false,
                    1));
        }

        @Test
        @DisplayName("주석이 아닌 의존성 줄만 켠 모듈로 보고, 언어 목록의 따옴표를 뗀다")
        void hasModuleAndLocales_parse() {
            assertThat(SiteInfo.hasModule("    // implementation(\"dev.isaacwell.kasl:kasl-comment\")\n",
                    "kasl-comment")).isFalse();
            assertThat(SiteInfo.hasModule("    implementation(\"dev.isaacwell.kasl:kasl-comment\")\n",
                    "kasl-comment")).isTrue();
            assertThat(SiteInfo.locales("kasl:\n  i18n:\n    locales: [ko, \"en\"]\n")).containsExactly("ko", "en");
            assertThat(SiteInfo.nextMigration(List.of("README.md", "V3__a.sql", "V10__b.sql"))).isEqualTo(11);
        }

        @Test
        @DisplayName("줄 목록의 언어, 버전·다른 설정·카탈로그로 적은 모듈 의존성을 읽고, 패키지 모양이 아닌 group은 거부한다")
        void parse_otherNotations() {
            assertThat(SiteInfo.locales("kasl:\n  i18n:\n    locales:\n      - ko\n      - \"en\"\n    other: 1\n"))
                    .containsExactly("ko", "en");
            assertThat(SiteInfo.hasModule("    implementation(\"dev.isaacwell.kasl:kasl-comment:0.1.0\")\n",
                    "kasl-comment")).isTrue();
            assertThat(SiteInfo.hasModule("    api(\"dev.isaacwell.kasl:kasl-member\")\n", "kasl-member")).isTrue();
            assertThat(SiteInfo.hasModule("    implementation(libs.kasl.comment)\n", "kasl-comment")).isTrue();
            assertThat(SiteInfo.hasModule("    implementation(\"dev.isaacwell.kasl:kasl-comment-extra\")\n",
                    "kasl-comment")).isFalse();
            assertThat(SiteInfo.validPackage("kr.or.church")).isTrue();
            assertThat(SiteInfo.validPackage("kr._2026expo")).isTrue();
            assertThat(SiteInfo.validPackage("no.example")).isTrue();
            assertThat(SiteInfo.validPackage("church")).isTrue();
            for (String bad : List.of("Kr.Church", "kr..church", "kr.or.class", "kr-or.church", "", "org.example.class",
                    "kr.1church", "org._.site", "org.con.site", "dev.isaacwell.kasl.site", "java.site")) {
                assertThat(SiteInfo.validPackage(bad)).as(bad)
                        .isFalse();
            }
        }

        @Test
        @DisplayName("하위 폴더의 스키마 변경 파일과 V5_1__·V5.1__ 같은 버전도 정수부로 세어 다음 번호가 겹치지 않는다")
        void nextMigration_subfoldersAndDottedVersions(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path migrations = root.resolve(SiteInfo.MIGRATIONS);
            Files.createDirectories(migrations.resolve("extra"));
            Files.writeString(migrations.resolve("extra/V5_1__fix.sql"), "SELECT 1;\n");
            Files.writeString(migrations.resolve("V3.2__more.sql"), "SELECT 1;\n");

            // When
            SiteInfo site = SiteInfo.read(root);

            // Then
            assertThat(SiteInfo.migrationNames(root)).contains("extra/V5_1__fix.sql");
            assertThat(site.nextMigration()).isEqualTo(6);
        }
    }

    @Nested
    @DisplayName("SamplesCommand 테스트")
    class SamplesTest {

        @Test
        @DisplayName("견본을 사이트 안의 build/kasl-samples/에 꺼내고, 다시 하면 있던 것을 지우고 덮어쓴다")
        void extract_twice_overwrites(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path target = root.resolve(SamplesCommand.TARGET);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new SamplesCommand().run(SiteFixture.createContext(root, out), List.of());
            Files.writeString(target.resolve("leftover.txt"), "지울 것");
            Files.writeString(target.resolve("frontend/test/fixtures.tsx"), "고친 것");
            int count = SamplesCommand.extract(root, SampleBundle.bundled());

            // Then
            assertThat(code).isZero();
            assertThat(count).isEqualTo(SampleBundle.bundled()
                    .files()
                    .size());
            assertThat(target.resolve("backend/src/main/java/org/example/demo/examplepost/ExamplePostFeature.java"))
                    .exists();
            assertThat(target.resolve("frontend/src/features/example-post/index.ts")).exists();
            assertThat(target.resolve("leftover.txt")).doesNotExist();
            assertThat(Files.readString(target.resolve("frontend/test/fixtures.tsx"))).isNotEqualTo("고친 것");
            assertThat(target.resolve("frontend/src/generated/site-api.ts")).doesNotExist();
        }

        @Test
        @DisplayName("꺼낼 폴더 밖을 가리키는 경로는 거부한다")
        void extract_escapingPath_rejected(@TempDir Path dir) {
            // Given
            SampleBundle bundle = new SampleBundle(Map.of("../outside.txt", new byte[]{1}));

            // When, Then
            assertThatThrownBy(() -> SamplesCommand.extract(dir, bundle)).isInstanceOf(DevToolException.class);
            assertThat(dir.resolveSibling("outside.txt")).doesNotExist();
        }
    }
}
