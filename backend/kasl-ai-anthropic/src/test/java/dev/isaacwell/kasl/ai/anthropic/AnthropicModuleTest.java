package dev.isaacwell.kasl.ai.anthropic;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.ai.AiProviderFactory;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * 공급자 모듈의 연결: 자동 구성이 공급자 이름의 {@link AiProviderFactory}를 내놓고, 다른 공급자의 SDK는 쓰지 않는다.
 */
class AnthropicModuleTest {

    @Nested
    @DisplayName("자동 구성 테스트")
    class AutoConfigurationTest {

        @Test
        @DisplayName("모듈을 넣으면 'anthropic' 공급자의 팩토리 빈이 생긴다(클라이언트는 AI를 켠 앱에서만 kasl-ai가 만든다)")
        void autoConfiguration_moduleOnClasspath_registersFactory() {
            // Given
            ApplicationContextRunner runner = new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(
                    KaslAiAnthropicAutoConfiguration.class));

            // When, Then
            runner.run(context -> assertThat(context.getBean(AiProviderFactory.class)
                    .key()).isEqualTo(AnthropicAiProvider.KEY));
        }
    }

    @Nested
    @DisplayName("경계 테스트")
    class BoundaryTest {

        @Test
        @DisplayName("공급자 모듈은 자기 공급자의 SDK만 쓰고 kasl-ai의 internal 패키지에 기대지 않는다")
        void module_otherSdkAndInternals_areNotUsed() {
            // Given
            JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackages("dev.isaacwell.kasl.ai.anthropic");

            // When, Then
            noClasses()
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage("com.openai..", "dev.isaacwell.kasl.ai.internal..")
                    .check(classes);
        }

        @Test
        @DisplayName("사이트 코드의 AI SDK 금지 규칙은 공급자 모듈을 예외로 둔다")
        void siteRule_providerModule_isExempt() {
            // Given
            JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                    .importPackages("dev.isaacwell.kasl.ai.anthropic");

            // When, Then
            KaslArchitectureRules.siteDoesNotUseAiSdks("dev.isaacwell.kasl")
                    .check(classes);
        }
    }
}
