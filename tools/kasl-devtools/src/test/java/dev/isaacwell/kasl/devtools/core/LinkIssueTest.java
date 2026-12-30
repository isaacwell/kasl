package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 일회용 링크 발급({@link LinkIssue}). 링크와 토큰이 기록에 남지 않아야 한다. */
class LinkIssueTest {

    private static final String BASE = "http://localhost:18600";

    /** 실제 토큰처럼 긴 base64url 글자. */
    private static final String TOKEN = "a9_-".repeat(11);

    @TempDir
    private Path dir;

    /** 그 글을 표준 출력에 찍고 그 코드로 끝나는 명령으로 발급한다. */
    private List<String> issue(int exitCode, String output) throws IOException {
        Path file = dir.resolve("output.txt");
        Files.writeString(file, output, StandardCharsets.UTF_8);
        return LinkIssue.run(Proc.of(Helper.command("print-exit", Integer.toString(exitCode), file.toString())),
                LinkIssue.setupLink(BASE), log());
    }

    private Path log() {
        return dir.resolve("issue-reset-link.log");
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("발급하면 줄 첫머리의 그 주소의 링크만 모으고, 출력은 기록에 남기지 않는다")
        void run_issued_returnsLinksWithoutLogging() throws IOException {
            // When
            List<String> links = issue(0, "설정 링크:\n" + BASE + "/e2e-admin/setup#" + TOKEN + " 만료 30분\n  " + BASE
                    + "/x#y\n" + BASE + "/nohash\nhttp://localhost:186000/a#b\n");

            // Then
            assertThat(links).containsExactly(BASE + "/e2e-admin/setup#" + TOKEN);
            assertThat(log()).isEmptyFile();
        }

        @Test
        @DisplayName("시작하지 못하면 표준 출력의 오류를 기록에 남긴다")
        void run_startFails_keepsReason() throws IOException {
            // When
            List<String> links = issue(1,
                    "Parameter 0 of constructor in org.example.site.VisitController required a bean "
                            + "of type 'dev.isaacwell.kasl.web.ClientIpResolver' that could not be found.\n");

            // Then
            assertThat(links).isEmpty();
            assertThat(log()).content()
                    .contains("org.example.site.VisitController", "dev.isaacwell.kasl.web.ClientIpResolver");
        }

        @Test
        @DisplayName("링크를 찍은 뒤 실패하면 링크를 돌려주지 않고, 기록에는 토큰을 가려 주소와 오류만 남긴다")
        void run_failsAfterPrintingLink_masksToken() throws IOException {
            // When
            List<String> links = issue(1, BASE + "/e2e-admin/setup#" + TOKEN + "\n링크: <" + BASE + "/e2e-admin/setup#"
                    + TOKEN + ">\nERROR 저장하지 못했습니다: token=" + TOKEN + "\n");

            // Then
            assertThat(links).isEmpty();
            assertThat(log()).content()
                    .doesNotContain(TOKEN)
                    .doesNotContain(TOKEN.substring(0, 12))
                    .contains(BASE + "/e2e-admin/setup#(가림)", "ERROR 저장하지 못했습니다");
        }

        @Test
        @DisplayName("끝났지만 링크의 모양이 다르면 실패로 보고 가린 출력을 남긴다")
        void run_unexpectedLink_masksToken() throws IOException {
            // When
            List<String> links = issue(0, "https://www.example.org/admin/setup#" + TOKEN + "\n");

            // Then
            assertThat(links).isEmpty();
            assertThat(log()).content()
                    .doesNotContain(TOKEN)
                    .contains("https://www.example.org/admin/setup#(가림)");
        }
    }

    @Nested
    @DisplayName("masked 테스트")
    class MaskedTest {

        @Test
        @DisplayName("#token=…의 짧은 값도 따로 적힌 곳까지 가리고, 주소의 짧은 조각은 그 주소에서만 가린다")
        void masked_namedToken_masksValueEverywhere() {
            // When
            String masked = LinkIssue.masked(BASE + "/setup#token=example-token\n값 example-token\n" + BASE
                    + "/x#top top\n");

            // Then
            assertThat(masked).isEqualTo(BASE + "/setup#(가림)\n값 (가림)\n" + BASE + "/x#(가림) top\n");
        }
    }
}
