package dev.isaacwell.kasl.board;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 게시판 모듈의 운영 코드가 지키는 구조 규칙(ArchUnit).
 */
class BoardArchitectureTest {

    private static final String ROOT = "dev.isaacwell.kasl.board";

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
        @DisplayName("게시판 모듈은 요청 경로를 RequestPaths로만 읽는다: getRequestURI 등을 직접 부르는 필터·인터셉터·처리기가 없다")
        void production_rawRequestPath_isNotRead() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.requestPathIsReadThroughRequestPaths(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("게시판 모듈은 올린 파일의 내용을 파일 영역에서만 읽는다: 멀티파트 파트를 FileUploads에 넘긴다")
        void production_multipartContent_isReadByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.multipartContentIsReadByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("게시판 모듈은 본문 출력본(RenderedHtml)을 출력 코드에서만 만든다")
        void production_renderedHtml_isCreatedByRenderersOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("게시판 모듈은 악성프로그램 검사기를 파일 영역에서만 부른다")
        void production_malwareScan_isCalledByFilesOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.malwareScanIsCalledByFilesOnly(ROOT)
                    .check(classes);
        }

        @Test
        @DisplayName("게시판 모듈의 공개 타입은 internal 패키지의 타입을 메서드와 필드로 드러내지 않는다")
        void production_publicTypes_doNotExposeInternals() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.publicTypesDoNotExposeInternals(ROOT)
                    .check(classes);
        }
    }
}
