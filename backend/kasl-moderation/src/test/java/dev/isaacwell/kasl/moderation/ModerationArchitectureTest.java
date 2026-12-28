package dev.isaacwell.kasl.moderation;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 신고·임시조치 모듈의 운영 코드가 지키는 구조 규칙(ArchUnit).
 */
class ModerationArchitectureTest {

    private static final String ROOT = "dev.isaacwell.kasl.moderation";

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
    @DisplayName("업로드 테스트")
    class UploadTest {

        @Test
        @DisplayName("기관 요청 서류는 파트째 FileUploads에 넘긴다: 모듈이 올린 파일의 내용을 직접 읽지 않는다")
        void production_multipartContent_isReadByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.multipartContentIsReadByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("모듈은 악성프로그램 검사기를 직접 부르지 않는다")
        void production_malwareScan_isCalledByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("신고 모듈은 본문 출력본(RenderedHtml)을 직접 만들지 않는다")
        void production_renderedHtml_isCreatedByRenderersOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("신고 모듈의 공개 타입은 internal 패키지의 타입을 메서드와 필드로 드러내지 않는다")
        void production_publicTypes_doNotExposeInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.publicTypesDoNotExposeInternals(ROOT)
                    .check(classes);
        }
    }
}
