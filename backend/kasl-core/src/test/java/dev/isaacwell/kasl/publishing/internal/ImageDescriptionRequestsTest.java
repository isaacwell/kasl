package dev.isaacwell.kasl.publishing.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.ImageDescription;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.trash.Trash;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 이미지 설명 요청이 남은 글: 그 종류의 메뉴를 고칠 수 있는 관리자의 알림과 목록. 설명을 입력하면 둘 다 사라진다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ImageDescriptionRequestsTest {

    private static final String MENU_ALERTS = "/api/admin/dashboard/menu-alerts";

    private static final String REVIEW_ALERTS = "/api/admin/dashboard/review-alerts";

    private static final String KIND = "image-description-requested";

    private static final String ROLE = "cover";

    @Autowired
    private TestArticles articles;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private StoredFileOperations files;

    @Autowired
    private Trash trash;

    @Autowired
    private AdminTestClient admins;

    /** 다른 테스트가 이미지 처리의 실패를 정해 둔 채 끝났을 수 있다 */
    @Autowired
    private FakeImageProcessor imaging;

    @BeforeEach
    void cleanUp() {
        imaging.reset();
        TestArticles.cleanUp();
    }

    private String link(long articleId) {
        StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(800, 600), "content", null, null);
        List<String> ids = new ArrayList<>(files.links(TestArticles.owner(articleId), ROLE)
                .stream()
                .map(link -> link.file()
                        .id())
                .toList());
        ids.add(file.id());
        files.link(TestArticles.owner(articleId), ROLE, ids);
        return file.id();
    }

    private String requestDescription(long articleId) {
        String image = link(articleId);
        files.describe(TestArticles.owner(articleId), ROLE, image, ImageDescription.requested());
        return image;
    }

    private static List<String> alerts(AdminBrowser browser, String path) {
        return browser.json(browser.get(path))
                .valueStream()
                .filter(alert -> KIND.equals(alert.path("kind")
                        .asString()))
                .map(alert -> alert.path("count")
                        .asString() + " "
                        + alert.path("link")
                                .asString()
                        + " " + alert.path("message")
                                .asString())
                .toList();
    }

    private static List<String> posts(AdminBrowser browser) {
        return browser.json(browser.get(ImageDescriptionRequestsController.PATH))
                .valueStream()
                .map((JsonNode post) -> post.path("type")
                        .asString() + " "
                        + post.path("id")
                                .asString()
                        + " " + post.path("title")
                                .asString()
                        + " " + post.path("imageCount")
                                .asString())
                .toList();
    }

    @Nested
    @DisplayName("menuAlerts 테스트")
    class MenuAlertsTest {

        @Test
        @DisplayName("설명 요청이 남은 글이 있으면 그 메뉴를 고칠 수 있는 관리자에게 글 수를 알린다")
        void menuAlerts_editor_countsPosts() {
            // Given
            long first = articles.create("행사 안내");
            requestDescription(first);
            requestDescription(first);
            requestDescription(articles.create("채용 공고"));
            AdminBrowser editor = admins.loginWith(TestAdminFeatures.MENU + ":VIEW", TestAdminFeatures.MENU
                    + ":UPDATE");

            // When
            List<String> found = alerts(editor, MENU_ALERTS);

            // Then
            assertThat(found).singleElement()
                    .asString()
                    .startsWith("2 image-descriptions ")
                    .endsWith("설명을 기다리는 이미지가 있는 글이 2건 있습니다. 이미지 설명을 입력해 주세요.");
        }

        @Test
        @DisplayName("조회만 하는 관리자에게는 알리지 않는다: 설명을 입력할 수 없다")
        void menuAlerts_viewerOnly_isEmpty() {
            // Given
            requestDescription(articles.create("행사 안내"));
            AdminBrowser viewer = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");

            // When
            List<String> found = alerts(viewer, MENU_ALERTS);

            // Then
            assertThat(found).isEmpty();
        }

        @Test
        @DisplayName("설명을 입력하면 알림과 목록에서 사라진다")
        void menuAlerts_described_disappears() {
            // Given
            long id = articles.create("행사 안내");
            String image = requestDescription(id);
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();
            List<String> before = alerts(superAdmin, REVIEW_ALERTS);

            // When
            files.describe(TestArticles.owner(id), ROLE, image, ImageDescription.described("행사장 입구"));

            // Then
            assertThat(List.of(before.size(), alerts(superAdmin, REVIEW_ALERTS).size(), posts(superAdmin).size()))
                    .containsExactly(1, 0, 0);
        }
    }

    @Nested
    @DisplayName("requested 테스트")
    class RequestedTest {

        @Test
        @DisplayName("고칠 수 있는 종류의 글을 제목·기다리는 이미지 수와 함께 준다. 설명을 정하지 않은 이미지는 세지 않는다")
        void requested_editor_listsPosts() {
            // Given
            long id = articles.create("행사 안내");
            requestDescription(id);
            requestDescription(id);
            link(articles.create("설명을 정하지 않은 글"));
            AdminBrowser editor = admins.loginWith(TestAdminFeatures.MENU + ":VIEW", TestAdminFeatures.MENU
                    + ":UPDATE");

            // When
            List<String> found = posts(editor);

            // Then
            assertThat(found).containsExactly(TestContentFeatures.ARTICLE + " " + id + " 행사 안내 2");
        }

        @Test
        @DisplayName("그 종류의 수정 권한이 없으면 글을 주지 않는다")
        void requested_withoutUpdate_isEmpty() {
            // Given
            requestDescription(articles.create("행사 안내"));
            AdminBrowser viewer = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");
            AdminBrowser other = admins.loginWith(TestAdminFeatures.OPERATION_MENU + ":VIEW");

            // When
            List<Integer> found = List.of(posts(viewer).size(), posts(other).size());

            // Then
            assertThat(found).containsExactly(0, 0);
        }

        @Test
        @DisplayName("휴지통의 글은 알림과 목록에서 뺀다")
        void requested_trashed_isEmpty() {
            // Given
            long id = articles.create("행사 안내");
            requestDescription(id);
            articles.with(id, trash::moveToTrash);
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();

            // When
            List<Integer> found = List.of(posts(superAdmin).size(), alerts(superAdmin, REVIEW_ALERTS).size());

            // Then
            assertThat(found).containsExactly(0, 0);
        }
    }
}
