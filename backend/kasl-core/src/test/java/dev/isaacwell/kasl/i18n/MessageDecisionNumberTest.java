package dev.isaacwell.kasl.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 백엔드 모듈의 화면 문구 사전({@code src/main/resources/messages/} 아래 {@code .properties}, 코어의 {@code messages/kasl/} 포함)에 설계 결정
 * 번호(L51, H38 등)가 섞이지 않았는지 본다. 결정 번호는 공개하지 않는 내부 기록을 가리켜 화면·메일을 받는 사람에게는 뜻이 없다. 여기서는 값만 본다(주석을 비롯한 파일 전체는
 * {@code ./kasl-repo check leaks}가 본다). 프론트 사전은 {@code messages-text.test.ts}가 본다.
 */
class MessageDecisionNumberTest {

    /** 백엔드 모듈들의 폴더(이 모듈의 작업 폴더에서 본 상위 폴더). */
    private static final Path BACKEND = Path.of("..");
    /** 영문 대문자 한두 자와 숫자. 단축키(Alt+F10)처럼 '+' 뒤에 붙은 것은 뺀다. */
    static final Pattern DECISION_NUMBER = Pattern.compile("(?<![+\\w])[A-Z]{1,2}\\d{1,3}(?!\\w)");

    /** 백엔드 모듈들의 메시지 번들 파일. {@link MessageProductNameTest}도 쓴다. */
    static List<Path> bundles() throws IOException {
        try (Stream<Path> modules = Files.list(BACKEND)) {
            List<Path> found = new ArrayList<>();
            for (Path module : modules.sorted()
                    .toList()) {
                Path messages = module.resolve("src/main/resources/messages");
                if (!Files.isDirectory(messages)) {
                    continue;
                }
                // repo-walk-allowed: 소스의 사전 폴더라 빌드·테스트가 그 안에 파일을 만들지 않는다
                try (Stream<Path> files = Files.walk(messages)) {
                    files.filter(file -> file.getFileName()
                            .toString()
                            .endsWith(".properties"))
                            .sorted()
                            .forEach(found::add);
                }
            }
            return found;
        }
    }

    @Nested
    @DisplayName("messages 번들 테스트")
    class BundlesTest {

        @Test
        @DisplayName("코어와 선택 모듈의 메시지 번들을 모두 찾는다")
        void bundles_backendModules_findsCoreAndModules() throws IOException {
            // Given
            // When
            List<Path> found = bundles();

            // Then
            assertThat(found).extracting(file -> file.getFileName()
                    .toString())
                    .contains("policy.properties", "policy_en.properties", "kasl-member.properties",
                            "kasl-moderation.properties", "kasl-comment.properties");
        }

        @Test
        @DisplayName("메시지의 값에 설계 결정 번호가 없다")
        void bundles_messageValues_haveNoDecisionNumber() throws IOException {
            // Given
            List<String> leaked = new ArrayList<>();

            // When
            for (Path file : bundles()) {
                Properties properties = new Properties();
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    properties.load(reader);
                }
                for (String key : properties.stringPropertyNames()) {
                    String value = properties.getProperty(key);
                    if (DECISION_NUMBER.matcher(value)
                            .find()) {
                        leaked.add(file + " " + key + ": " + value);
                    }
                }
            }

            // Then
            assertThat(leaked).isEmpty();
        }
    }

    @Nested
    @DisplayName("DECISION_NUMBER 테스트")
    class DecisionNumberTest {

        @Test
        @DisplayName("괄호 안의 결정 번호와 물결로 이은 범위를 알아본다")
        void find_decisionNumbers_matches() {
            // Given
            List<String> texts = List.of("그 댓글만 지킵니다(L51).", "L50~L56");

            // When
            // Then
            assertThat(texts).allMatch(text -> DECISION_NUMBER.matcher(text)
                    .find());
        }

        @Test
        @DisplayName("단축키, 암호 이름, 문자 집합 이름은 결정 번호로 보지 않는다")
        void find_shortcutsAndNames_doesNotMatch() {
            // Given
            List<String> texts = List.of("도구 모음은 Alt+F10", "AES-256, UTF-8");

            // When
            // Then
            assertThat(texts).noneMatch(text -> DECISION_NUMBER.matcher(text)
                    .find());
        }
    }
}
