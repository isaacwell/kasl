package dev.isaacwell.kasl.repotools.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.site.samples.NewFeature;
import dev.isaacwell.kasl.newsite.SiteQuestions;
import dev.isaacwell.kasl.repotools.RepoTree;

/**
 * {@code ./kasl new feature}가 거부하는 공개 주소의 목록({@link NewFeature#MODULE_PUBLIC_PATHS}와
 * {@link SiteQuestions#RESERVED_ADMIN_PATHS})이 코어 프론트 패키지의 공개 주소 상수와 어긋나지 않는지 본다. 모듈에 공개 화면을 더하면 이 테스트가 목록을 고치게 한다.
 */
class NewFeaturePathsTest {

    /** 공개 화면의 주소 상수: {@code export const BOARD_PATH = '/boards/:slug';}. */
    private static final Pattern PATH_CONSTANT = Pattern.compile(
            "export const [A-Z_]*PATH = '/([a-z0-9-]+)[^']*';");

    @Test
    @DisplayName("코어 프론트 패키지의 공개 주소 상수의 첫 구간이 모두 new feature가 거부하는 목록에 있다")
    void publicPathConstants_coveredByReservedLists() throws IOException {
        // Given
        Path source = Path.of("../../frontend/packages/kasl/src")
                .toAbsolutePath()
                .normalize();
        Set<String> found = new TreeSet<>();
        // 만든 파일(generated)은 걷는 사이 다시 만들어질 수 있어 들어가지 않는다
        List<Path> files = RepoTree.files(source, Set.of("generated"))
                .stream()
                .filter(path -> {
                    String name = path.toString()
                            .replace('\\', '/');
                    return (name.endsWith(".ts") || name.endsWith(".tsx")) && !name.contains("/admin/")
                            && !name.contains(".test.");
                })
                .toList();

        // When
        for (Path file : files) {
            Matcher matcher = PATH_CONSTANT.matcher(Files.readString(file, StandardCharsets.UTF_8));
            while (matcher.find()) {
                if (!matcher.group(1)
                        .equals("api")) {
                    found.add(matcher.group(1));
                }
            }
        }
        List<String> missing = new ArrayList<>();
        for (String segment : found) {
            if (!SiteQuestions.RESERVED_ADMIN_PATHS.contains(segment) && !NewFeature.MODULE_PUBLIC_PATHS.contains(
                    segment)) {
                missing.add(segment);
            }
        }

        // Then
        assertThat(found).contains("boards", "copyright", "member", "privacy", "form-reply");
        assertThat(missing).as("NewFeature.MODULE_PUBLIC_PATHS에 더할 공개 주소")
                .isEmpty();
    }
}
