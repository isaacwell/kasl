package dev.isaacwell.kasl.devtools.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 패키지의 리소스: Containerfile의 기반 이미지 읽기, 덮어쓰기, semgrep 규칙의 형식(규칙이 견본을 실제로 잡는지는 KASL 저장소의 check code가 본다). */
class ReleaseResourcesTest {

    private static final String SAMPLES = "semgrep-samples/";

    private static String sample(String name) throws IOException {
        try (InputStream in = ReleaseResourcesTest.class.getResourceAsStream(SAMPLES + name)) {
            if (in == null) {
                throw new IllegalStateException("견본이 없습니다: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Nested
    @DisplayName("baseImage 테스트")
    class BaseImageTest {

        @Test
        @DisplayName("플랫폼 옵션을 건너뛰고 첫 FROM의 이미지를 읽는다")
        void baseImage_withPlatform_skipsOption() {
            // When
            String base = ReleaseResources.baseImage("# x\nFROM --platform=linux/amd64 a/b:1@sha256:00 AS build\n");

            // Then
            assertThat(base).isEqualTo("a/b:1@sha256:00");
        }
    }

    @Nested
    @DisplayName("앱 Containerfile 테스트")
    class AppContainerfileTest {

        @Test
        @DisplayName("apt는 늘 고정한 스냅숏 시각을 쓰고(언제 빌드해도 같은 버전), 마지막 사용자는 10001이다")
        void containerfile_aptPinnedAndRunsAs10001() {
            // When
            String text = ReleaseResources.text(ReleaseResources.APP_CONTAINERFILE)
                    .replace("\\\n", " ");
            List<String> aptCalls = text.lines()
                    .filter(line -> line.startsWith("RUN "))
                    .flatMap(line -> Stream.of(line.split("&&", -1)))
                    .filter(command -> command.contains("apt-get"))
                    .toList();

            // Then
            assertThat(aptCalls).allSatisfy(command -> assertThat(command).contains(
                    "--snapshot \"${UBUNTU_SNAPSHOT}\""));
            assertThat(text.lines()
                    .filter(line -> line.startsWith("USER "))).last()
                    .isEqualTo("USER 10001:10001");
        }
    }

    @Nested
    @DisplayName("choose 테스트")
    class ChooseTest {

        @Test
        @DisplayName("사이트에 파일이 없으면 리소스를 꺼내 쓴다")
        void choose_noSiteFile_extractsResource(@TempDir Path root) throws IOException {
            // Given
            Path temp = root.resolve("temp");

            // When
            ReleaseResources.Choice choice = ReleaseResources.choose(root, ".squawk.toml", ReleaseResources.SQUAWK,
                    temp, System.err);

            // Then
            assertThat(choice.site()).isFalse();
            assertThat(Files.readString(choice.path())).contains("pg_version = \"18\"");
        }
    }

    @Nested
    @DisplayName("semgrep 규칙 테스트")
    class SemgrepRulesTest {

        @Test
        @DisplayName("규칙마다 id가 kasl-로 시작하고 ERROR이며 잡아야 할 견본이 있다")
        void rules_eachRule_hasSample() throws IOException {
            // Given
            String rules = ReleaseResources.text(ReleaseResources.SEMGREP);
            String samples = sample("Sample.java.txt") + sample("sample.tsx.txt");
            Matcher ids = Pattern.compile("(?m)^  - id: (\\S+)$")
                    .matcher(rules);

            // When
            Set<String> found = new HashSet<>();
            while (ids.find()) {
                found.add(ids.group(1));
            }

            // Then
            assertThat(found).hasSizeGreaterThanOrEqualTo(8)
                    .allSatisfy(id -> {
                        assertThat(id).startsWith("kasl-");
                        assertThat(samples).contains("ruleid: " + id);
                    });
            assertThat(List.of(rules.split("\n  - id: ", -1))
                    .subList(1, found.size() + 1)).allSatisfy(rule -> assertThat(rule).contains("severity: ERROR"));
        }
    }
}
