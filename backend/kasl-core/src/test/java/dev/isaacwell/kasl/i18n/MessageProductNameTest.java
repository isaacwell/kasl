package dev.isaacwell.kasl.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 백엔드 모듈의 화면 문구 사전(메시지 번들)의 값에 프레임워크 이름(KASL)이 없는지 본다. 화면·메일·다운로드 파일을 보는 관리자와 정보주체는 KASL을 모르므로 "KASL은 ~합니다" 대신 사이트 관점으로
 * 쓴다. 키 이름과 주석은 보지 않는다(값만 본다). 프론트 사전은 {@code messages-text.test.ts}가 본다.
 */
class MessageProductNameTest {

    /** 대문자 낱말 KASL. {@code KASL_SESSION}, {@code kasl.}은 넘긴다. */
    static final Pattern PRODUCT_NAME = Pattern.compile("(?<!\\w)KASL(?!\\w)");

    /** 값에 KASL을 써도 되는 키와 이유. 파일 전체는 허용하지 않는다. */
    static final Map<String, String> ALLOWED = Map.of(
            // 서버 운영 명령의 출력이라 화면에 나가지 않는다
            "kasl.ops.sbom.header", "서버 운영 명령(ops sbom)의 출력: 운영자가 서버에서 본다",
            "kasl.ops.sbom.missing", "서버 운영 명령(ops sbom)의 출력: 운영자가 서버에서 본다");

    private static final String HOW_TO_FIX = "화면을 보는 사람은 KASL을 모릅니다. 사이트 관점으로 쓰세요(\"이 사이트는 ~\", \"자동으로 ~됩니다\", 주어 없이). "
            + "소프트웨어 이름을 꼭 보여야 하는 자리면 ALLOWED에 키와 이유를 적으세요";

    /** 모든 번들에서 값에 KASL이 있는 메시지. 보고용 "파일 키: 값"과 키의 짝이다. */
    private static Map<String, String> messagesWithProductName() throws IOException {
        Map<String, String> found = new TreeMap<>();
        for (Path file : MessageDecisionNumberTest.bundles()) {
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            for (String key : properties.stringPropertyNames()) {
                String value = properties.getProperty(key);
                if (PRODUCT_NAME.matcher(value)
                        .find()) {
                    found.put(file + " " + key + ": " + value, key);
                }
            }
        }
        return found;
    }

    @Nested
    @DisplayName("messages 번들 테스트")
    class BundlesTest {

        @Test
        @DisplayName("허용 목록 밖의 메시지 값에 프레임워크 이름이 없다")
        void bundles_messageValues_haveNoProductName() throws IOException {
            // Given
            Map<String, String> found = messagesWithProductName();

            // When
            List<String> leaked = found.entrySet()
                    .stream()
                    .filter(entry -> !ALLOWED.containsKey(entry.getValue()))
                    .map(Map.Entry::getKey)
                    .toList();

            // Then
            assertThat(leaked).as(HOW_TO_FIX)
                    .isEmpty();
        }

        @Test
        @DisplayName("허용 목록의 키는 실제로 프레임워크 이름을 쓴다(쓰지 않게 되면 목록에서 뺀다)")
        void bundles_allowedKeys_stillUseProductName() throws IOException {
            // Given
            Map<String, String> found = messagesWithProductName();

            // When
            Set<String> used = Set.copyOf(found.values());

            // Then
            assertThat(used).containsAll(ALLOWED.keySet());
        }
    }

    @Nested
    @DisplayName("PRODUCT_NAME 테스트")
    class ProductNameTest {

        @Test
        @DisplayName("낱말 KASL을 알아본다")
        void find_productName_matches() {
            // Given
            List<String> texts = List.of("KASL은 이 회원들을 자동으로 변경하지 않습니다.", "Added by KASL");

            // When
            // Then
            assertThat(texts).allMatch(text -> PRODUCT_NAME.matcher(text)
                    .find());
        }

        @Test
        @DisplayName("키 이름, 쿠키 이름, 소문자는 넘긴다")
        void find_otherForms_doesNotMatch() {
            // Given
            List<String> texts = List.of("kasl.legal.organization-type", "KASL_SESSION", "Kasl");

            // When
            // Then
            assertThat(texts).noneMatch(text -> PRODUCT_NAME.matcher(text)
                    .find());
        }
    }
}
