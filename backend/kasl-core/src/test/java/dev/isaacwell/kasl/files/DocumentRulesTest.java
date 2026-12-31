package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.files.internal.DocumentRules;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

/**
 * 문서 규칙의 등록 검사. 잘못된 규칙은 앱이 시작하지 않게 한다.
 */
class DocumentRulesTest {

    private static final long SITE_MAX_BYTES = DataSize.ofMegabytes(20)
            .toBytes();

    private static final DocumentRule RULE = DocumentRule.of("notice", "form", Set.of(DocumentType.ZIP));

    private static DocumentRules createRules(DocumentRule... rules) {
        FileOwnerTypes ownerTypes = new FileOwnerTypes(List.of(FileOwnerType.of("notice", "notice")));
        return new DocumentRules(List.of(rules), ownerTypes, SITE_MAX_BYTES, false);
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("같은 자리의 규칙이 둘이면 거부한다")
        void constructor_duplicatedPlace_throwsIllegalStateException() {
            // Given
            DocumentRule duplicated = DocumentRule.of("notice", "form", Set.of(DocumentType.PDF));

            // When & Then
            assertThatThrownBy(() -> createRules(RULE, duplicated))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("notice, form");
        }

        @Test
        @DisplayName("등록하지 않은 글 종류의 규칙은 거부한다")
        void constructor_unknownOwnerType_throwsIllegalStateException() {
            // Given
            DocumentRule unknown = DocumentRule.of("unknown", "form", Set.of(DocumentType.PDF));

            // When & Then
            assertThatThrownBy(() -> createRules(unknown))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("FileOwnerType");
        }

        @Test
        @DisplayName("사이트 전체의 크기 한도를 넘는 규칙은 거부한다")
        void constructor_maxSizeOverSiteLimit_throwsIllegalStateException() {
            // Given
            DocumentRule tooLarge = RULE.withMaxSize(DataSize.ofMegabytes(21));

            // When & Then
            assertThatThrownBy(() -> createRules(tooLarge))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.files.document-max-size");
        }

        @Test
        @DisplayName("크기를 정하지 않은 규칙은 사이트 전체의 크기 한도를 따른다")
        void constructor_withoutMaxSize_usesSiteLimit() {
            // When
            DocumentRules rules = createRules(RULE);

            // Then
            assertThat(rules.find("notice", "form")).get()
                    .extracting(DocumentRules.Limits::maxBytes)
                    .isEqualTo(SITE_MAX_BYTES);
        }
    }

    @Nested
    @DisplayName("DocumentRule 생성자 테스트")
    class RuleConstructorTest {

        @Test
        @DisplayName("받을 형식이 없는 규칙은 거부한다")
        void documentRule_withoutTypes_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> DocumentRule.of("notice", "form", Set.of()))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("0바이트 한도는 거부한다")
        void documentRule_zeroMaxSize_throwsIllegalArgumentException() {
            // When & Then
            assertThatThrownBy(() -> RULE.withMaxSize(DataSize.ofBytes(0)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
