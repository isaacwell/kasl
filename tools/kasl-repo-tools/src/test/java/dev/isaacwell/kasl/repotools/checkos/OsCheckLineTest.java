package dev.isaacwell.kasl.repotools.checkos;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.devtools.core.Os;

class OsCheckLineTest {

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("찍은 줄을 그대로 다시 읽는다")
        void parse_formatted_roundTrips() {
            // Given
            OsCheckLine line = new OsCheckLine("0.1.0", "macos", "arm64", "f".repeat(40), "2026-12-22");

            // When
            Optional<OsCheckLine> parsed = OsCheckLine.parse("  " + line.format() + "  ");

            // Then
            assertThat(parsed).contains(line);
        }

        @Test
        @DisplayName("머리, 칸 순서, OS 이름, 날짜 모양이 다르면 읽지 않는다")
        void parse_malformed_isEmpty() {
            // When, Then
            assertThat(OsCheckLine.parse("os-check version=0.1.0 os=macos arch=arm64 commit=x date=2026-12-22"))
                    .isEmpty();
            assertThat(OsCheckLine.parse("kasl-os-check os=macos version=0.1.0 arch=arm64 commit=x date=2026-12-22"))
                    .isEmpty();
            assertThat(OsCheckLine.parse("kasl-os-check version=0.1.0 os=freebsd arch=arm64 commit=x date=2026-12-22"))
                    .isEmpty();
            assertThat(OsCheckLine.parse("kasl-os-check version=0.1.0 os=macos arch=arm64 commit=x date=12/22"))
                    .isEmpty();
        }
    }

    @Nested
    @DisplayName("committed 테스트")
    class CommittedTest {

        @Test
        @DisplayName("커밋 해시 40글자만 커밋한 트리의 기록이다")
        void committed_onlyFullHash() {
            // When, Then
            assertThat(OsCheckLine.committed("a".repeat(40))).isTrue();
            assertThat(OsCheckLine.committed("a".repeat(40) + OsCheckLine.DIRTY)).isFalse();
            assertThat(OsCheckLine.committed(OsCheckLine.UNKNOWN)).isFalse();
            assertThat(OsCheckLine.committed("a".repeat(12))).isFalse();
        }
    }

    @Nested
    @DisplayName("osName 테스트")
    class OsNameTest {

        @Test
        @DisplayName("Windows·macOS·리눅스는 기록 파일이 읽는 이름이다")
        void osName_knownOs() {
            // When, Then
            assertThat(OsCheckLine.osName(Os.WINDOWS)).isEqualTo("windows");
            assertThat(OsCheckLine.osName(Os.MAC)).isEqualTo("macos");
            assertThat(OsCheckLine.osName(Os.LINUX)).isEqualTo("linux");
        }
    }
}
