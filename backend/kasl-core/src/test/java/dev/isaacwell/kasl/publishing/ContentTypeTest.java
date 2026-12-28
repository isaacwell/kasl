package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 콘텐츠 종류에 붙는 사실(공개 범위, 공개 검색, 번역 만들기)을 한 곳에서 고르는 등록.
 */
class ContentTypeTest {

    private static ContentType.VisibilityStep<TestArticle> createArticleStep() {
        return ContentType.of("test-article", TestArticle.class, "test", "test.label", TestArticle::getTitle);
    }

    private static TranslationSource createTranslationSource() {
        return TranslationSource.of(id -> new TranslationText("제목", "<p>본문</p>"),
                (admin, sourceId, target, title, body) -> sourceId + 1);
    }

    @Nested
    @DisplayName("membersOnly 테스트")
    class MembersOnlyTest {

        @Test
        @DisplayName("회원 전용 종류는 공개 범위가 회원 전용이고 공개 검색에 들어가지 않는다")
        void membersOnly_anyAccess_isMembersOnlyWithoutSearch() {
            // Given
            ContentType.VisibilityStep<TestArticle> step = createArticleStep();

            // When
            ContentType<TestArticle> type = step.membersOnly((id, memberId) -> true);

            // Then
            assertThat(type.visibility()
                    .membersOnly()).isTrue();
            assertThat(type.publicSearch()).isFalse();
        }

        @Test
        @DisplayName("회원 전용 종류의 글은 비회원에게 보이지 않고, 권한 판단이 참인 회원에게만 보인다")
        void membersOnly_accessCheck_decidesViewer() {
            // Given
            ContentType<TestArticle> type = createArticleStep().membersOnly((id, memberId) -> memberId == 7L);

            // When
            boolean guest = type.visibility()
                    .viewableBy(1, null);
            boolean allowed = type.visibility()
                    .viewableBy(1, 7L);
            boolean denied = type.visibility()
                    .viewableBy(1, 8L);

            // Then
            assertThat(guest).isFalse();
            assertThat(allowed).isTrue();
            assertThat(denied).isFalse();
        }

        @Test
        @DisplayName("공개 범위는 뒤에 붙이는 설정(HTML 열, slug, 번역)을 거쳐도 그대로 남는다")
        void membersOnly_laterOptions_keepVisibility() {
            // Given
            ContentType<TestArticle> type = createArticleStep().membersOnly((id, memberId) -> true);

            // When
            ContentType<TestArticle> configured = type.withHtmlColumns("body")
                    .withSlugColumn("slug")
                    .withTranslation(createTranslationSource());

            // Then
            assertThat(configured.visibility()
                    .membersOnly()).isTrue();
        }

        @Test
        @DisplayName("회원 전용 종류의 공개 범위는 엔티티의 테이블을 스스로 담는다(다시 적지 않는다)")
        void membersOnly_entityTable_isCarried() {
            // Given
            ContentType.VisibilityStep<TestArticle> step = createArticleStep();

            // When
            ContentType<TestArticle> type = step.membersOnly((id, memberId) -> true);

            // Then
            assertThat(type.visibility()
                    .tables()).containsExactly(type.table());
        }
    }

    @Nested
    @DisplayName("ContentVisibility.membersOnly 테스트")
    class VisibilityMembersOnlyTest {

        @Test
        @DisplayName("콘텐츠 종류가 아닌 회원 글은 글을 담은 테이블을 필수로 적는다")
        void membersOnly_tables_areKept() {
            // Given
            ContentVisibility.MemberAccess access = (id, memberId) -> true;

            // When
            ContentVisibility visibility = ContentVisibility.membersOnly(access, "site.member_post",
                    "site.member_post_body");

            // Then
            assertThat(visibility.membersOnly()).isTrue();
            assertThat(visibility.tables()).containsExactly("site.member_post", "site.member_post_body");
        }

        @Test
        @DisplayName("스키마를 붙이지 않았거나 대문자가 섞인 테이블 이름은 받지 않는다")
        void membersOnly_malformedTable_throws() {
            // Given
            ContentVisibility.MemberAccess access = (id, memberId) -> true;

            // When & Then
            assertThatThrownBy(() -> ContentVisibility.membersOnly(access, "member_post"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("member_post");
            assertThatThrownBy(() -> ContentVisibility.membersOnly(access, "site.Member_Post"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("누구나 보는 콘텐츠는 막을 테이블이 없다")
        void publicContent_tables_areEmpty() {
            // When
            ContentVisibility visibility = ContentVisibility.publicContent();

            // Then
            assertThat(visibility.tables()).isEmpty();
        }
    }

    @Nested
    @DisplayName("publicContent 테스트")
    class PublicContentTest {

        @Test
        @DisplayName("누구나 보는 종류는 비회원에게도 보이고 공개 검색은 고를 때만 들어간다")
        void publicContent_guest_isViewableWithoutSearch() {
            // Given
            ContentType.VisibilityStep<TestArticle> step = createArticleStep();

            // When
            ContentType<TestArticle> type = step.publicContent();

            // Then
            assertThat(type.visibility()
                    .viewableBy(1, null)).isTrue();
            assertThat(type.publicSearch()).isFalse();
        }
    }

    @Nested
    @DisplayName("withTranslation 테스트")
    class WithTranslationTest {

        @Test
        @DisplayName("번역 연결을 붙인 종류는 그 연결을 내놓고, 붙이지 않은 종류는 비어 있다")
        void withTranslation_attached_isExposed() {
            // Given
            TranslationSource source = createTranslationSource();
            ContentType<TestArticle> type = createArticleStep().publicContent();

            // When
            ContentType<TestArticle> translated = type.withTranslation(source);

            // Then
            assertThat(translated.translation()).containsSame(source);
            assertThat(type.translation()).isEmpty();
        }

        @Test
        @DisplayName("공개 상태가 없는 종류에는 번역 만들기를 붙일 수 없다")
        void withTranslation_notPublishable_throws() {
            // Given
            ContentType<PopupZoneItemEntity> type = ContentType.of("popup-zone", PopupZoneItemEntity.class,
                    "popup-zone", "kasl.popupzone.label", PopupZoneItemEntity::getTitle)
                    .publicContent();
            TranslationSource source = createTranslationSource();

            // When & Then
            assertThatThrownBy(() -> type.withTranslation(source)).isInstanceOf(IllegalStateException.class);
        }
    }
}
