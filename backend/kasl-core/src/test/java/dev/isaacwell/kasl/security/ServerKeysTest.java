package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 서버의 마스터 키에서 용도별 키를 파생하는 {@link ServerKeys}.
 */
class ServerKeysTest {

    private static final String FIRST = "test-master-value-not-a-real-secret-0001";

    private static final String SECOND = "test-master-value-not-a-real-secret-0002";

    private static ServerKeys createKeys(String master) {
        return new ServerKeys(master);
    }

    @Nested
    @DisplayName("derive 테스트")
    class DeriveTest {

        @Test
        @DisplayName("같은 마스터 키와 같은 용도는 늘 같은 32바이트 키를 낸다")
        void derive_samePurpose_returnsSameKey() {
            // Given
            ServerKeys keys = createKeys(FIRST);

            // When
            byte[] first = keys.derive("kasl.ai.conversation.admin");
            byte[] second = keys.derive("kasl.ai.conversation.admin");

            // Then
            assertThat(first).hasSize(32)
                    .isEqualTo(second);
        }

        @Test
        @DisplayName("용도가 다르면 키가 다르다(한 용도의 서명이 다른 용도에서 맞지 않는다)")
        void derive_differentPurpose_returnsDifferentKey() {
            // Given
            ServerKeys keys = createKeys(FIRST);

            // When
            byte[] admin = keys.derive("kasl.ai.conversation.admin");
            byte[] visitor = keys.derive("kasl.ai.conversation.visitor");

            // Then
            assertThat(admin).isNotEqualTo(visitor);
        }

        @Test
        @DisplayName("마스터 키가 다르면 같은 용도의 키도 다르다")
        void derive_differentMaster_returnsDifferentKey() {
            // Given
            ServerKeys first = createKeys(FIRST);
            ServerKeys second = createKeys(SECOND);

            // When
            byte[] left = first.derive("kasl.ai.conversation.admin");
            byte[] right = second.derive("kasl.ai.conversation.admin");

            // Then
            assertThat(left).isNotEqualTo(right);
        }

        @Test
        @DisplayName("지문을 주지 않으면 지금 키, 예전 키의 지문을 주면 예전 키, 모르는 지문이면 빈 값이다")
        void derive_keyId_choosesMaster() {
            // Given
            String purpose = "kasl.ai.conversation.admin";
            ServerKeys keys = new ServerKeys(SECOND, List.of(FIRST));

            // When & Then
            assertThat(keys.derive(purpose)).isEqualTo(createKeys(SECOND).derive(purpose));
            assertThat(keys.derive(ServerKeys.keyIdOf(FIRST), purpose)).hasValueSatisfying(key -> assertThat(key)
                    .isEqualTo(createKeys(FIRST).derive(purpose)));
            assertThat(keys.derive("00000000", purpose)).isEmpty();
        }

        @Test
        @DisplayName("용도 이름의 모양이 틀리면 거부한다")
        void derive_badPurpose_throws() {
            // Given
            ServerKeys keys = createKeys(FIRST);

            // When, Then
            assertThatThrownBy(() -> keys.derive("Bad Purpose")).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("문자열 표현에 마스터 키가 나오지 않는다(로그에 남지 않게)")
        void toString_master_isHidden() {
            // Given
            ServerKeys keys = createKeys(FIRST);

            // When
            String text = keys.toString();

            // Then
            assertThat(text).doesNotContain("test-master");
        }
    }

    @Nested
    @DisplayName("keyId 테스트")
    class KeyIdTest {

        @Test
        @DisplayName("지문은 16진수 소문자 8자이고, 같은 키면 같고 다른 키면 다르다")
        void keyId_master_isStableFingerprint() {

            // When
            String first = createKeys(FIRST).keyId();

            // Then
            assertThat(first).matches("[0-9a-f]{8}")
                    .isEqualTo(createKeys(FIRST).keyId())
                    .isNotEqualTo(createKeys(SECOND).keyId());
        }

        @Test
        @DisplayName("예전 키의 지문은 지금 키의 지문을 뺀 것이다")
        void previousKeyIds_previousKeys_excludeCurrent() {
            // Given
            ServerKeys keys = new ServerKeys(SECOND, List.of(FIRST));

            // When & Then
            assertThat(keys.previousKeyIds()).containsExactly(ServerKeys.keyIdOf(FIRST));
            assertThat(keys.keyIds()).containsExactly(ServerKeys.keyIdOf(SECOND), ServerKeys.keyIdOf(FIRST));
        }

        @Test
        @DisplayName("같은 키를 두 번 주거나 빈 키를 주면 거부하고, 오류 문장에 키를 넣지 않는다")
        void constructor_duplicateOrBlank_throws() {

            // When & Then
            assertThatThrownBy(() -> new ServerKeys(FIRST, List.of(FIRST))).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageNotContaining(FIRST);
            assertThatThrownBy(() -> new ServerKeys(FIRST, List.of(" "))).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
