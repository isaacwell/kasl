package dev.isaacwell.kasl.repotools.overlaydemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.infra.site.InfraCommand;
import dev.isaacwell.kasl.repotools.newsite.RepoSiteTemplate;

class OverlayDemoTest {

    @Nested
    @DisplayName("dictionaryEntries 테스트")
    class DictionaryEntriesTest {

        @Test
        @DisplayName("사전의 항목을 키별로 읽는다: 여러 줄 항목은 이어 붙이고 주석·빈 줄에서 끊는다")
        void dictionaryEntries_dictionary_readsEntries() {
            // Given
            String text = """
                    const ko = defineMessages({
                      'site.name': '데모문화재단',
                      'site.long':
                        '두 줄',
                      // 주석

                      'site.other': 'x',
                    });
                    """;

            // When
            Map<String, String> entries = OverlayDemo.dictionaryEntries(text, "ko");

            // Then
            assertThat(entries).containsOnlyKeys("site.name", "site.long", "site.other")
                    .containsEntry("site.long", "  'site.long':\n    '두 줄',\n");
        }

        @Test
        @DisplayName("사전이 없으면 overlay-demo: 머리의 알림으로 멈춘다")
        void dictionaryEntries_missing_fails() {
            // When / Then
            assertThatThrownBy(() -> OverlayDemo.dictionaryEntries("x", "en"))
                    .isInstanceOf(DevToolException.class)
                    .hasMessage("overlay-demo: 사전 en을 찾지 못했습니다");
        }
    }

    @Nested
    @DisplayName("replaceOnce 테스트")
    class ReplaceOnceTest {

        @Test
        @DisplayName("고칠 글자가 한 번이 아니면 몇 번 나왔는지 알리고 멈춘다")
        void replaceOnce_notExactlyOnce_fails(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("a.txt");
            Files.writeString(file, "x x");

            // When / Then
            assertThatThrownBy(() -> OverlayDemo.replaceOnce(file, "x", "y"))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("있어야 하는 글자가 2번 나옵니다");
        }
    }

    @Nested
    @DisplayName("overlay 테스트")
    class OverlayTest {

        @Test
        @DisplayName("site.ts가 없으면 새 사이트 생성기로 만든 사이트가 아니라고 멈춘다")
        void overlay_notSite_fails(@TempDir Path dir) {
            // When / Then
            assertThatThrownBy(() -> OverlayDemo.overlay(dir, dir)).isInstanceOf(DevToolException.class)
                    .hasMessageStartingWith("overlay-demo: 새 사이트 생성기로 만든 사이트가 아닙니다");
        }

        @Test
        @DisplayName("기관 요청 서류를 지금 정하지 않은 사이트에 견본을 얹으면 신고 모듈이 들어오므로 서류 보관 기간을 채운다")
        void overlay_documentsLater_fillsDocumentsRetention(@TempDir Path dir) throws IOException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Path site = dir.resolve("site");
            RepoSiteTemplate.generate(root, site, RepoSiteTemplate.withSampleChoices(Map.of("site_code", "okcode",
                    "site_domain", "sample.example.org", "admin_path", "/mgr-okcode", "admin_username",
                    "owner-okcode", "legal_organization_type", "nonprofit", "legal_processor_name", "재단법인 견본")),
                    "0.0.0-test", null);
            Files.createDirectories(site.resolve(InfraCommand.MODULES_FILE)
                    .getParent());
            Files.writeString(site.resolve(InfraCommand.MODULES_FILE), "\n");

            // When
            OverlayDemo.overlay(site, root.resolve("examples/demo-site"));

            // Then
            assertThat(Files.readString(site.resolve("backend/src/main/resources/application.yaml"))).contains(
                    "\n    request-documents-retention-months: 6\n")
                    .doesNotContain("# request-documents-retention-months");
        }

        @Test
        @DisplayName("생성기로 만든 사이트에 견본을 얹으면 site.ts의 modules·features·routes·menu와 테스트의 패턴, 사전, 백엔드 파일과 모듈 의존성(게시판, 댓글)이 바뀐다")
        void overlay_generatedSite_registersInSiteTs(@TempDir Path dir) throws IOException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Path site = dir.resolve("site");
            RepoSiteTemplate.generate(root, site,
                    RepoSiteTemplate.withSampleChoices(Map.of("site_code", "okcode", "site_domain",
                            "okcode.example.org",
                            "admin_path", "/mgr-okcode", "admin_username", "owner-okcode", "legal_organization_type",
                            "nonprofit", "legal_processor_name", "재단법인 견본")),
                    "0.0.0-test",
                    null);
            // 실행 스크립트가 쓰는 선택 모듈 목록을 대신 만든다. 템플릿 사이트에는 선택 모듈이 없어 비어 있다
            Files.createDirectories(site.resolve(InfraCommand.MODULES_FILE)
                    .getParent());
            Files.writeString(site.resolve(InfraCommand.MODULES_FILE), "\n");

            // When
            String summary = OverlayDemo.overlay(site, root.resolve("examples/demo-site"));

