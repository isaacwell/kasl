package dev.isaacwell.kasl.repotools.devimages;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.DevImages;
import dev.isaacwell.kasl.devtools.core.EnvFile;

/**
 * 개발 이미지 목록(kasl-devtools의 {@code kasl/dev-images.env})이 권장 인프라의 운영 이미지 목록(서버 도구 번들의
 * {@code infra/server/deploy/images.env})과 같은 버전·다이제스트인지 본다. 개발 PC와 운영의 DB·imaging 버전이 어긋나지 않게 한다. 개발용 메일 수신(mailpit)은
 * 개발 목록에만 있다.
 */
class DevImagesTest {

    private static final Pattern PLAYWRIGHT_PIN = Pattern.compile("\"@playwright/test\": \"([^\"]+)\"");

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    private static Path productionImages() {
        return repoRoot().resolve("infra/server/deploy/images.env");
    }

    /** package.json(또는 그 템플릿 파일)에 적힌 {@code "@playwright/test": "<버전>"}을 모두. */
    private static List<String> playwrightPins(String relative) throws IOException {
        Matcher matcher = PLAYWRIGHT_PIN
                .matcher(Files.readString(repoRoot().resolve(relative), StandardCharsets.UTF_8));
        List<String> pins = new ArrayList<>();
        while (matcher.find()) {
            pins.add(matcher.group(1));
        }
        return pins;
    }

    @Nested
    @DisplayName("bundled 테스트")
    class BundledTest {

        @Test
        @DisplayName("DB·imaging 이미지가 운영 이미지 목록과 같고, 개발용 메일 이미지는 운영 목록에 없다")
        void bundled_images_matchProductionList() {
            // Given
            EnvFile production = EnvFile.read(productionImages());

            // When
            EnvFile dev = DevImages.bundled();

            // Then
            for (String key : List.of("IMAGE_DB", "IMAGE_IMAGING")) {
                assertThat(dev.require(key)).as(key)
                        .isEqualTo(production.require(key));
            }
            assertThat(dev.require("IMAGE_DEV_MAIL")).startsWith("docker.io/axllent/mailpit:");
            assertThat(production.get("IMAGE_DEV_MAIL")).isNull();
        }

        @Test
        @DisplayName("브라우저 이미지의 Playwright 버전은 코어·설정 패키지·데모·새 사이트 템플릿의 @playwright/test 버전과 같다(다르면 E2E가 브라우저에 붙지 못한다)")
        void bundled_browserImage_matchesPlaywrightPins() throws IOException {
            // Given
            String pinned = BrowserContainer.version();

            // When
            List<String> pins = new ArrayList<>();
            for (String file : List.of("frontend/packages/kasl/package.json",
                    "frontend/packages/kasl-config/package.json",
                    "examples/demo-site/frontend/package.json",
                    "tools/kasl-new-site/src/main/site-template/frontend/package.json.tmpl")) {
                pins.addAll(playwrightPins(file));
            }

            // Then
            assertThat(pins).isNotEmpty()
                    .containsOnly(pinned);
            assertThat(BrowserContainer.image()).startsWith("mcr.microsoft.com/playwright:v" + pinned + "-")
                    .contains("@sha256:");
        }
    }

    @Nested
    @DisplayName("설명서 PDF의 파생 이미지 테스트")
    class ManualImagesTest {

        @Test
        @DisplayName("설명서용 브라우저 이미지(한글 글꼴·한국어 UI)의 기반은 IMAGE_BROWSERS와 같은 버전·다이제스트다(Playwright를 올릴 때 함께 바꾼다)")
        void manualBrowser_base_matchesBrowserImage() throws IOException {
            // Given
            String containerfile = Files.readString(
                    repoRoot().resolve("tools/kasl-repo-tools/src/main/manual-browser/Containerfile"),
                    StandardCharsets.UTF_8);

            // When
            Matcher from = Pattern.compile("(?m)^FROM\\s+(\\S+)")
                    .matcher(containerfile);

            // Then
            assertThat(from.find()).isTrue();
            assertThat(from.group(1)).isEqualTo(DevImages.bundled()
                    .require("IMAGE_BROWSERS"));
        }
    }
}
