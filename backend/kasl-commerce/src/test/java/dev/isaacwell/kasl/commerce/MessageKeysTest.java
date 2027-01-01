package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

/** 여러 파일로 나눈 문구 사전. 같은 키가 두 파일에 있으면 한쪽의 문구가 다른 쪽을 대신해 구매자에게 잘못된 글이 표시된다. */
class MessageKeysTest {

    private static final List<String> FILES = List.of("kasl-commerce", "kasl-commerce-payment",
            "kasl-commerce-subscription", "kasl-commerce-withdrawal");

    @ParameterizedTest
    @ValueSource(strings = {"", "_en"})
    @DisplayName("같은 키는 한 파일에만 있다")
    void keys_acrossFiles_areUnique(String suffix) throws IOException {
        // Given
        Map<String, String> owners = new TreeMap<>();
        Map<String, String> duplicated = new TreeMap<>();

        // When
        for (String file : FILES) {
            Properties messages = new Properties();
            try (Reader reader = new InputStreamReader(new ClassPathResource("messages/" + file + suffix
                    + ".properties").getInputStream(), StandardCharsets.UTF_8)) {
                messages.load(reader);
            }
            for (String key : messages.stringPropertyNames()) {
                String owner = owners.putIfAbsent(key, file);
                if (owner != null) {
                    duplicated.put(key, owner + ", " + file);
                }
            }
        }

        // Then
        assertThat(duplicated).isEmpty();
    }
}