            // Then
            assertThat(summary).contains("org.example.okcode", "선택 모듈 board moderation comment");
            try (Stream<Path> migrations = Files.list(site.resolve("backend/src/main/resources/db/site"))) {
                assertThat(migrations.map(path -> path.getFileName()
                        .toString())
                        .filter(name -> name.endsWith(".sql"))).as("견본마다의 V1을 사이트의 순서(db/site)로 옮깁니다")
                        .containsExactlyInAnyOrder("V1__example_post.sql", "V2__example_ordered.sql",
                                "V3__example_page.sql");
            }
            String siteTs = Files.readString(site.resolve("frontend/src/site.ts"));
            assertThat(siteTs).contains("modules: [board(), moderation(), comment()],",
                    "import { comment } from '@isaacwell/kasl/comment/site';",
                    "import { moderation } from '@isaacwell/kasl/moderation/site';",
                    "features: [examplePost, exampleOrdered, examplePage],",
                    "path: '/contact',", "path: '/',", "{ id: 'notice', board: 'notice' },", "  footer: { lines:");
            assertThat(Files.readString(site.resolve("backend/src/main/resources/application.yaml")))
                    .contains("\n  board:\n    boards:\n      - slug: notice\n", "\n      - slug: press\n",
                            "\n      - slug: library\n");
            assertThat(Files.readString(site.resolve("frontend/test/kasl.test.ts"))).contains("'/example-posts/:id',");
            assertThat(Files.readString(site.resolve("frontend/src/i18n.ts"))).contains(
                    "const en: Dictionary<typeof ko>",
                    "'site.home.title':", "'site.contact.title':",
                    "import { enExamplePost, koExamplePost } from './features/example-post/messages.ts';",
                    "mergeMessages(ko, koExamplePost, koExampleOrdered, koExamplePage)",
                    "en: mergeMessages(en, enExamplePost, enExampleOrdered, enExamplePage)")
                    .doesNotContain("'site.example-post.");
            assertThat(site.resolve("frontend/src/features/example-post/admin/index.ts")).exists();
            assertThat(site.resolve("frontend/src/features/example-post/messages.ts")).exists();
            // 회원 모듈 없이 댓글을 켜므로 견본 게시물의 댓글 기본값은 비회원만이다
            assertThat(Files.readString(site.resolve(
                    "backend/src/main/java/org/example/okcode/examplepost/ExamplePostComments.java"))).contains(
                            "CommentAudience.GUESTS,")
                    .doesNotContain("CommentAudience.BOTH");
            assertThat(Files.readString(site.resolve("backend/build.gradle.kts"))).contains(
                    "\n    implementation(\"dev.isaacwell.kasl:kasl-board\")\n",
                    "\n    implementation(\"dev.isaacwell.kasl:kasl-comment\")\n")
                    .doesNotContain("\n    implementation(\"dev.isaacwell.kasl:kasl-member\")\n");
            assertThat(Files.readString(site.resolve("deploy/site.conf"))).contains(
                    "\nMODULES=board moderation comment\n");
            // 실행 스크립트가 모듈 목록을 다시 쓰면 ops check site-conf가 통과한다. 견본이 더한 board·comment와 댓글에 딸려 오는
            // moderation이 플러그인이 쓰는 이름 순서로 들어간다
            Files.writeString(site.resolve(InfraCommand.MODULES_FILE), "board comment moderation\n");
            assertThat(InfraCommand.check(site, new PrintStream(OutputStream.nullOutputStream()))).isZero();
        }

        @Test
        @DisplayName("권장 인프라를 쓰지 않는 사이트(kaslInfra=none)에는 site.conf 없이 얹고 deploy/를 만들지 않는다")
        void overlay_noInfraSite_skipsSiteConf(@TempDir Path dir) throws IOException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Path site = dir.resolve("site");
            RepoSiteTemplate.generate(root, site,
                    RepoSiteTemplate.withSampleChoices(Map.of("site_code", "okcode", "site_domain",
                            "sample.example.org",
                            "admin_path", "/mgr-okcode", "admin_username", "owner-okcode", "legal_organization_type",
                            "nonprofit", "infra", "none", "legal_processor_name", "재단법인 견본",
                            "legal_backup_retention_days", "60")),
                    "0.0.0-test",
                    null);

            // When
            String summary = OverlayDemo.overlay(site, root.resolve("examples/demo-site"));

            // Then
            assertThat(summary).contains("kaslInfra=none");
            assertThat(Files.readString(site.resolve("frontend/src/site.ts")))
                    .contains("modules: [board(), moderation(), comment()],");
            assertThat(site.resolve("deploy")).doesNotExist();
        }

        @Test
        @DisplayName("권장 인프라 사이트에 site.conf가 없으면(지웠으면) 아무것도 고치지 않고 되살리는 법을 안내하며 멈춘다")
        void overlay_recommendedWithoutSiteConf_failsBeforeChanges(@TempDir Path dir) throws IOException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            Path site = dir.resolve("site");
            RepoSiteTemplate.generate(root, site,
                    RepoSiteTemplate.withSampleChoices(Map.of("site_code", "okcode", "site_domain",
                            "sample.example.org",
                            "admin_path", "/mgr-okcode", "admin_username", "owner-okcode", "legal_organization_type",
                            "nonprofit", "legal_processor_name", "재단법인 견본")),
                    "0.0.0-test",
                    null);
            Files.delete(site.resolve("deploy/site.conf"));
            String before = Files.readString(site.resolve("frontend/src/site.ts"));

            // When, Then
            assertThatThrownBy(() -> OverlayDemo.overlay(site, root.resolve("examples/demo-site")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("git restore deploy/site.conf");
            assertThat(Files.readString(site.resolve("frontend/src/site.ts"))).isEqualTo(before);
        }
    }
}
