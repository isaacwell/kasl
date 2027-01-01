package dev.isaacwell.kasl.commerce.mock;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 모의 결제는 운영 환경에서 시작하지 않는다. */
class MockEnvironmentTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(
            Properties.class, KaslCommerceMockAutoConfiguration.class);

    @EnableConfigurationProperties(KaslProperties.class)
    static class Properties {
    }

    @Test
    @DisplayName("운영 환경이거나 환경을 지정하지 않았으면 이유와 조치를 알리고 시작하지 않는다")
    void start_production_isRefused() {
        for (String[] values : new String[][]{{"kasl.site.code=mocktest", "kasl.environment=production"},
                {"kasl.site.code=mocktest"}}) {
            runner.withPropertyValues(values)
                    .run(context -> assertThat(context).hasFailed()
                            .getFailure()
                            .rootCause()
                            .hasMessageContaining("운영 환경에서 사용할 수 없습니다")
                            .hasMessageContaining("bootJar", "build/dev-libs의 jar는 배포하지 않습니다"));
        }
    }
}
