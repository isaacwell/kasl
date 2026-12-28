package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 비밀 값 버퍼: 늘릴 때 옛 배열을 덮고, 다 쓰면 0으로 덮는다. */
class SecretBytesTest {

    @Nested
    @DisplayName("read 테스트")
    class ReadTest {

        @Test
        @DisplayName("처음 크기보다 긴 입력도 끝까지 읽는다")
        void read_longInput_readsAll() {
            // Given
            byte[] input = new byte[20_000];
            Arrays.fill(input, (byte) 'a');

            // When
            try (SecretBytes bytes = SecretBytes.read(new ByteArrayInputStream(input))) {

                // Then
                assertThat(bytes.length()).isEqualTo(20_000);
                assertThat(bytes.copy()).isEqualTo(input);
            }
        }
    }

    @Nested
    @DisplayName("append 테스트")
    class AppendTest {

        @Test
        @DisplayName("늘릴 때 옛 배열을 0으로 덮는다")
        void append_grow_wipesOldArray() {
            // Given
            SecretBytes bytes = new SecretBytes(16);
            bytes.append(new byte[]{1, 2, 3});
            byte[] old = bytes.array();

            // When
            bytes.append(new byte[32]);

            // Then
            assertThat(bytes.array()).isNotSameAs(old);
            assertThat(old).containsOnly(0);
            assertThat(bytes.at(2)).isEqualTo((byte) 3);
        }
    }

    @Nested
    @DisplayName("close 테스트")
    class CloseTest {

        @Test
        @DisplayName("닫으면 배열 전체를 0으로 덮고 길이를 0으로 한다")
        void close_wipes() {
            // Given
            SecretBytes bytes = new SecretBytes(16);
            bytes.append(new byte[]{7, 7, 7});

            // When
            bytes.close();

            // Then
            assertThat(bytes.array()).containsOnly(0);
            assertThat(bytes.length()).isZero();
        }
    }
}
