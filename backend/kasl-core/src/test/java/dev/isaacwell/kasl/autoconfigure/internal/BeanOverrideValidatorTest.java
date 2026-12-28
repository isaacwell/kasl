package dev.isaacwell.kasl.autoconfigure.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.autoconfigure.KaslCoreAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.OverridableBeans;
import dev.isaacwell.kasl.autoconfigure.internal.KaslBeanSlots.Filled;
import dev.isaacwell.kasl.files.FileStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.authentication.AuthenticationManager;

class BeanOverrideValidatorTest {

    /**
     * 덮어쓰기 목록에도 보안 목록에도 넣지 않은 자리. 사이트가 덮어쓰면 경고한다. 새 자리({@code @ConditionalOnMissingBean})를 만들면 셋 중 하나에 넣는다.
     */
    private static final Set<String> NOT_OVERRIDABLE = Set.of(AuditContextProvider.class.getName());

    @Nested
    @DisplayName("afterSingletonsInstantiated 테스트")
    @ExtendWith(OutputCaptureExtension.class)
    class AfterSingletonsInstantiatedTest {

        @Test
        @DisplayName("사이트가 목록 안의 빈을 덮어쓰면 경고 없이 지나간다")
        void afterSingletonsInstantiated_allowedOverride_doesNotWarn(CapturedOutput output) {
            // Given
            BeanOverrideValidator validator = new BeanOverrideValidator(
                    () -> List.of(
                            new Filled(FileStore.class, "siteFileStore", "org.example.site.Files#fileStore", true)));

            // When
            validator.afterSingletonsInstantiated();

            // Then
            assertThat(output).doesNotContain("덮어쓰기 목록");
        }

        @Test
        @DisplayName("사이트가 목록 밖의 빈을 덮어쓰면 그 타입과 정의한 곳을 경고한다")
        void afterSingletonsInstantiated_unlistedOverride_warns(CapturedOutput output) {
            // Given
            BeanOverrideValidator validator = new BeanOverrideValidator(() -> List.of(new Filled(
                    AuditContextProvider.class, "siteAudit", "org.example.site.Audit#auditContextProvider", true)));

            // When
            validator.afterSingletonsInstantiated();

            // Then
            assertThat(output).contains("WARN", "덮어쓰기 목록(OverridableBeans) 밖",
                    AuditContextProvider.class.getName(), "org.example.site.Audit#auditContextProvider");
        }

        @Test
        @DisplayName("KASL이 정의한 빈은 목록 밖이어도 경고하지 않는다")
        void afterSingletonsInstantiated_kaslBean_doesNotWarn(CapturedOutput output) {
            // Given
            BeanOverrideValidator validator = new BeanOverrideValidator(() -> List
                    .of(new Filled(AuditContextProvider.class, "requestAuditContextProvider",
                            "dev.isaacwell.kasl.autoconfigure.KaslWebAutoConfiguration#requestAuditContextProvider",
                            false)));

            // When
            validator.afterSingletonsInstantiated();

            // Then
            assertThat(output).doesNotContain("덮어쓰기 목록");
        }

        @Test
        @DisplayName("사이트가 보안 빈을 덮어쓰면 시작하지 않는다")
        void afterSingletonsInstantiated_securityOverride_fails() {
            // Given
            BeanOverrideValidator validator = new BeanOverrideValidator(() -> List.of(new Filled(
                    AuthenticationManager.class, "siteAuth", "org.example.site.Auth#authenticationManager", true)));

            // When & Then
            assertThatThrownBy(validator::afterSingletonsInstantiated).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(AuthenticationManager.class.getName())
                    .hasMessageContaining("org.example.site.Auth#authenticationManager");
        }
    }

    @Nested
    @DisplayName("find 테스트")
    class FindTest {

        @Test
        @DisplayName("사이트가 시계를 덮어쓰면 그 빈을 사이트의 것으로 찾고 앱은 뜬다")
        void find_siteClock_reportsSiteBean() {
            // Given
            Clock siteClock = Clock.fixed(Instant.EPOCH, ZoneOffset.UTC);
            ApplicationContextRunner runner = new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(KaslCoreAutoConfiguration.class))
                    .withPropertyValues("kasl.site.code=demo")
                    .withBean(Clock.class, () -> siteClock);

            // When & Then
            runner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(KaslBeanSlots.find(context.getBeanFactory())).filteredOn(filled -> filled.type()
                        .equals(Clock.class))
                        .singleElement()
                        .satisfies(filled -> assertThat(filled.site()).isTrue())
                        .satisfies(filled -> assertThat(filled.unlisted()).isFalse());
            });
        }

        @Test
        @DisplayName("사이트가 덮어쓰지 않으면 KASL의 빈을 찾는다")
        void find_noOverride_reportsKaslBean() {
            // Given
            ApplicationContextRunner runner = new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(KaslCoreAutoConfiguration.class))
                    .withPropertyValues("kasl.site.code=demo");

            // When & Then
            runner.run(context -> assertThat(KaslBeanSlots.find(context.getBeanFactory()))
                    .filteredOn(filled -> filled.type()
                            .equals(Clock.class))
                    .singleElement()
                    .satisfies(filled -> assertThat(filled.origin())
                            .isEqualTo(KaslCoreAutoConfiguration.class.getName() + "#clock"))
                    .satisfies(filled -> assertThat(filled.site()).isFalse()));
        }
    }

    @Nested
    @DisplayName("declaredSlotTypes 테스트")
    class DeclaredSlotTypesTest {

        @Test
        @DisplayName("코어의 자리는 모두 덮어쓰기 목록, 보안 목록, 덮어쓸 수 없는 자리 가운데 하나에 들어 있다(새 자리를 만들면 정한다)")
        void declaredSlotTypes_coreSlots_areAllClassified() {
            // Given
            Set<String> classified = new HashSet<>(NOT_OVERRIDABLE);
            OverridableBeans.ALLOWED.forEach(entry -> classified.add(entry.type()
                    .getName()));
            classified.addAll(OverridableBeans.FORBIDDEN_TYPE_NAMES);

            // When
            Set<Class<?>> slots = KaslBeanSlots.declaredSlotTypes(getClass().getClassLoader());

            // Then
            assertThat(slots).extracting(Class::getName)
                    .allMatch(classified::contains);
        }

        @Test
        @DisplayName("목록의 타입은 모두 실제로 KASL이 두는 자리다")
        void declaredSlotTypes_listedTypes_areAllSlots() {
            // Given
            Set<String> slots = new HashSet<>();
            KaslBeanSlots.declaredSlotTypes(getClass().getClassLoader())
                    .forEach(type -> slots.add(type.getName()));

            // When
            List<String> listed = new ArrayList<>(OverridableBeans.FORBIDDEN_TYPE_NAMES);
            OverridableBeans.ALLOWED.forEach(entry -> listed.add(entry.type()
                    .getName()));

            // Then
            assertThat(slots).containsAll(listed);
        }
    }
}
