package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.popupzone.internal.PopupZoneItemEntity;
import dev.isaacwell.kasl.publishing.PublicContentSearch.Hit;
import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 공개 검색에 들어가는 콘텐츠 종류: 명시적으로 켠 종류의 공개된 글만 나온다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PublicContentSearchTest {

    @Autowired
    private PublicContentSearch search;

    @Autowired
    private ContentTables tables;

    @Autowired
    private Publishing publishing;

    @Autowired
    private TestArticles articles;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
    }

    private long createPublished(String title) {
        long id = articles.create(Locale.KOREAN, title);
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    /** 테스트 앱의 글 종류를 공개 검색을 켠 채로 등록한 검색. */
    private PublicContentSearch createSearchWithArticlesEnabled() {
        ContentType<TestArticle> article = ContentType.of(TestContentFeatures.ARTICLE, TestArticle.class,
                TestAdminFeatures.MENU, "test.article.label", TestArticle::getTitle)
                .publicContentWithSearch()
                .withHtmlColumns("body");
        return new PublicContentSearch(new ContentTypes(List.of(article)), tables);
    }

    @Nested
    @DisplayName("search 테스트")
    class SearchTest {

        @Test
        @DisplayName("공개 검색을 켜지 않은 종류의 글은 공개 상태여도 검색에 나오지 않는다")
        void search_typeNotOptedIn_returnsNothing() {
            // Given
            createPublished("회원 전용 안내");

            // When
            List<Hit> hits = search.search(Locale.KOREAN, "안내", 5);

            // Then
            assertThat(hits).isEmpty();
        }

        @Test
        @DisplayName("공개 검색을 켠 종류의 공개된 글은 검색에 나온다")
        void search_typeOptedIn_returnsPublishedPost() {
            // Given
            long id = createPublished("예배 시간 안내");

            // When
            List<Hit> hits = createSearchWithArticlesEnabled().search(Locale.KOREAN, "안내", 5);

            // Then
            assertThat(hits).extracting(Hit::id)
                    .containsExactly(id);
        }

        @Test
        @DisplayName("종류의 공개 조건이 거짓인 글은 공개 상태여도 나오지 않는다")
        void search_publicConditionFalse_omitsPost() {
            // Given
            long open = createPublished("열린 묶음의 안내");
            long closed = createPublished("닫힌 묶음의 안내");
            ContentType<TestArticle> article = ContentType.of(TestContentFeatures.ARTICLE, TestArticle.class,
                    TestAdminFeatures.MENU, "test.article.label", TestArticle::getTitle)
                    .publicContentWithSearch()
                    .withPublicCondition(id -> id != closed)
                    .withHtmlColumns("body");
            PublicContentSearch conditional = new PublicContentSearch(new ContentTypes(List.of(article)), tables);

            // When
            List<Hit> hits = conditional.search(Locale.KOREAN, "안내", 5);

            // Then
            assertThat(hits).extracting(Hit::id)
                    .containsExactly(open);
        }

        @ParameterizedTest
        @ValueSource(strings = {"R&D", "연구 지원", "3<5", "&lt;"})
        @DisplayName("본문의 &, <, 줄바꿈 없는 공백이 든 말을 찾고, 발췌에는 글자 참조 대신 그 글자가 나온다")
        void search_escapedText_findsPostWithPlainExcerpt(String query) {
            // Given
            long id = createPublished("제목에는 없는 낱말");
            articles.with(id, article -> article
                    .changeBody("<p>R&amp;D <strong>연구</strong>&nbsp;지원, 3&lt;5, 글자 &amp;lt;</p>", 1));

            // When
            List<Hit> hits = createSearchWithArticlesEnabled().search(Locale.KOREAN, query, 5);

            // Then
            assertThat(hits).extracting(Hit::excerpt)
                    .containsExactly("R&D 연구 지원, 3<5, 글자 &lt;");
        }

        @ParameterizedTest
        @ValueSource(strings = {"nbsp", "strong", "amp"})
        @DisplayName("태그 이름과 글자 참조의 이름으로는 찾지 않는다")
        void search_markupNames_returnsNothing(String query) {
            // Given
            long id = createPublished("제목에는 없는 낱말");
            articles.with(id, article -> article.changeBody("<p>R&amp;D <strong>연구</strong>&nbsp;지원</p>", 1));

            // When
            List<Hit> hits = createSearchWithArticlesEnabled().search(Locale.KOREAN, query, 5);

            // Then
            assertThat(hits).isEmpty();
        }

        @Test
        @DisplayName("공개 검색을 켠 종류여도 공개하지 않은 글은 나오지 않는다")
        void search_typeOptedInButDraft_returnsNothing() {
            // Given
            articles.create(Locale.KOREAN, "작성 중인 안내");

            // When
            List<Hit> hits = createSearchWithArticlesEnabled().search(Locale.KOREAN, "안내", 5);

            // Then
            assertThat(hits).isEmpty();
        }
    }

    @Nested
    @DisplayName("publicContentWithSearch 테스트")
    class PublicContentWithSearchTest {

        @Test
        @DisplayName("공개 상태가 없는 종류에는 공개 검색을 켤 수 없다")
        void publicContentWithSearch_notPublishable_throws() {
            // Given
            ContentType.VisibilityStep<PopupZoneItemEntity> step = ContentType.of("popup-zone",
                    PopupZoneItemEntity.class, "popup-zone", "kasl.popupzone.label", PopupZoneItemEntity::getTitle);

            // When & Then
            assertThatThrownBy(step::publicContentWithSearch).isInstanceOf(IllegalStateException.class);
        }
    }
}
