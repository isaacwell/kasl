package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 서버의 kasl-secret set-batch에 보내는 내용(줄마다 이름 base64값). */
class SecretBatchTest {

    @Nested
    @DisplayName("payload 테스트")
    class PayloadTest {

        @Test
        @DisplayName("이름 하나에 한 줄이고, 줄바꿈이 든 값도 base64로 한 줄에 든다")
        void payload_values_oneLineEach() {
            // Given
            Map<String, byte[]> values = new LinkedHashMap<>();
            values.put("db.ca-cert", "-----BEGIN-----\nx\n".getBytes(StandardCharsets.UTF_8));
            values.put("tunnel.token", "v-tunnel".getBytes(StandardCharsets.UTF_8));

            // When
            try (SecretBytes payload = SecretBatch.payload(values)) {

                // Then
                String expected = "db.ca-cert " + Base64.getEncoder()
                        .encodeToString("-----BEGIN-----\nx\n".getBytes(StandardCharsets.UTF_8)) + "\ntunnel.token "
                        + Base64.getEncoder()
                                .encodeToString("v-tunnel".getBytes(StandardCharsets.UTF_8))
                        + "\n";
                assertThat(new String(payload.copy(), StandardCharsets.UTF_8)).isEqualTo(expected);
            }
        }
    }
}
