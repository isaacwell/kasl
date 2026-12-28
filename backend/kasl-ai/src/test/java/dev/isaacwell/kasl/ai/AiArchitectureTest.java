package dev.isaacwell.kasl.ai;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * AI 모듈의 경계 규칙(ArchUnit): 공개 API({@code dev.isaacwell.kasl.ai})와 구현({@code …ai.internal}), 코어 내부와의 경계, 공급자 SDK는 공급자 모듈만
 * 쓴다는 약속.
 */
class AiArchitectureTest {

    private static final String MODULE = "dev.isaacwell.kasl.ai";

    private static final String MODULE_INTERNAL = MODULE + ".internal..";

    private static final String SITE_ROLE = MODULE + ".testapp";

    private static JavaClasses importProduction() {
        JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(MODULE);
        if (classes.isEmpty()) {
            throw new IllegalStateException("검사할 클래스를 찾지 못했습니다: " + MODULE);
        }
        return classes;
    }

    @Nested
    @DisplayName("모듈의 경계 테스트")
    class ModuleBoundaryTest {

        @Test
        @DisplayName("AI 모듈은 코어의 internal 패키지를 쓰지 않는다")
        void aiModule_coreInternals_areNotUsed() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE + "..")
                    .should()
                    .dependOnClassesThat(DescribedPredicate.describe("코어의 internal 패키지에 있습니다",
                            (JavaClass target) -> target.getPackageName()
                                    .startsWith("dev.isaacwell.kasl.")
                                    && target.getPackageName()
                                            .matches(".*\\.internal(\\..*)?")
                                    && !target.getPackageName()
                                            .startsWith(MODULE + ".")))
                    .as("AI 모듈은 코어의 internal 패키지를 쓰지 않습니다")
                    .check(classes);
        }

        @Test
        @DisplayName("사이트가 쓰는 공개 타입은 구현(internal)에 기대지 않는다(자동 구성만 예외)")
        void publicTypes_moduleInternals_areNotUsed() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE)
                    .and()
                    .doNotHaveSimpleName("KaslAiAutoConfiguration")
                    .and()
                    .haveNameNotMatching(".*KaslAiAutoConfiguration\\$.*")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage(MODULE_INTERNAL)
                    .as("AI 모듈의 공개 타입은 internal 패키지에 기대지 않습니다")
                    .check(classes);
        }

        @Test
        @DisplayName("모듈은 요청 경로를 RequestPaths로만 읽는다(인코딩한 경로가 검사를 건너뛰지 않게)")
        void aiModule_rawRequestPath_isNotRead() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.requestPathIsReadThroughRequestPaths(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("AI 모듈은 올린 파일의 내용을 파일 영역에서만 읽는다: 멀티파트 파트를 FileUploads에 넘긴다")
        void production_multipartContent_isReadByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.multipartContentIsReadByFilesOnly(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("AI 모듈은 본문 출력본(RenderedHtml)을 출력 코드에서만 만든다")
        void production_renderedHtml_isCreatedByRenderersOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly("dev.isaacwell.kasl.ai")
                    .check(classes);
        }

        @Test
        @DisplayName("AI 모듈은 악성프로그램 검사기를 파일 영역에서만 부른다")
        void production_malwareScan_isCalledByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("AI 모듈의 공개 타입은 internal 패키지의 타입을 메서드와 필드로 드러내지 않는다")
        void production_publicTypes_doNotExposeInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.publicTypesDoNotExposeInternals(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("AI 모듈의 테이블은 JPA 엔티티로 만들지 않는다(JdbcClient로 쓴다)")
        void aiModule_jpaEntities_areNotDeclared() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE + "..")
                    .should()
                    .beAnnotatedWith(Entity.class)
                    .as("AI 모듈은 JPA 엔티티를 두지 않습니다")
                    .check(classes);
        }

        @Test
        @DisplayName("kasl-ai는 공급자 SDK를 쓰지 않는다(공급자 인터페이스까지만 두고 구현은 공급자 모듈에)")
        void aiModule_providerSdks_areNotUsed() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.onlyAiProviderModulesUseAiSdks(MODULE)
                    .check(classes);
        }

        @Test
        @DisplayName("kasl-ai는 HTTP 클라이언트를 직접 쓰지 않는다(공급자 호출은 공급자 모듈의 SDK로만)")
        void aiModule_httpClient_isNotUsed() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            noClasses().that()
                    .resideInAPackage(MODULE + "..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage("java.net.http..", "okhttp3..")
                    .as("kasl-ai는 java.net.http와 OkHttp를 쓰지 않습니다")
                    .check(classes);
        }
    }

    @Nested
    @DisplayName("사이트 역할 코드의 경계 테스트")
    class SiteRoleBoundaryTest {

        @Test
        @DisplayName("사이트 역할을 하는 테스트용 앱은 코어와 AI 모듈의 internal 패키지 없이 연결 지점을 쓴다")
        void siteRoleCode_internals_areNotUsed() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackages(SITE_ROLE);

            // When, Then
            KaslArchitectureRules.siteDoesNotUseCoreInternals(SITE_ROLE)
                    .allowEmptyShould(false)
                    .check(classes);
        }

        @Test
        @DisplayName("사이트 역할 코드는 AI 공급자 SDK와 범용 LLM 프레임워크를 직접 쓰지 않는다")
        void siteRoleCode_aiSdks_areNotUsed() {
            // Given
            JavaClasses classes = new ClassFileImporter().importPackages(SITE_ROLE);

            // When, Then
            KaslArchitectureRules.siteDoesNotUseAiSdks(SITE_ROLE)
                    .check(classes);
        }
    }
}
