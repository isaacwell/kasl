package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 되묻기: 한 줄 읽기와 답에 따른 멈춤. */
class ConfirmTest {

    private static InputStream createInput(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static Context createContext(ByteArrayOutputStream err) {
        PrintStream stream = new PrintStream(err, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(Path.of("/tmp"), Workspace.Kind.UNKNOWN), Path.of("/tmp"), Map.of(), stream,
                stream, new Cleanups());
    }

    @Nested
    @DisplayName("readAnswer 테스트")
    class ReadAnswerTest {

        @Test
        @DisplayName("한 줄만 읽고 앞뒤 빈칸을 떼며 나머지 입력은 남긴다")
        void readAnswer_line_leavesRest() throws IOException {
            // Given
            InputStream in = createInput(" y \nrest");

            // When
            String answer = Confirm.readAnswer(in);

            // Then
            assertThat(answer).isEqualTo("y");
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("rest");
        }

        @Test
        @DisplayName("줄바꿈 전에 입력이 끝나면 null")
        void readAnswer_eof_null() {
            // When, Then
            assertThat(Confirm.readAnswer(createInput(""))).isNull();
            assertThat(Confirm.readAnswer(createInput("y"))).isNull();
        }
    }

    @Nested
    @DisplayName("ask 테스트")
    class AskTest {

        @Test
        @DisplayName("y나 Y면 그대로 지나가고, 터미널이면 묻는 글을 표준 오류에 찍는다")
        void ask_yes_passes() {
            // Given
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            Confirm.ask(createContext(err), createInput("Y\n"), true, "오류: ");

            // Then
            assertThat(err.toString(StandardCharsets.UTF_8)).isEqualTo("계속할까요? [y/N] ");
        }

        @Test
        @DisplayName("다른 답이면 '<머리>그만둡니다'와 종료 코드 1, 입력이 끝났으면 빈 알림과 1")
        void ask_otherAnswer_fails() {
            // Given
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> Confirm.ask(createContext(err), createInput("n\n"), false, "오류: "))
                    .hasMessage("오류: 그만둡니다")
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1));
            assertThatThrownBy(() -> Confirm.ask(createContext(err), createInput(""), false, "오류: ")).hasMessage("");
            assertThat(err.toString(StandardCharsets.UTF_8)).isEmpty();
        }
    }
}
