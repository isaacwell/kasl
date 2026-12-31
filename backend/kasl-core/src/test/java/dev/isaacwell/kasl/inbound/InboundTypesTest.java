package dev.isaacwell.kasl.inbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.InvalidInputException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * 검증 구현이 사용하는 값과 도구.
 */
class InboundTypesTest {

    /** RFC 4231의 두 번째 예시. */
    private static final InboundSecrets RFC_KEY = InboundSecrets.of("Jefe", null);

    private static final String RFC_DATA = "what do ya want for nothing?";

    private static final String RFC_SHA256 = "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843";

    private static InboundRequest request(String body, Map<String, List<String>> headers) {
        return InboundRequest.of("/api/inbound/x", headers, body.getBytes(StandardCharsets.UTF_8),
                JsonMapper.shared());
    }

    /** 받는 값. */
    record Item(String name) {
    }

    @Test
    @DisplayName("HMAC은 RFC 4231의 예시와 같고, 접두어와 여러 조각을 받는다")
    void hmac_rfcExample_matches() {
        // Given & When & Then
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed(RFC_DATA)
                .matchesHex(RFC_SHA256)).isTrue();
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed("what do ya ")
                .signed("want for nothing?")
                .prefix("sha256=")
                .matchesHex("sha256=" + RFC_SHA256)).isTrue();
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed(RFC_DATA)
                .matchesBase64("W9zBRr9gdU5qBCQmCJV1x1oAPwidJzmDnexYuWTsOEM=")).isTrue();
        assertThat(HmacSignature.sha512(RFC_KEY)
                .signed(RFC_DATA)
                .matchesHex("164b7a7bfcf819e2e395fbe73b56e0a387bd64222e831fd610270cd7ea2505549758bf75c05a994a6d034f65"
                        + "f8f0e6fdcaeab1a34d4a6b4b636e070a38bce737"))
                .isTrue();
    }

    @Test
    @DisplayName("값이 없거나 형식이 다른 서명과 서명 대상이 빠진 요청은 일치하지 않는다")
    void hmac_missingOrMalformed_doesNotMatch() {
        // Given & When & Then
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed(RFC_DATA)
                .matchesHex(null)).isFalse();
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed(RFC_DATA)
                .matchesHex("zz")).isFalse();
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed(RFC_DATA)
                .prefix("sha256=")
                .matchesHex(RFC_SHA256)).isFalse();
        assertThat(HmacSignature.sha256(RFC_KEY)
                .signed((String) null)
                .signed(RFC_DATA)
                .matchesHex(RFC_SHA256)).isFalse();
        assertThat(HmacSignature.sha256(InboundSecrets.of(null, null))
                .signed(RFC_DATA)
                .matchesHex(RFC_SHA256)).isFalse();
    }

    @Test
    @DisplayName("헤더 하나에 온 여러 서명 가운데 하나가 맞으면 일치하고, 접두어가 다르거나 10개를 넘으면 일치하지 않는다")
    void hmac_severalSignatures_matchesAny() {
        // Given
        InboundRequest request = request(RFC_DATA, Map.of("X-Signatures", List.of("v1:00ff, v0:zz ,v1:" + RFC_SHA256),
                "X-Wrong", List.of("v1:00ff,v0:" + RFC_SHA256), "X-Many", List.of("v1:00,".repeat(10) + "v1:"
                        + RFC_SHA256)));

        // When
        List<Boolean> matches = Stream.of("X-Signatures", "X-Wrong", "X-Many", "X-None")
                .map(name -> HmacSignature.sha256(RFC_KEY)
                        .signed(request.body())
                        .prefix("v1:")
                        .matchesAnyHex(request.headerValues(name, ",")))
                .toList();

        // Then
        assertThat(matches).containsExactly(true, false, false, false);
    }

    @Test
    @DisplayName("비밀 값은 현재 값과 이전 값을 비교하고, 문자열로 변환해도 값이 없다")
    void secrets_matches_currentAndPrevious() {
        // Given
        InboundSecrets secrets = InboundSecrets.of("current-value", "previous-value");

        // When & Then
        assertThat(List.of(secrets.matches("current-value"), secrets.previousUsed(), secrets.matches(
                "previous-value"), secrets.previousUsed(), secrets.matches("other"), secrets.matches(null)))
                .containsExactly(true, false, true, true, false, false);
        assertThat(secrets.toString()).doesNotContain("current-value", "previous-value");
    }

    @Test
    @DisplayName("이벤트 번호나 서명 시각이 없거나 번호가 규칙에 어긋나면 거부다")
    void check_withoutRequiredValues_isRejected() {
        // Given
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        // When
        List<InboundCheck.Kind> kinds = List.of(InboundCheck.accepted(null, now)
                .kind(),
                InboundCheck.accepted("e", null)
                        .kind(),
                InboundCheck.accepted("e\n", now)
                        .kind(),
                InboundCheck.acceptedWithoutTimestamp("a".repeat(201))
                        .kind(),
                InboundCheck.confirmed(" ", "{}")
                        .kind());

        // Then
        assertThat(kinds).containsOnly(InboundCheck.Kind.REJECTED);
        assertThat(InboundCheck.accepted("e", now)
                .kind()).isEqualTo(InboundCheck.Kind.ACCEPTED);
        assertThat(InboundCheck.epochSeconds("x")).isNull();
    }

    @Test
    @DisplayName("두 번 온 헤더와 폼 값은 없는 것으로 보고, 내용의 해시는 값의 경계를 구분한다")
    void request_values_areUnambiguous() {
        // Given
        InboundRequest request = request("a=%ED%95%9C&b=1&b=2", Map.of("X-One", List.of("1"), "X-Two", List.of("1",
                "2")));

        // When & Then
        assertThat(request.header("x-one")).isEqualTo("1");
        assertThat(request.header("X-Two")).isNull();
        assertThat(request.formValue("a")).isEqualTo("한");
        assertThat(request.formValue("b")).isNull();
        assertThat(request.contentId("ab", "c")).isNotEqualTo(request.contentId("a", "bc"))
                .hasSizeLessThan(200);
    }

    @Test
    @DisplayName("읽지 못한 본문의 예외에는 받은 값이 없다")
    void json_invalid_throwsWithoutValue() {
        // Given
        InboundRequest request = request("{\"name\":{\"비밀\":1}}", Map.of());

        // When & Then
        assertThatThrownBy(() -> request.json(Item.class)).isInstanceOf(InvalidInputException.class)
                .hasNoCause()
                .satisfies(e -> assertThat(String.valueOf(e.getMessage())).doesNotContain("비밀"));
        assertThat(request("{\"name\":\"a\",\"added\":1}", Map.of()).json(Item.class)
                .name()).isEqualTo("a");
    }

    @Test
    @DisplayName("이유를 비우거나 허용 시간이 범위를 벗어난 선언은 만들 수 없다")
    void scheme_invalid_throws() {
        // Given & When & Then
        assertThatThrownBy(() -> InboundScheme.lookup(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> InboundScheme.signedWithoutTimestamp("")).isInstanceOf(
                IllegalArgumentException.class);
        assertThatThrownBy(() -> InboundScheme.signed()
                .tolerance(Duration.ofMinutes(61))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> InboundScheme.lookup("이유")
                .issuedSecret()).isInstanceOf(IllegalStateException.class);
    }
}
