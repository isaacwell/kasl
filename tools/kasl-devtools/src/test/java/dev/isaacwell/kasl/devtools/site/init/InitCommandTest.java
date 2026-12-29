package dev.isaacwell.kasl.devtools.site.init;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.site.SiteFixture;
import dev.isaacwell.kasl.newsite.SiteGenerator;
import dev.isaacwell.kasl.newsite.SiteRequest;
import dev.isaacwell.kasl.newsite.SiteWriter;

/** 관리자 주소와 첫 관리자 아이디 없이 만든 사이트(자리 표시가 남은 모양)를 채운다. */
class InitCommandTest {

    private static Path createSkeleton(Path root) throws Exception {
        Map<String, String> answers = new LinkedHashMap<>(SiteRequest.SAMPLE_CHOICES);
        answers.putAll(Map.of("site_code", "church", "site_name", "교회", "site_domain", "church.example.org",
                "media_domain", "media.church.example.org", "package_name", "kr.or.church", "legal_organization_type",
                "nonprofit", "legal_processor_name", "재단법인 교회"));
        SiteRequest request = SiteRequest.of(answers, "0.1.0", null);
        SiteWriter.write(root, SiteGenerator.generate(request));
        return root;
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("자리 표시를 채우고, 두 번째에는 할 일이 없다고 알린다")
        void run_skeleton_fillsOnce(@TempDir Path dir) throws Exception {
            // Given
            Path root = createSkeleton(dir);
            ByteArrayOutputStream first = new ByteArrayOutputStream();
            ByteArrayOutputStream second = new ByteArrayOutputStream();

            // When
            int code = new InitCommand().run(SiteFixture.createContext(root, first),
                    List.of("--set", "admin_username=owner-church"));
            int again = new InitCommand().run(SiteFixture.createContext(root, second), List.of());

            // Then
            assertThat(code).isZero();
            assertThat(first.toString(StandardCharsets.UTF_8)).contains(
                    "관리자 주소와 첫 관리자 아이디를 채웠습니다: backend/src/main/resources/application.yaml");
            assertThat(Files.readString(root.resolve("backend/src/main/resources/application.yaml")))
                    .contains("bootstrap-username: \"owner-church\"")
                    .containsPattern("path: /mgr-[0-9a-f]{24}");
            assertThat(again).isZero();
            assertThat(second.toString(StandardCharsets.UTF_8)).contains("채울 자리가 없습니다");
        }

        @Test
        @DisplayName("틀린 값은 4, 모르는 이름은 2다")
        void run_invalid_exitCodes(@TempDir Path dir) throws Exception {
            // Given
            Path root = createSkeleton(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> new InitCommand().run(SiteFixture.createContext(root, out),
                    List.of("--set", "admin_username=admin"))).isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(4));
            assertThatThrownBy(() -> new InitCommand().run(SiteFixture.createContext(root, out),
                    List.of("--set", "site_code=x"))).isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(2));
        }
    }
}
