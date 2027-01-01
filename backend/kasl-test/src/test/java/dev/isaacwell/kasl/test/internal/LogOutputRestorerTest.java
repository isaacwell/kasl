package dev.isaacwell.kasl.test.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.ServiceLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.platform.launcher.TestExecutionListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Configuration;

/** 앞에서 실행된 앱의 로그 설정이 뒤의 테스트에 남지 않는다. */
@ExtendWith(OutputCaptureExtension.class)
class LogOutputRestorerTest {

    private static final Logger log = LoggerFactory.getLogger(LogOutputRestorerTest.class);

    private static void runApplication(String... args) {
        SpringApplication application = new SpringApplication(EmptyApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.run(args)
                .close();
    }

    @Test
    @DisplayName("콘솔에 경고 이상만 출력한 앱이 끝난 뒤에도 INFO 로그가 다시 출력된다")
    void restore_afterAppWithConsoleThreshold_printsInfoAgain(CapturedOutput output) {
        // Given
        LogOutputRestorer restorer = new LogOutputRestorer();
        restorer.remember();
        runApplication("--logging.threshold.console=WARN");
        log.info("복원하기 전의 로그");

        // When
        restorer.restore();
        log.info("복원한 뒤의 로그");
        runApplication();
        log.info("다음 앱을 실행한 뒤의 로그");

        // Then
        assertThat(output.getOut()).doesNotContain("복원하기 전의 로그")
                .contains("복원한 뒤의 로그", "다음 앱을 실행한 뒤의 로그");
    }

    @Test
    @DisplayName("JUnit이 자동으로 찾아 실행하도록 등록되어 있다: 테스트에서 지정하지 않아도 적용된다")
    void services_registered_containsRestorer() {
        // Given
        ServiceLoader<TestExecutionListener> listeners = ServiceLoader.load(TestExecutionListener.class);

        // When
        List<Class<?>> types = listeners.stream()
                .<Class<?>>map(ServiceLoader.Provider::type)
                .toList();

        // Then
        assertThat(types).contains(LogOutputRestorer.class);
    }

    @Configuration(proxyBeanMethods = false)
    static class EmptyApplication {
    }
}
