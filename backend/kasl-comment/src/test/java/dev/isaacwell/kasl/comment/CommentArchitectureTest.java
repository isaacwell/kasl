package dev.isaacwell.kasl.comment;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import dev.isaacwell.kasl.test.KaslArchitectureRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 댓글 모듈의 운영 코드가 지키는 구조 규칙(ArchUnit).
 */
class CommentArchitectureTest {

    private static final String ROOT = "dev.isaacwell.kasl.comment";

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
    @DisplayName("본문 출력본 테스트")
    class RenderedHtmlTest {

        @Test
        @DisplayName("댓글 모듈은 본문 출력본(RenderedHtml)을 직접 만들지 않는다")
        void production_renderedHtml_isCreatedByRenderersOnly() {
            // Given
            JavaClasses classes = importProduction();

            // When, Then
            KaslArchitectureRules.renderedHtmlIsCreatedByRenderersOnly(ROOT)
                    .check(classes);
        }
    }
}
