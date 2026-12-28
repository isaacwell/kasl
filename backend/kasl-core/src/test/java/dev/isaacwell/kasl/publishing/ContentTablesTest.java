package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.trash.Trashable;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 콘텐츠 종류의 등록과 테이블이 맞는지 보는 시작 검사.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ContentTablesTest {

    @Autowired
    private ContentTables tables;

    @Autowired
    private ContentTypes types;

    /** 공개 상태와 휴지통의 열이 없는 테이블(site.test_note)을 가리키는 테스트용 종류. */
    @Table(name = "test_note")
    static class MisplacedArticle extends Publishable implements Trashable {

        @Override
        public @Nullable Instant getDeletedAt() {
            return null;
        }

        @Override
        public void markDeleted(Instant at, @Nullable Long by) {
        }
    }

    /** 없는 테이블을 가리키는 테스트용 종류. */
    @Table(name = "no_such_table")
    static class MissingTableArticle extends Publishable {
    }

    @Nested
    @DisplayName("missingColumns 테스트")
    class MissingColumnsTest {

        @Test
        @DisplayName("등록된 종류의 테이블에는 빠진 열이 없다")
        void missingColumns_registeredTypes_haveNone() {
            // Given
            List<ContentType<?>> registered = types.all();

            // When
            List<String> missing = registered.stream()
                    .flatMap(type -> tables.missingColumns(type)
                            .stream())
                    .toList();

            // Then
            assertThat(missing).isEmpty();
        }

        @Test
        @DisplayName("공개 상태·휴지통·본문의 열이 없는 테이블은 빠진 열을 모두 알린다")
        void missingColumns_tableWithoutContentColumns_listsThem() {
            // Given
            ContentType<MisplacedArticle> type = ContentType
                    .of("misplaced", MisplacedArticle.class, "test", "test.label", article -> "")
                    .publicContent()
                    .withHtmlColumns("body");
            // title 열은 있고 body 열은 없다.

            // When
            List<String> missing = tables.missingColumns(type);

            // Then
            assertThat(missing).containsExactly("site.test_note.status 열이 없습니다",
                    "site.test_note.published_at 열이 없습니다", "site.test_note.scheduled_at 열이 없습니다",
                    "site.test_note.locale 열이 없습니다", "site.test_note.translation_group_id 열이 없습니다",
                    "site.test_note.deleted_at 열이 없습니다", "site.test_note.deleted_by 열이 없습니다",
                    "site.test_note.body 열이 없습니다", "site.test_note.html_sanitizer_version 열이 없습니다");
        }

        @Test
        @DisplayName("테이블이 없으면 그렇게 알린다")
        void missingColumns_missingTable_isReported() {
            // Given
            ContentType<MissingTableArticle> type = ContentType.of("missing-table", MissingTableArticle.class, "test",
                    "test.label", article -> "")
                    .publicContent();

            // When
            List<String> missing = tables.missingColumns(type);

            // Then
            assertThat(missing).containsExactly("site.no_such_table 테이블이 없습니다");
        }
    }
}
