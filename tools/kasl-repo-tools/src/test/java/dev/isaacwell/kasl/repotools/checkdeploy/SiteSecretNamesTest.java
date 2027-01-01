package dev.isaacwell.kasl.repotools.checkdeploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.infra.site.SiteSecrets;

/**
 * 사이트가 {@code SITE_SECRETS}로 앱에 연결할 수 없는 이름의 목록이 여러 곳에서 맞는지 본다. 서버가 쓰는 비밀 값에 새 접두어가 생겼는데 목록에 없으면 그 값을 앱에 연결할 수 있게 된다.
 */
class SiteSecretNamesTest {

    private static final Path ROOT = Path.of("../..");

    private static Set<String> firstParts(String text, Pattern pattern) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    @Test
    @DisplayName("서버의 비밀 값 목록과 유닛이 연결하는 이름의 첫 세그먼트는 모두 사이트가 쓸 수 없는 이름이다")
    void reserved_serverSecretNames_allCovered() throws IOException {
        // Given
        String tool = Files.readString(ROOT.resolve("infra/server/tools/kasl-secret"));
        String common = Files.readString(ROOT.resolve("infra/server/lib/common.sh"));
        StringBuilder units = new StringBuilder();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(ROOT.resolve("infra/server/deploy/quadlet"))) {
            for (Path file : files) {
                units.append(Files.readString(file));
            }
        }

        // When
        Set<String> listed = firstParts(tool, Pattern.compile("(?m)^ +\"([a-z0-9-]+)\\.[a-z0-9.-]+\\|"));
        Set<String> modules = firstParts(common, Pattern.compile("\"([a-z0-9-]+)\\.[a-z0-9.$_-]+\\|"));
        Set<String> mounted = firstParts(units.toString(), Pattern.compile("(?m)^Secret=@SITE@\\.([a-z0-9-]+)\\."));

        // Then
        assertThat(listed).contains("kasl", "spring", "db", "backup", "audit", "tunnel")
                .isSubsetOf(SiteSecrets.RESERVED);
        assertThat(modules).contains("kasl")
                .isSubsetOf(SiteSecrets.RESERVED);
        assertThat(mounted).contains("backup", "audit")
                .isSubsetOf(SiteSecrets.RESERVED);
    }

    @Test
    @DisplayName("쓸 수 없는 이름·개수·길이가 common.sh, SiteSecrets, site.conf 템플릿의 주석에서 같다")
    void reserved_everyCopy_same() throws IOException {
        // Given
        Path common = ROOT.resolve("infra/server/lib/common.sh");
        List<String> lines = Files.readAllLines(common);
        String template = Files
                .readString(ROOT.resolve("tools/kasl-new-site/src/main/site-template/deploy/site.conf.tmpl"));

        // When, Then
        assertThat(lines).contains("KASL_SITE_SECRETS_RESERVED=(" + String.join(" ", SiteSecrets.RESERVED) + ")",
                "KASL_SITE_SECRETS_MAX=" + SiteSecrets.MAX, "KASL_SITE_SECRETS_MAX_LENGTH=" + SiteSecrets.MAX_LENGTH);
        assertThat(template).contains("# " + String.join(". ", SiteSecrets.RESERVED) + ". 으로 시작하는 이름은 사용할 수 없다.");
    }
}
