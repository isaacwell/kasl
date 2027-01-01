package dev.isaacwell.kasl.repotools.newsite;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.newsite.SiteQuestion;
import dev.isaacwell.kasl.newsite.SiteQuestion.Document;
import dev.isaacwell.kasl.newsite.SiteQuestions;

/** 생성기의 질문이 옮겨 적은 값이 저장소의 원본(문서의 제목, 앱의 형식)과 같은지 본다. */
class SiteQuestionSourcesTest {

    private static final Path ROOT = Path.of("../..");

    @Nested
    @DisplayName("document 테스트")
    class DocumentTest {

        @Test
        @DisplayName("질문이 가리키는 문서와 그 제목이 실제로 있다")
        void document_everyQuestion_pointsToExistingHeading() {
            // When
            List<Document> documents = SiteQuestions.all()
                    .stream()
                    .map(SiteQuestion::document)
                    .filter(Objects::nonNull)
                    .toList();

            // Then
            assertThat(documents).isNotEmpty()
                    .allSatisfy(document -> assertThat(Files.readAllLines(ROOT.resolve(document.path())))
                            .containsOnlyOnce("## " + document.heading()));
        }
    }

    @Nested
    @DisplayName("ADMIN_PATH_REGEX 테스트")
    class AdminPathRegexTest {

        @Test
        @DisplayName("생성기의 관리자 주소 형식은 앱이 받는 형식과 같다: 다르면 생성기가 받은 주소로 앱이 시작하지 않는다")
        void adminPathRegex_matchesApplication() throws IOException {
            // When
            String properties = Files.readString(ROOT.resolve(
                    "backend/kasl-core/src/main/java/dev/isaacwell/kasl/autoconfigure/KaslProperties.java"));

            // Then
            assertThat(properties).containsOnlyOnce("@Pattern(regexp = \"" + SiteQuestions.ADMIN_PATH_REGEX + "\"");
        }
    }
}
