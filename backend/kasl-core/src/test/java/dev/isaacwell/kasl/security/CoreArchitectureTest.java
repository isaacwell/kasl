package dev.isaacwell.kasl.security;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 코어의 운영 코드가 지키는 구조 규칙(ArchUnit).
 */
class CoreArchitectureTest {

    private static final String ROOT = "dev.isaacwell.kasl";

    private static JavaClasses importProduction() {
        JavaClasses classes = new ClassFileImporter().withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_JARS)
                .importPackages(ROOT);
        if (classes.isEmpty()) {
            throw new IllegalStateException("검사할 클래스를 찾지 못했습니다: " + ROOT);
        }
        return classes;
    }

    @Nested
    @DisplayName("요청 경로 테스트")
    class RequestPathTest {

        @Test
        @DisplayName("코어는 요청 경로를 RequestPaths로만 읽는다: getRequestURI 등을 직접 부르는 필터·인터셉터·처리기가 없다")
        void production_rawRequestPath_isNotRead() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.requestPathIsReadThroughRequestPaths(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("코어는 올린 파일의 내용을 파일 영역에서만 읽는다: 멀티파트 파트를 FileUploads에 넘긴다")
        void production_multipartContent_isReadByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.multipartContentIsReadByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("코어는 본문 출력본(RenderedHtml)을 출력 코드에서만 만든다")
        void production_renderedHtml_isCreatedByRenderersOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("코어는 악성프로그램 검사기를 파일 영역에서만 부른다")
        void production_malwareScan_isCalledByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("코어의 잠금을 붙인 예약 작업은 기본형을 반환하지 않는다")
        void production_lockedJobs_doNotReturnPrimitives() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.lockedJobsDoNotReturnPrimitives(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("코어의 공개 타입은 internal 패키지의 타입을 메서드와 필드로 드러내지 않는다")
        void production_publicTypes_doNotExposeInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.publicTypesDoNotExposeInternals(ROOT)
                    .check(classes);
        }
    }

    @Nested
    @DisplayName("개인정보 기록 영역 테스트")
    class PrivacyAreaTest {

        @Test
        @DisplayName("개인정보 기록 영역은 자동 삭제 보류에 기대지 않는다: 보류 쪽이 연결을 구현한다")
        void privacy_retention_isNotDependedOn() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            ArchRuleDefinition.noClasses()
                    .that()
                    .resideInAPackage(ROOT + ".privacy..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(ROOT + ".retention..")
                    .check(classes);
        }

        @Test
        @DisplayName("개인정보 기록 영역의 내부 패키지는 그 영역과 자동 설정만 쓴다")
        void privacyInternal_outsideArea_isNotUsed() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            ArchRuleDefinition.noClasses()
                    .that()
                    .resideOutsideOfPackages(ROOT + ".privacy..", ROOT + ".autoconfigure..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage(ROOT + ".privacy.internal..")
                    .check(classes);
        }
    }
}
