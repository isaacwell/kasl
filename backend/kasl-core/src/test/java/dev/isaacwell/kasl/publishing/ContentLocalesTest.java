package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.publishing.internal.ContentLocales;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.trash.TrashedItem;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 글의 언어와 사이트 언어 목록(테스트용 앱은 {@code [ko]}): 관리자 목록의 언어 필터, 꺼진 언어의 글 알림.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ContentLocalesTest {

    @Autowired
    private ContentLocales contentLocales;

    @Autowired
    private TestArticles articles;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private AdminTestClient admins;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
    }

    private static AdminPrincipal createAdmin() {
        return new AdminPrincipal(1, "editor", "편집자", 1, "콘텐츠 담당자", false, Set.of(new AdminPermission(
                TestAdminFeatures.MENU, PermissionAction.DELETE)), null);
    }

    /** 팝업존 공지 하나. 꺼진 언어로는 화면에서 만들 수 없어, 언어를 끄기 전에 만든 행처럼 DB에 넣는다. */
    private static void createPopupZoneItem(String locale) {
        TestArticles.db()
                .sql("""
                        INSERT INTO kasl.popup_zone_item (created_at, updated_at, version, title, placement, locale,
                                                          starts_at, sort_order)
                        VALUES (now(), now(), 0, 'Notice', 'TOP', :locale, now(), 1)
                        """)
                .param("locale", locale)
                .update();
    }

    @Nested
    @DisplayName("view 테스트")
    class ViewTest {

        @Test
        @DisplayName("사이트 언어와 함께, 사이트 언어 목록에 없는데 글이 남은 언어를 꺼진 언어로 준다")
        void view_articleInDisabledLocale_listsItAsDisabled() {
            // Given
            articles.create("한국어 글");
            articles.create(Locale.ENGLISH, "English post");

            // When
            ContentLocales.ContentLocalesView view = contentLocales.view();

            // Then
            assertThat(List.of(view.locales(), view.disabled())).containsExactly(List.of("ko"), List.of("en"));
        }

        @Test
        @DisplayName("휴지통의 글도 꺼진 언어로 센다(휴지통 화면의 언어 필터에서 고를 수 있게)")
        void view_trashedArticleInDisabledLocale_listsItAsDisabled() {
            // Given
            long id = articles.create(Locale.ENGLISH, "English post");
            articles.with(id, trash::moveToTrash);

            // When
            ContentLocales.ContentLocalesView view = contentLocales.view();

            // Then
            assertThat(view.disabled()).containsExactly("en");
        }

        @Test
        @DisplayName("팝업존 공지만 남은 언어도 꺼진 언어로 준다(팝업존 목록의 언어 필터에서 고를 수 있게)")
        void view_popupInDisabledLocale_listsItAsDisabled() {
            // Given
            createPopupZoneItem("en");

            // When
            ContentLocales.ContentLocalesView view = contentLocales.view();

            // Then
            assertThat(view.disabled()).containsExactly("en");
        }

        @Test
        @DisplayName("관리자 API는 로그인한 관리자에게 같은 값을 준다")
        void view_api_returnsLocales() {
            // Given
            articles.create(Locale.JAPANESE, "日本語");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");

            // When
            JsonNode body = browser.json(browser.get("/api/admin/content-locales"));

            // Then
            assertThat(List.of(body.get("locales")
                    .get(0)
                    .asString(),
                    body.get("disabled")
                            .get(0)
                            .asString()))
                    .containsExactly("ko", "ja");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("꺼진 언어의 글이 있는 종류마다 그 메뉴 담당자도 보는 알림 하나를 건수와 함께 낸다")
        void reviewAlerts_disabledLocaleArticles_alertPerTypeWithMenu() {
            // Given
            articles.create(Locale.ENGLISH, "First");
            articles.create(Locale.ENGLISH, "Second");
            articles.create("한국어 글");

            // When
            List<ReviewAlert> alerts = contentLocales.reviewAlerts();

            // Then
            assertThat(alerts).extracting(alert -> alert.type()
                    .code(), ReviewAlert::count, ReviewAlert::effectiveMenu)
                    .containsExactly(tuple("disabled-locale-content", 2,
                            TestAdminFeatures.MENU));
        }

        @Test
        @DisplayName("공개 상태가 없어도 언어가 있는 종류(팝업존)의 꺼진 언어 글을 알린다")
        void reviewAlerts_disabledLocalePopup_alertsWithItsMenu() {
            // Given
            createPopupZoneItem("en");
            createPopupZoneItem("ko");

            // When
            List<ReviewAlert> alerts = contentLocales.reviewAlerts();

            // Then
            assertThat(alerts).extracting(alert -> alert.type()
                    .code(), ReviewAlert::count, ReviewAlert::effectiveMenu)
                    .containsExactly(tuple("disabled-locale-content", 1, PopupZone.TYPE));
        }

        @Test
        @DisplayName("휴지통의 글만 있으면 알리지 않는다(목록에서 볼 수 없는 글이다)")
        void reviewAlerts_onlyTrashed_noAlert() {
            // Given
            long id = articles.create(Locale.ENGLISH, "English post");
            articles.with(id, trash::moveToTrash);

            // When
            List<ReviewAlert> alerts = contentLocales.reviewAlerts();

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("사이트 언어의 글만 있으면 알리지 않는다")
        void reviewAlerts_onlyEnabledLocale_noAlert() {
            // Given
            articles.create("한국어 글");

            // When
            List<ReviewAlert> alerts = contentLocales.reviewAlerts();

            // Then
            assertThat(alerts).isEmpty();
        }
    }

    @Nested
    @DisplayName("Trash.list 테스트")
    class TrashListTest {

        @Test
        @DisplayName("언어 필터를 주면 그 언어의 휴지통 글만, 글의 언어와 함께 준다")
        void list_localeFilter_returnsOnlyThatLocale() {
            // Given
            long english = articles.create(Locale.ENGLISH, "English post");
            articles.with(english, trash::moveToTrash);
            long korean = articles.create("한국어 글");
            articles.with(korean, trash::moveToTrash);

            // When
            List<TrashedItem> items = trash.list(createAdmin(), null, "en");

            // Then
            assertThat(items).extracting(TrashedItem::id, TrashedItem::locale)
                    .containsExactly(tuple(english, "en"));
        }

        @Test
        @DisplayName("관리자 API의 locale 쿼리도 같은 필터다")
        void list_apiLocaleParameter_filters() {
            // Given
            long english = articles.create(Locale.ENGLISH, "English post");
            articles.with(english, trash::moveToTrash);
            long korean = articles.create("한국어 글");
            articles.with(korean, trash::moveToTrash);
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            JsonNode body = browser.json(browser.get("/api/admin/trash?locale=ko"));

            // Then
            assertThat(List.of(body.get("totalItems")
                    .asLong(),
                    body.get("items")
                            .get(0)
                            .get("locale")
                            .asString()))
                    .containsExactly(1L, "ko");
        }
    }
}
