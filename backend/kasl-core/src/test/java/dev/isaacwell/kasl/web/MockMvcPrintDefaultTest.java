package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.SpringBootMockMvcBuilderCustomizer;

/**
 * 통합 테스트가 요청과 응답의 내용을 출력하는지. 실패한 테스트의 세션 쿠키와 본문이 CI 기록에 남지 않게 기본은 출력하지 않는다.
 */
class MockMvcPrintDefaultTest {

    @Nested
    @DisplayName("설정하지 않은 테스트")
    @KaslIntegrationTest(classes = TestApplication.class)
    class DefaultTest {

        @Autowired
        private SpringBootMockMvcBuilderCustomizer customizer;

        @Test
        @DisplayName("출력하지 않는다")
        void print_default_isNone() {
            // Given & When
            MockMvcPrint print = customizer.getPrint();

            // Then
            assertThat(print).isEqualTo(MockMvcPrint.NONE);
        }
    }

    @Nested
    @DisplayName("다시 활성화한 테스트")
    @KaslIntegrationTest(classes = TestApplication.class, properties = "spring.test.mockmvc.print=default")
    class EnabledTest {

        @Autowired
        private SpringBootMockMvcBuilderCustomizer customizer;

        @Test
        @DisplayName("그 테스트만 실패한 요청의 내용을 출력한다")
        void print_enabledByProperty_isDefault() {
            // Given & When
            MockMvcPrint print = customizer.getPrint();

            // Then
            assertThat(print).isEqualTo(MockMvcPrint.DEFAULT);
        }
    }
}
