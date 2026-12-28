package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.TestMemberNote;
import dev.isaacwell.kasl.publishing.TestMemberNoteRepository;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.RssFeedProvider;
import dev.isaacwell.kasl.web.RssFeedRequest;
import dev.isaacwell.kasl.web.RssItem;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원만 보는 콘텐츠 종류({@code test-member-note})와 콘텐츠 종류가 아닌 회원만 보는 글({@code test-member-memo}, 신고 대상의 회원 글처럼
 * {@code JdbcClient}로 읽는 테이블), <b>일부러 잘못 만든</b> 공개 노출 경로(공개 API, {@code /api} 밖의 컨트롤러, 첫 HTML·sitemap, RSS,
 * {@code @Async}로 넘긴 읽기). 기능이 회원 영역과 {@code MemberOnlyPages}를 빠뜨려도 코어가 그 글을 내보내지 않는지 테스트한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class TestMembersOnlyFeatures {

    /** 종류 이름. */
    public static final String TYPE = "test-member-note";

    /** 잘못 둔 공개 API의 주소. */
    public static final String API = "/api/public/test/member-notes";

    /** 잘못 둔 공개 화면의 주소. */
    public static final String PAGE = "/test-member-notes";

    /** {@code /api} 밖에 잘못 둔 컨트롤러의 주소. */
    public static final String RAW = "/test-member-notes-raw";

    /** 콘텐츠 종류가 아닌 회원만 보는 글의 종류 이름. */
    public static final String MEMO_TYPE = "test-member-memo";

    /** 그 글의 테이블. */
    public static final String MEMO_TABLE = "site.test_member_memo";

    @Bean
    ContentType<TestMemberNote> testMemberNoteContent() {
        return ContentType.of(TYPE, TestMemberNote.class, TestAdminFeatures.MENU, "test.member-note.label",
                TestMemberNote::getTitle)
                .membersOnly((id, memberId) -> true);
    }

    @Bean
    FileOwnerType testMemberNoteFiles() {
        return FileOwnerType.of(TYPE, TestAdminFeatures.MENU);
    }

    /**
     * 콘텐츠 종류가 아닌 회원만 보는 글. 신고 모듈이 회원 전용 신고 대상({@code ReportTarget.visibility()})을 알리는 길과 같은 길로 코어에 알린다.
     */
    @Bean
    MembersOnlyTables.Source testMemberMemoTargets() {
        return () -> Map.of(MEMO_TYPE, ContentVisibility.membersOnly((id, memberId) -> true, MEMO_TABLE));
    }

    @Bean
    FileOwnerType testMemberMemoFiles() {
        return FileOwnerType.of(MEMO_TYPE, TestAdminFeatures.MENU);
    }

    /** 회원만 보는 글의 테스트 테이블의 보관 성격. */
    @Bean
    RetentionTables testMemberMemoTables() {
        return RetentionTables.notHeld("시험용 테이블", MEMO_TABLE);
    }

    @Bean
    AsyncNotes testMemberAsyncNotes(TestMemberNoteRepository repository) {
        return new AsyncNotes(repository);
    }

    /**
     * 다른 스레드({@code @Async})로 넘겨 회원 메모를 읽는다.
     */
    public static class AsyncNotes {

        private final TestMemberNoteRepository repository;

        AsyncNotes(TestMemberNoteRepository repository) {
            this.repository = repository;
        }

        /** 공개된 메모의 제목. */
        @Async
        public CompletableFuture<List<String>> titles() {
            return CompletableFuture.completedFuture(repository.findPublishedTitles());
        }
    }

    @Bean
    LeakyPages testMemberNotePages(TestMemberNoteRepository repository) {
        return new LeakyPages(repository);
    }

    @Bean
    LeakyFeed testMemberNoteFeed(TestMemberNoteRepository repository) {
        return new LeakyFeed(repository);
    }

    /**
     * 회원 영역이 아니라 공개 영역에 잘못 둔 API. 엔티티 조회, 투영, 네이티브 SQL을 하나씩 둔다.
     */
    @RestController
    public static class LeakyApi {

        private final TestMemberNoteRepository repository;

        private final JdbcClient jdbcClient;

        private final AsyncNotes asyncNotes;

        LeakyApi(TestMemberNoteRepository repository, JdbcClient jdbcClient, AsyncNotes asyncNotes) {
            this.repository = repository;
            this.jdbcClient = jdbcClient;
            this.asyncNotes = asyncNotes;
        }

        @GetMapping(API + "/jdbc")
        List<String> jdbc() {
            return new ArrayList<>(
                    jdbcClient.sql("SELECT title FROM site.test_member_note WHERE status = 'PUBLISHED' ORDER BY id")
                            .query(String.class)
                            .list());
        }

        @GetMapping(API + "/memos")
        List<String> memos() {
            return new ArrayList<>(jdbcClient.sql("SELECT title FROM test_member_memo ORDER BY id")
                    .query(String.class)
                    .list());
        }

        @GetMapping(API + "/async")
        List<String> async() {
            try {
                return asyncNotes.titles()
                        .join();
            } catch (CompletionException e) {
                if (e.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }
                throw e;
            }
        }

        @GetMapping(API)
        List<String> list() {
            return repository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED)
                    .stream()
                    .map(TestMemberNote::getTitle)
                    .toList();
        }

        @GetMapping(API + "/{id}")
        String get(@PathVariable long id) {
            return repository.findById(id)
                    .map(TestMemberNote::getTitle)
                    .orElse("");
        }

        @GetMapping(API + "/titles")
        List<String> titles() {
            return repository.findPublishedTitles();
        }

        @GetMapping(API + "/count")
        long count() {
            return repository.countNative();
        }
    }

    /**
     * {@code /api} 밖에 잘못 둔 컨트롤러(화면 주소처럼 보이는 JSON). 인가 규칙이 누구에게나 여는 주소다.
     */
    @RestController
    public static class LeakyRawController {

        private final TestMemberNoteRepository repository;

        LeakyRawController(TestMemberNoteRepository repository) {
            this.repository = repository;
        }

        @GetMapping(RAW)
        List<String> titles() {
            return repository.findPublishedTitles();
        }
    }

    /**
     * {@code MemberOnlyPages} 대신 잘못 둔 첫 HTML 제공자: 글의 제목을 본문과 sitemap에 넣으려 한다.
     */
    public static class LeakyPages implements PublicPageProvider {

        private final TestMemberNoteRepository repository;

        LeakyPages(TestMemberNoteRepository repository) {
            this.repository = repository;
        }

        @Override
        public List<String> patterns() {
            return List.of(PAGE, PAGE + "/:id");
        }

        @Override
        public boolean routeRequired() {
            // 이 주소는 첫 HTML 테스트의 라우트 목록(fixtures/first-html)에만 있다
            return false;
        }

        @Override
        public Optional<PublicPage> page(PublicPageRequest request) {
            PageBody body = PageBody.titled("회원 메모");
            for (TestMemberNote note : repository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED)) {
                body = body.withLink(PAGE + "/" + note.getId(), note.getTitle());
            }
            return Optional.of(PublicPage.of(PageMeta.ofRoute(), body));
        }

        @Override
        public List<SitemapEntry> sitemapEntries(Locale locale) {
            List<SitemapEntry> entries = new ArrayList<>();
            entries.add(SitemapEntry.of(PAGE, null));
            for (TestMemberNote note : repository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED)) {
                entries.add(SitemapEntry.of(PAGE + "/" + note.getId(), null));
            }
            return entries;
        }
    }

    /**
     * 잘못 둔 RSS 피드.
     */
    public static class LeakyFeed implements RssFeedProvider {

        private final TestMemberNoteRepository repository;

        LeakyFeed(TestMemberNoteRepository repository) {
            this.repository = repository;
        }

        @Override
        public String listPattern() {
            return PAGE;
        }

        @Override
        public String title(RssFeedRequest request) {
            return "회원 메모";
        }

        @Override
        public List<RssItem> items(RssFeedRequest request, int limit) {
            List<RssItem> items = new ArrayList<>();
            for (TestMemberNote note : repository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED)) {
                items.add(new RssItem(PAGE + "/" + note.getId(), note.getTitle(), "", note.getPublishedAt(),
                        List.of()));
            }
            return items;
        }
    }
}
