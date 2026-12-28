package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.zaxxer.hikari.HikariDataSource;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestMembersOnlyFeatures;
import dev.isaacwell.kasl.web.internal.Sitemap;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원만 보는 글의 공개 노출을 코어가 JDBC 층에서 막는지. 테스트용 앱의 {@code test-member-note}(콘텐츠 종류)와 {@code test-member-memo}(콘텐츠 종류가 아닌 회원
 * 글)는 일부러 공개 API, {@code /api} 밖의 컨트롤러, 첫 HTML·sitemap 제공자, RSS, {@code @Async}를 잘못 둔
 * 기능이다({@link TestMembersOnlyFeatures}).
 */
// 언어 둘과 회원 메모의 라우트가 있는 첫 HTML 테스트의 설정(같은 앱 컨텍스트)을 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class MembersOnlyExposureTest {

    private static final String TITLE = "회원에게만 보일 메모";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestMemberNoteRepository notes;

    @Autowired
    private TestArticles articles;

    @Autowired
    private Publishing publishing;

    @Autowired
    private StoredFiles files;

    @Autowired
    private Sitemap sitemap;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private TestMembersOnlyFeatures.AsyncNotes asyncNotes;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        sitemap.invalidate();
    }

    private long createPublishedNote() {
        TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        Long id = transactions.execute(status -> {
            TestMemberNote note = notes.save(new TestMemberNote(TITLE));
            publishing.change(note, PublishStatus.PUBLISHED);
            return note.getId();
        });
        if (id == null) {
            throw new IllegalStateException("id가 없습니다");
        }
        return id;
    }

    private static void createMemo() {
        TestArticles.db()
                .sql("INSERT INTO site.test_member_memo (id, title) VALUES (1, :title) ON CONFLICT (id) DO NOTHING")
                .param("title", TITLE)
                .update();
    }

    private MockHttpServletResponse fetch(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andReturn()
                .getResponse();
    }

    private static String ownerVisibility(Owner owner) {
        return TestArticles.db()
                .sql("SELECT visibility FROM kasl.file_owner WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("공개 API 테스트")
    class PublicApiTest {

        @Test
        @DisplayName("공개 영역에 잘못 둔 목록 API는 엔티티를 읽지 못하고 없는 주소와 같은 404로 답한다")
        void list_membersOnlyType_isNotFound() throws Exception {
            // Given
            createPublishedNote();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.API);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }

        @Test
        @DisplayName("상세, 투영(JPQL), 네이티브 SQL로 읽어도 404다")
        void otherReads_membersOnlyType_areNotFound() throws Exception {
            // Given
            long id = createPublishedNote();

            // When
            List<Integer> statuses = List.of(fetch(TestMembersOnlyFeatures.API + "/" + id).getStatus(),
                    fetch(TestMembersOnlyFeatures.API + "/titles").getStatus(),
                    fetch(TestMembersOnlyFeatures.API + "/count").getStatus());

            // Then
            assertThat(statuses).containsOnly(404);
        }

        @Test
        @DisplayName("JdbcClient로 읽어도 404다(JPA를 거치지 않아도 JDBC 층에서 막는다)")
        void jdbcClient_membersOnlyType_isNotFound() throws Exception {
            // Given
            createPublishedNote();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.API + "/jdbc");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }

        @Test
        @DisplayName("콘텐츠 종류가 아닌 회원만 보는 글(신고 대상의 회원 글)의 테이블을 스키마 없이 JdbcClient로 읽어도 404다")
        void jdbcClient_membersOnlyReportTargetTable_isNotFound() throws Exception {
            // Given
            createMemo();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.API + "/memos");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }

        @Test
        @DisplayName("@Async로 다른 스레드에 넘겨 읽어도 공개 노출 범위가 이어져 404다")
        void async_membersOnlyType_isNotFound() throws Exception {
            // Given
            createPublishedNote();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.API + "/async");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }

        @Test
        @DisplayName("공개 노출 범위 밖에서 @Async로 넘긴 읽기는 그대로 읽는다")
        void async_outsidePublicExposure_isAllowed() {
            // Given
            createPublishedNote();

            // When
            List<String> titles = asyncNotes.titles()
                    .join();

            // Then
            assertThat(titles).containsExactly(TITLE);
        }

        @Test
        @DisplayName("공개 노출 경로 밖(서비스 호출)에서는 그대로 읽는다")
        void directRead_outsidePublicExposure_isAllowed() {
            // Given
            createPublishedNote();

            // When
            List<String> titles = notes.findPublishedTitles();

            // Then
            assertThat(titles).containsExactly(TITLE);
        }
    }

    @Nested
    @DisplayName("/api 밖의 요청 테스트")
    class OutsideApiTest {

        @Test
        @DisplayName("/api 밖에 잘못 둔 컨트롤러도 공개 노출 범위라서 회원만 보는 글을 읽지 못하고 404다")
        void rawController_membersOnlyType_isNotFound() throws Exception {
            // Given
            createPublishedNote();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.RAW);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }

        @Test
        @DisplayName("상태 확인 주소는 /api 밖이어도 그대로 답한다")
        void health_outsideApi_isOk() throws Exception {
            // Given
            String path = "/health";

            // When
            MockHttpServletResponse response = fetch(path);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("데이터 소스 감싸기 테스트")
    class DataSourceTest {

        @Test
        @DisplayName("감싼 데이터 소스에서도 연결 풀(Hikari)을 꺼낼 수 있다")
        void unwrap_wrappedDataSource_findsHikari() throws Exception {
            // Given
            Class<HikariDataSource> pool = HikariDataSource.class;

            // When
            HikariDataSource unwrapped = dataSource.unwrap(pool);

            // Then
            assertThat(dataSource).isNotInstanceOf(pool);
            assertThat(unwrapped).isNotNull();
        }
    }

    @Nested
    @DisplayName("첫 HTML, sitemap, RSS 테스트")
    class PublicPagesTest {

        @Test
        @DisplayName("잘못 둔 제공자의 첫 HTML은 404이고 글의 제목이 없다")
        void firstHtml_membersOnlyType_isNotFound() throws Exception {
            // Given
            createPublishedNote();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.PAGE);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }

        @Test
        @DisplayName("sitemap은 그 제공자의 주소를 통째로 빼고 다른 공개 글은 그대로 싣는다")
        void sitemap_membersOnlyProvider_isLeftOut() throws Exception {
            // Given
            long note = createPublishedNote();
            long article = articles.create("공개 글");
            articles.with(article, found -> publishing.change(found, PublishStatus.PUBLISHED));

            // When
            MockHttpServletResponse response = fetch("/sitemap.xml");

            // Then
            String xml = response.getContentAsString(StandardCharsets.UTF_8);
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(xml).contains("/test-articles/" + article)
                    .doesNotContain(TestMembersOnlyFeatures.PAGE + "/" + note, TestMembersOnlyFeatures.PAGE);
        }

        @Test
        @DisplayName("잘못 둔 RSS 피드는 404다")
        void feed_membersOnlyType_isNotFound() throws Exception {
            // Given
            createPublishedNote();

            // When
            MockHttpServletResponse response = fetch(TestMembersOnlyFeatures.PAGE + "/rss.xml");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).doesNotContain(TITLE);
        }
    }

    @Nested
    @DisplayName("파일 공개 범위 테스트")
    class FileVisibilityTest {

        @Test
        @DisplayName("회원만 보는 종류의 글은 공개해도 파일 소유자 공개 범위가 비공개로 남는다")
        void publish_membersOnlyType_keepsFilesPrivate() {
            // Given
            long id = createPublishedNote();

            // When
            String visibility = ownerVisibility(Owner.of(TestMembersOnlyFeatures.TYPE, id));

            // Then
            assertThat(visibility).isEqualTo(OwnerVisibility.PRIVATE.name());
        }

        @Test
        @DisplayName("기능이 직접 공개로 알려도 회원만 보는 종류의 파일은 비공개로 둔다")
        void setOwnerVisibility_publicForMembersOnlyType_staysPrivate() {
            // Given
            Owner owner = Owner.of(TestMembersOnlyFeatures.TYPE, 4242L);

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> files.setOwnerVisibility(owner,
                    OwnerVisibility.PUBLIC));

            // Then
            assertThat(ownerVisibility(owner)).isEqualTo(OwnerVisibility.PRIVATE.name());
        }

        @Test
        @DisplayName("콘텐츠 종류가 아닌 회원만 보는 글(신고 대상)과 같은 이름의 소유자도 파일을 비공개로 둔다")
        void setOwnerVisibility_publicForMembersOnlyReportTarget_staysPrivate() {
            // Given
            Owner owner = Owner.of(TestMembersOnlyFeatures.MEMO_TYPE, 4243L);

            // When
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> files.setOwnerVisibility(owner,
                    OwnerVisibility.PUBLIC));

            // Then
            assertThat(ownerVisibility(owner)).isEqualTo(OwnerVisibility.PRIVATE.name());
        }
    }
}
