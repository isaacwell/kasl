package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.annotation.Configuration;

class DuplicateSettingArgsTest {

    @Configuration(proxyBeanMethods = false)
    static class EmptyApplication {
    }

    @Nested
    @DisplayName("duplicates 테스트")
    class DuplicatesTest {

        @Test
        @DisplayName("점이 든 설정 이름이 두 번 나오면 그 이름을 돌려준다(Spring은 두 값을 쉼표로 잇는다)")
        void duplicates_sameSettingTwice_returnsName() {
            // When, Then
            assertThat(DuplicateSettingArgs.duplicates("--kasl.files.dir=/a", "--server.port=0",
                    "--kasl.files.dir=/b")).containsExactly("kasl.files.dir");
        }

        @Test
        @DisplayName("점이 없는 서버 명령 옵션(--ip)은 여러 번 줘도 되고, -- 뒤와 --가 아닌 인자는 보지 않는다")
        void duplicates_opsOptionsAndPositional_ignored() {
            // When, Then
            assertThat(DuplicateSettingArgs.duplicates("--ip=192.0.2.1", "--ip=192.0.2.2", "ops", "kasl.a=1",
                    "kasl.a=2", "--", "--kasl.b=1", "--kasl.b=2")).isEmpty();
        }
    }

    @Nested
    @DisplayName("environmentPrepared 테스트")
    class EnvironmentPreparedTest {

        @Test
        @DisplayName("테스트 클래스패스(kasl-test의 spring.factories)에서 앱이 같은 설정을 두 번 받으면 시작하지 않는다")
        void run_duplicateSetting_failsToStart() {
            // Given
            SpringApplication application = new SpringApplication(EmptyApplication.class);
            application.setWebApplicationType(WebApplicationType.NONE);

            // When, Then
            assertThatThrownBy(() -> application.run("--kasl.files.dir=/a", "--kasl.files.dir=/b"))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.files.dir");
        }
    }
}
