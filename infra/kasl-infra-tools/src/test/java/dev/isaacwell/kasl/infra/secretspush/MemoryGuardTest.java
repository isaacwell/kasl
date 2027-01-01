package dev.isaacwell.kasl.infra.secretspush;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 보관소를 열기 전의 JVM 옵션 확인(attach·core dump·heap dump). */
class MemoryGuardTest {

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("실행 스크립트의 옵션이면 문제가 없다")
        void problems_launcherOptions_none() {
            // Given
            Map<String, String> options = Map.of("DisableAttachMechanism", "true", "CreateCoredumpOnCrash", "false",
                    "HeapDumpOnOutOfMemoryError", "false", "HeapDumpBeforeFullGC", "false", "HeapDumpAfterFullGC",
                    "false");

            // When, Then
            assertThat(MemoryGuard.problems(options::get,
                    List.of("-XX:+DisableAttachMechanism", "-XX:-CreateCoredumpOnCrash", "-Dkasl.infra=recommended")))
                    .isEmpty();
        }

        @Test
        @DisplayName("JVM 기본값(attach 켬, core dump 켬)이나 heap dump를 켠 옵션은 옵션마다 알린다")
        void problems_defaults_reported() {
            // Given
            Map<String, String> options = new HashMap<>(Map.of("DisableAttachMechanism", "false",
                    "CreateCoredumpOnCrash", "true", "HeapDumpOnOutOfMemoryError", "true", "HeapDumpBeforeFullGC",
                    "true",
                    "HeapDumpAfterFullGC", "true"));

            // When
            List<String> problems = MemoryGuard.problems(options::get, List.of());

            // Then
            assertThat(problems).containsExactly("-XX:+DisableAttachMechanism(지금 false)",
                    "-XX:-CreateCoredumpOnCrash(지금 true)", "-XX:-HeapDumpOnOutOfMemoryError(지금 true)",
                    "-XX:-HeapDumpBeforeFullGC(지금 true)", "-XX:-HeapDumpAfterFullGC(지금 true)");
        }

        @Test
        @DisplayName("디버거(jdwp)를 붙인 JVM이면 멈춘다")
        void problems_jdwp_reported() {
            // Given
            Map<String, String> options = Map.of("DisableAttachMechanism", "true", "CreateCoredumpOnCrash", "false",
                    "HeapDumpOnOutOfMemoryError", "false", "HeapDumpBeforeFullGC", "false", "HeapDumpAfterFullGC",
                    "false");

            // When
            List<String> problems = MemoryGuard.problems(options::get,
                    List.of("-agentlib:jdwp=transport=dt_socket,server=y,address=5005"));

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .endsWith("(디버거 연결)");
        }
    }

    @Nested
    @DisplayName("require 테스트")
    class RequireTest {

        @Test
        @DisplayName("문제가 있으면 보관소를 열기 전에 멈추고 ./kasl로 실행하라고 안내한다")
        void require_problems_fails() {
            // When, Then
            assertThatThrownBy(() -> MemoryGuard.require(List.of("-XX:+DisableAttachMechanism(지금 false)")))
                    .hasMessageStartingWith("오류: 보관소를 열기 전에 중단합니다.")
                    .hasMessageContaining("./kasl로 실행하고");
        }
    }
}
