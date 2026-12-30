package dev.isaacwell.kasl.ops;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslOpsModeStartup;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * 사이트의 시작 계약 테스트가 쓰는 서버 명령 모드의 시작 검사({@link KaslOpsModeStartup}): 웹에서만 있는 빈을 받는 빈을 찾아내고, 조건을 붙이면 통과한다.
 */
class OpsModeStartupTest {

    /** 웹에서만 있는 빈을 받는 사이트의 컨트롤러를 흉내 낸다. */
    record NeedsRequest(ClientIpResolver resolver) {
    }

    /** 조건 없이 등록한 앱. */
    @SpringBootConfiguration
    @Import(TestApplication.class)
    static class UnconditionalApplication {

        @Bean
        NeedsRequest needsRequest(ClientIpResolver resolver) {
            return new NeedsRequest(resolver);
        }
    }

    /** {@code @ConditionalOnWebApplication}을 붙인 앱. */
    @SpringBootConfiguration
    @Import(TestApplication.class)
    static class ConditionalApplication {

        @Bean
        @ConditionalOnWebApplication
        NeedsRequest needsRequest(ClientIpResolver resolver) {
            return new NeedsRequest(resolver);
        }
    }

    @Nested
    @KaslIntegrationTest(classes = UnconditionalApplication.class)
    @DisplayName("조건을 붙이지 않은 앱의 findProblems 테스트")
    class UnconditionalFindProblemsTest {

        @Autowired
        private ApplicationContext context;

        @Test
        @DisplayName("웹 앱은 떴지만 서버 명령 모드로 시작하지 못하면 빠진 빈의 이름과 고칠 방법을 알린다")
        void findProblems_webOnlyBeanRequired_reportsMissingBean() {
            // Given & When
            List<String> problems = KaslOpsModeStartup.findProblems(context);

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("ClientIpResolver", "@ConditionalOnWebApplication");
        }
    }

    @Nested
    @KaslIntegrationTest(classes = ConditionalApplication.class)
    @DisplayName("조건을 붙인 앱의 findProblems 테스트")
    class ConditionalFindProblemsTest {

        @Autowired
        private ApplicationContext context;

        @Test
        @DisplayName("웹에서만 있는 빈을 받는 쪽에 조건을 붙였으면 문제가 없다")
        void findProblems_conditionalOnWeb_isEmpty() {
            // Given & When
            List<String> problems = KaslOpsModeStartup.findProblems(context);

            // Then
            assertThat(problems).isEmpty();
        }
    }
}
