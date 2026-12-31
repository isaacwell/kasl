package dev.isaacwell.kasl.autoconfigure.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.Objects;

import org.example.site.SiteBeanNameClashes;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.BeanDefinitionOverrideException;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class BeanNameClashFailureAnalyzerTest {

    private static BeanDefinitionOverrideException createClash(Class<?>... classes) {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.setAllowBeanDefinitionOverriding(false);
            context.register(classes);
            return catchThrowableOfType(BeanDefinitionOverrideException.class, context::refresh);
        }
    }

    @Nested
    @DisplayName("analyze 테스트")
    class AnalyzeTest {

        @Test
        @DisplayName("사이트의 클래스와 KASL의 @Bean 메소드가 겹치면 이름을 변경할 사이트의 클래스를 알린다")
        void analyze_siteClass_namesSiteClass() {
            // Given
            BeanDefinitionOverrideException clash = createClash(SiteBeanNameClashes.ClashSample.class,
                    KaslSide.class);

            // When
            FailureAnalysis analysis = Objects.requireNonNull(new BeanNameClashFailureAnalyzer().analyze(clash));

            // Then
            assertThat(analysis.getDescription()).contains("clashSample",
                    "사이트: " + SiteBeanNameClashes.ClashSample.class.getName(),
                    "KASL: " + KaslSide.class.getName() + ".clashSample()");
            assertThat(analysis.getAction()).contains(
                    "클래스 이름을 변경하세요: " + SiteBeanNameClashes.ClashSample.class.getName());
        }

        @Test
        @DisplayName("KASL의 빈이 먼저 등록되어 있고 사이트의 @Bean 메소드가 겹치면 그 메소드를 알린다")
        void analyze_siteMethodAdded_namesSiteMethod() {
            // Given
            BeanDefinitionOverrideException clash = createClash(KaslSide.class,
                    SiteBeanNameClashes.SiteConfiguration.class);

            // When
            FailureAnalysis analysis = Objects.requireNonNull(new BeanNameClashFailureAnalyzer().analyze(clash));

            // Then
            assertThat(analysis.getAction()).contains("@Bean 메소드 이름을 변경하세요: "
                    + SiteBeanNameClashes.SiteConfiguration.class.getName() + ".clashSample()");
        }

        @Test
        @DisplayName("KASL의 빈과 관계없는 충돌이면 답하지 않는다(Spring Boot의 안내가 표시된다)")
        void analyze_siteOnly_null() {
            // Given
            BeanDefinitionOverrideException clash = createClash(SiteBeanNameClashes.ClashSample.class,
                    SiteBeanNameClashes.SiteConfiguration.class);

            // When / Then
            assertThat(new BeanNameClashFailureAnalyzer().analyze(clash)).isNull();
        }
    }

    @Nested
    @DisplayName("앱 시작 테스트")
    @ExtendWith(OutputCaptureExtension.class)
    class StartupTest {

        @Test
        @DisplayName("Spring Boot의 안내보다 먼저 답해 덮어쓰기 설정을 권하는 글이 표시되지 않는다")
        void run_clash_printsOwnGuide(CapturedOutput output) {
            // Given
            SpringApplication application = new SpringApplication(SiteBeanNameClashes.ClashSample.class,
                    KaslSide.class);
            application.setWebApplicationType(WebApplicationType.NONE);

            // When
            BeanDefinitionOverrideException clash = catchThrowableOfType(BeanDefinitionOverrideException.class,
                    application::run);

            // Then
            assertThat(clash).isNotNull();
            assertThat(output).contains("클래스 이름을 변경하세요")
                    .doesNotContain("Consider renaming");
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class KaslSide {

        @Bean
        Integer clashSample() {
            return 1;
        }
    }
}
