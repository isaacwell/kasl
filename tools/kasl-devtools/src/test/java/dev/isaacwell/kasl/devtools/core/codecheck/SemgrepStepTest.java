package dev.isaacwell.kasl.devtools.core.codecheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SemgrepStepTest {

    @Nested
    @DisplayName("scanArgs 테스트")
    class ScanArgsTest {

        @Test
        @DisplayName("파일당 시간 상한을 semgrep 기본(5초)이 아니라 정한 값으로 준다(바쁜 PC에서 작은 파일이 시간 초과로 실패하지 않는다)")
        void scanArgs_rules_setFileTimeout() {
            // When
            List<String> args = SemgrepStep.scanArgs("../rules.yml", true);

            // Then
            assertThat(SemgrepStep.FILE_TIMEOUT_SECONDS).isEqualTo("30");
            assertThat(args).containsSequence("--timeout", SemgrepStep.FILE_TIMEOUT_SECONDS)
                    .contains("--disable-nosem", "--metrics");
        }
    }
}
