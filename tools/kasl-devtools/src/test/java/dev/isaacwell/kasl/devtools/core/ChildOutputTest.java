package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChildOutputTest {

    private static final Charset MS949 = Charset.forName("MS949");

    @Nested
    @DisplayName("decode 테스트")
    class DecodeTest {

        @Test
        @DisplayName("UTF-8 줄과 MS949 줄(Windows의 Java·cmd 출력)이 섞여도 줄마다 바르게 읽는다")
        void decode_mixedLines_eachLineDecoded() {
            // Given
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bytes.writeBytes("== 단계 시작\n".getBytes(StandardCharsets.UTF_8));
            bytes.writeBytes("HOME=(없음)\r\n".getBytes(MS949));
            bytes.writeBytes("끝".getBytes(StandardCharsets.UTF_8));

            // When
            String text = ChildOutput.decode(bytes.toByteArray(), MS949);

            // Then
            assertThat(text).isEqualTo("== 단계 시작\nHOME=(없음)\r\n끝");
        }

        @Test
        @DisplayName("리눅스·macOS(대신 읽을 문자셋도 UTF-8)는 깨진 바이트를 U+FFFD로 읽는다")
        void decode_utf8Fallback_replacesMalformed() {
            // When
            String text = ChildOutput.decode(new byte[]{'a', (byte) 0xBE, '\n', 'b'}, StandardCharsets.UTF_8);

            // Then
            assertThat(text).isEqualTo("a�\nb");
        }
    }

    @Nested
    @DisplayName("readLines 테스트")
    class ReadLinesTest {

        @TempDir
        Path dir;

        @Test
        @DisplayName("기록 파일에 UTF-8 줄과 MS949 줄(Windows에서 파이프로 받은 Java 출력)이 섞여도 줄마다 바르게 읽고 줄 끝을 뗀다")
        void readLines_mixedLog_eachLineDecoded() throws IOException {
            // Given
            Path log = dir.resolve("site-init.log");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bytes.writeBytes("> Task :backend:installKaslDev\n".getBytes(StandardCharsets.UTF_8));
            bytes.writeBytes("채울 자리가 없습니다\r\n".getBytes(MS949));
            Files.write(log, bytes.toByteArray());

            // When
            List<String> lines = ChildOutput.readLines(log, MS949);

            // Then
            assertThat(lines).containsExactly("> Task :backend:installKaslDev", "채울 자리가 없습니다");
        }
    }
}
