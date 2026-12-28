package dev.isaacwell.kasl.trash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.ContentPurgedEvent;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.testapp.TestPurgeEvents;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 휴지통: 옮기기, 목록, 복구, 영구 삭제와 관리자 API.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class TrashTest {

    private static final String TYPE = TestContentFeatures.ARTICLE;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private Publishing publishing;

    @Autowired
    private TestArticles articles;

    @Autowired
    private StoredFiles files;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private FakeImageProcessor imaging;

    @Autowired
    private TestPurgeEvents purgeEvents;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        imaging.reset();
        purgeEvents.clear();
        clock.reset();
    }

    private static AdminPrincipal createAdmin(PermissionAction... actions) {
        Set<AdminPermission> permissions = Set.of(actions)
                .stream()
                .map(action -> new AdminPermission(TestAdminFeatures.MENU, action))
                .collect(Collectors.toSet());
        return new AdminPrincipal(1, "editor", "편집자", 1, "콘텐츠 담당자", false, permissions, null);
    }

    private long createPublishedWithImage() {
        long id = articles.create("지울 글");
        StoredFile file = testFiles.uploadImage("사진.jpg", TestImages.jpeg(800, 600), "content", "행사장 전경", null);
        files.link(TestArticles.owner(id), "cover", List.of(file.id()));
        articles.with(id, article -> publishing.change(article, PublishStatus.PUBLISHED));
        return id;
    }

    /** slug가 같은 새 글이 그사이 생긴 휴지통 글. */
    private long createTrashedWithTakenSlug(String slug) {
        long trashed = articles.create("옛 글");
        articles.with(trashed, article -> article.changeSlug(slug));
        articles.with(trashed, trash::moveToTrash);
        long fresh = articles.create("새 글");
        articles.with(fresh, article -> article.changeSlug(slug));
        return trashed;
    }

    private long createTrashed(String title) {
        long id = articles.create(title);
        articles.with(id, trash::moveToTrash);
        return id;
    }

    @Nested
    @DisplayName("moveToTrash 테스트")
    class MoveToTrashTest {

        @Test
        @DisplayName("휴지통으로 옮긴 글은 기능의 조회에 나오지 않는다")
        void moveToTrash_post_disappearsFromQueries() {
            // Given
            long id = articles.create("지울 글");

            // When
            articles.with(id, trash::moveToTrash);

            // Then
            assertThat(articles.visible(id)).isFalse();
        }

        @Test
        @DisplayName("공개 중인 글을 옮기면 숨김으로 내려간다")
        void moveToTrash_publishedPost_becomesHidden() {
            // Given
            long id = createPublishedWithImage();

            // When
            articles.with(id, trash::moveToTrash);

            // Then
            assertThat(TestArticles.statusInDb(id)).isEqualTo("HIDDEN");
        }

        @Test
        @DisplayName("휴지통으로 옮기면 파일이 비공개가 된다")
        void moveToTrash_publishedPost_makesFilesPrivate() {
            // Given
            long id = createPublishedWithImage();
            StoredFile file = files.links(TestArticles.owner(id))
                    .get(0)
                    .file();

            // When
            articles.with(id, trash::moveToTrash);

            // Then
            assertThat(testFiles.reload(file)
                    .visibility()).isEqualTo(FileVisibility.PRIVATE);
        }

        @Test
        @DisplayName("휴지통 이동은 감사 로그에 남는다")
        void moveToTrash_post_isAudited() {
            // Given
            long id = articles.create("지울 글");

            // When
            articles.with(id, trash::moveToTrash);

            // Then
            assertThat(TestArticles.auditCount("content.trash", id)).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("그 메뉴의 삭제 권한이 있으면 제목과 자동 삭제 시각을 본다")
        void list_withDeletePermission_showsTitleAndPurgeTime() {
            // Given
            long id = createTrashed("지운 글");

            // When
            List<TrashedItem> items = trash.list(createAdmin(PermissionAction.DELETE), null);

            // Then
            assertThat(items).singleElement()
                    .extracting(TrashedItem::type, TrashedItem::id, TrashedItem::title, TrashedItem::purgeAt)
                    .containsExactly(TYPE, id, "지운 글", MutableClock.INITIAL.plus(Duration.ofDays(30)));
        }

        @Test
        @DisplayName("삭제 권한이 없는 메뉴의 글은 보이지 않는다")
        void list_withoutDeletePermission_isEmpty() {
            // Given
            createTrashed("지운 글");

            // When
            List<TrashedItem> items = trash.list(createAdmin(PermissionAction.VIEW, PermissionAction.UPDATE), null);

            // Then
            assertThat(items).isEmpty();
        }
    }

    @Nested
    @DisplayName("types 테스트")
    class TypesTest {

        @Test
        @DisplayName("삭제 권한이 있는 종류와 휴지통에 든 글 수를 알린다")
        void types_withDeletePermission_listsTypeWithCount() {
            // Given
            createTrashed("지운 글 하나");
            createTrashed("지운 글 둘");
            articles.create("멀쩡한 글");

            // When
            List<TrashedType> types = trash.types(createAdmin(PermissionAction.DELETE));

            // Then
            assertThat(types).filteredOn(type -> type.type()
                    .equals(TYPE))
                    .extracting(TrashedType::count)
                    .containsExactly(2L);
        }

        @Test
        @DisplayName("삭제 권한이 없는 메뉴의 종류는 나오지 않는다")
        void types_withoutDeletePermission_omitsType() {
            // Given
            createTrashed("지운 글");

            // When
            List<TrashedType> types = trash.types(createAdmin(PermissionAction.VIEW));

            // Then
            assertThat(types).extracting(TrashedType::type)
                    .doesNotContain(TYPE);
        }
    }

    @Nested
    @DisplayName("restore 테스트")
    class RestoreTest {

        @Test
        @DisplayName("복구하면 글이 다시 조회된다")
        void restore_trashedPost_isVisibleAgain() {
            // Given
            long id = createTrashed("지운 글");

            // When
            trash.restore(TYPE, id);

            // Then
            assertThat(articles.visible(id)).isTrue();
        }

        @Test
        @DisplayName("공개 중에 지운 글은 복구해도 다시 공개되지 않는다")
        void restore_postTrashedWhilePublished_staysHidden() {
            // Given
            long id = createPublishedWithImage();
            articles.with(id, trash::moveToTrash);

            // When
            trash.restore(TYPE, id);

            // Then
            assertThat(articles.get(id)
                    .getStatus()).isEqualTo(PublishStatus.HIDDEN);
        }

        @Test
        @DisplayName("그사이 같은 slug의 글이 생겼으면 409로 거부한다")
        void restore_slugTakenMeanwhile_isConflict() {
            // Given
            long trashed = articles.create("옛 글");
            articles.with(trashed, article -> article.changeSlug("greeting"));
            articles.with(trashed, trash::moveToTrash);
            long fresh = articles.create("새 글");
            articles.with(fresh, article -> article.changeSlug("greeting"));

            // When, Then
            assertThatThrownBy(() -> trash.restore(TYPE, trashed)).isInstanceOf(SlugConflictException.class)
                    .extracting(e -> ((SlugConflictException) e).slug())
                    .isEqualTo("greeting");
        }

        @Test
        @DisplayName("slug가 겹친 글은 새 slug를 주면 그 값으로 바꿔 복구한다")
        void restore_withNewSlug_restoresUnderNewSlug() {
            // Given
            long trashed = createTrashedWithTakenSlug("greeting");

            // When
            trash.restore(TYPE, trashed, "greeting-2");

            // Then
            assertThat(articles.get(trashed)
                    .getSlug()).isEqualTo("greeting-2");
        }

        @Test
        @DisplayName("새 slug도 이미 쓰이고 있으면 그 값으로 다시 충돌을 알린다")
        void restore_withTakenNewSlug_isSlugConflict() {
            // Given
            long trashed = createTrashedWithTakenSlug("greeting");
            long other = articles.create("다른 글");
            articles.with(other, article -> article.changeSlug("greeting-2"));

            // When, Then
            assertThatThrownBy(() -> trash.restore(TYPE, trashed, "greeting-2"))
                    .isInstanceOf(SlugConflictException.class)
                    .extracting(e -> ((SlugConflictException) e).slug())
                    .isEqualTo("greeting-2");
        }

        @Test
        @DisplayName("형식이 맞지 않는 새 slug는 받지 않는다")
        void restore_withMalformedSlug_isRejected() {
            // Given
            long trashed = createTrashedWithTakenSlug("greeting");

            // When, Then
            assertThatThrownBy(() -> trash.restore(TYPE, trashed, "Greeting 2"))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("휴지통에 없는 글은 404다")
        void restore_notInTrash_isNotFound() {
            // Given
            long id = articles.create("멀쩡한 글");

            // When, Then
            assertThatThrownBy(() -> trash.restore(TYPE, id)).isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("보관 기간 안의 글은 지우지 않는다")
        void purgeExpired_withinRetention_keepsPost() {
            // Given
            long id = createTrashed("지운 글");
            clock.advance(Duration.ofDays(29));

            // When
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.statusInDb(id)).isNotNull();
        }

        @Test
        @DisplayName("지울 글의 목록을 읽은 뒤에 복구된 글은 지우지 않는다")
        void purgeExpired_restoredAfterListRead_keepsPost() {
            // Given
            long id = createTrashed("복구하는 중인 글");
            clock.advance(Duration.ofDays(31));
            String restore = "UPDATE site.test_article SET deleted_at = NULL, deleted_by = NULL WHERE id = " + id;

            // When
            RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                    .database()
                    .superuserDataSource(), restore, trash::purgeExpired);

            // Then
            assertThat(TestArticles.statusInDb(id)).isNotNull();
        }

        @Test
        @DisplayName("보관 기간이 지난 글은 행을 지운다")
        void purgeExpired_afterRetention_deletesRow() {
            // Given
            long id = createTrashed("지운 글");
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.statusInDb(id)).isNull();
        }

        @Test
        @DisplayName("영구 삭제하면 그 글만 쓰던 파일도 지워진다")
        void purgeExpired_afterRetention_deletesFiles() {
            // Given
            long id = createPublishedWithImage();
            StoredFile file = files.links(TestArticles.owner(id))
                    .get(0)
                    .file();
            articles.with(id, trash::moveToTrash);
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();

            // Then
            assertThat(files.find(file.id())).isEmpty();
        }

        @Test
        @DisplayName("영구 삭제는 감사 로그에 남는다")
        void purgeExpired_afterRetention_isAudited() {
            // Given
            long id = createTrashed("지운 글");
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();

            // Then
            assertThat(TestArticles.auditCount("content.purge", id)).isEqualTo(1);
        }

        @Test
        @DisplayName("영구 삭제하면 글 밖에 딸린 것을 지우도록 영구 삭제 알림(ContentPurgedEvent)을 낸다")
        void purgeExpired_afterRetention_publishesPurgedEvent() {
            // Given
            long id = createTrashed("지운 글");
            clock.advance(Duration.ofDays(31));

            // When
            trash.purgeExpired();

            // Then
            assertThat(purgeEvents.received()).containsExactly(new ContentPurgedEvent(TYPE, id));
        }

        @Test
        @DisplayName("보관 기간 안의 글은 지우지 않으므로 영구 삭제 알림을 내지 않는다")
        void purgeExpired_withinRetention_publishesNothing() {
            // Given
            createTrashed("남는 글");
            clock.advance(Duration.ofDays(29));

            // When
            trash.purgeExpired();

            // Then
            assertThat(purgeEvents.received()).isEmpty();
        }
    }

    @Nested
    @DisplayName("휴지통 API 테스트")
    class TrashApiTest {

        @Test
        @DisplayName("목록은 삭제 권한이 있는 종류의 글을 쪽 모양으로 준다")
        void list_withDeletePermission_returnsPage() {
            // Given
            long id = createTrashed("지운 글");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            JsonNode body = browser.json(browser.get("/api/admin/trash"));

            // Then
            assertThat(List.of(body.get("totalItems")
                    .asLong(),
                    body.get("items")
                            .get(0)
                            .get("id")
                            .asLong()))
                    .containsExactly(1L, id);
        }

        @Test
        @DisplayName("목록의 글에는 옮긴 관리자의 id와 이름이 함께 온다")
        void list_itemTrashedByAdmin_carriesAdminName() {
            // Given
            long id = createTrashed("지운 글");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");
            TestArticles.db()
                    .sql("UPDATE site.test_article SET deleted_by = :admin WHERE id = :id")
                    .param("admin", browser.admin()
                            .id())
                    .param("id", id)
                    .update();
            String name = TestArticles.db()
                    .sql("SELECT display_name FROM kasl.admin_user WHERE id = :admin")
                    .param("admin", browser.admin()
                            .id())
                    .query(String.class)
                    .single();

            // When
            JsonNode item = browser.json(browser.get("/api/admin/trash"))
                    .get("items")
                    .get(0);

            // Then
            assertThat(List.of(item.get("deletedBy")
                    .asString(),
                    item.get("deletedByName")
                            .asString()))
                    .containsExactly(Long.toString(browser.admin()
                            .id()), name);
        }

        @Test
        @DisplayName("종류 목록은 삭제 권한이 있는 종류의 이름과 글 수를 준다")
        void types_withDeletePermission_returnsTypes() {
            // Given
            createTrashed("지운 글");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            JsonNode body = browser.json(browser.get("/api/admin/trash/types"));

            // Then
            assertThat(body.valueStream()
                    .filter(type -> type.get("type")
                            .asString()
                            .equals(TYPE))
                    .map(type -> type.get("typeLabel")
                            .asString()
                            .isBlank() + ":"
                            + type.get("count")
                                    .asLong()))
                    .containsExactly("false:1");
        }

        @Test
        @DisplayName("slug가 겹친 글의 복구는 409 slug-conflict와 겹친 slug를 준다")
        void restore_slugTaken_isSlugConflictWithSlug() {
            // Given
            long id = createTrashedWithTakenSlug("greeting");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            MockHttpServletResponse response = browser.post("/api/admin/trash/" + TYPE + "/" + id + "/restore");

            // Then
            JsonNode problem = browser.json(response);
            assertThat(List.of(Integer.toString(response.getStatus()), problem.get("code")
                    .asString(),
                    problem.get("slug")
                            .asString()))
                    .containsExactly("409", "slug-conflict", "greeting");
        }

        @Test
        @DisplayName("새 slug를 본문으로 보내면 그 값으로 복구한다")
        void restore_withSlugInBody_succeeds() {
            // Given
            long id = createTrashedWithTakenSlug("greeting");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/trash/" + TYPE + "/" + id + "/restore",
                    "{\"slug\":\"greeting-2\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("삭제 권한이 없는 관리자의 복구는 403이다")
        void restore_withoutDeletePermission_isForbidden() {
            // Given
            long id = createTrashed("지운 글");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW");

            // When
            MockHttpServletResponse response = browser.post("/api/admin/trash/" + TYPE + "/" + id + "/restore");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("삭제 권한이 있는 관리자는 복구할 수 있다")
        void restore_withDeletePermission_succeeds() {
            // Given
            long id = createTrashed("지운 글");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            MockHttpServletResponse response = browser.post("/api/admin/trash/" + TYPE + "/" + id + "/restore");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("영구 삭제는 삭제 권한이 있어도 최고관리자가 아니면 403이다")
        void purge_byNonSuperAdmin_isForbidden() {
            // Given
            long id = createTrashed("지운 글");
            AdminBrowser browser = admins.loginWith(TestAdminFeatures.MENU + ":VIEW",
                    TestAdminFeatures.MENU + ":DELETE");

            // When
            MockHttpServletResponse response = browser.delete("/api/admin/trash/" + TYPE + "/" + id);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자는 영구 삭제할 수 있다")
        void purge_bySuperAdmin_deletesRow() {
            // Given
            long id = createTrashed("지운 글");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.delete("/api/admin/trash/" + TYPE + "/" + id);

            // Then
            assertThat(TestArticles.statusInDb(id)).isNull();
        }
    }
}
