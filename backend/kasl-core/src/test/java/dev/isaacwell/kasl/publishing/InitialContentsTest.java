package dev.isaacwell.kasl.publishing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.internal.InitialContents;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 단일 페이지형 기능의 처음 내용 등록. JPA 엔티티로 저장하는 견본은 데모 사이트의 {@code ExamplePageInitialContentTest}다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class InitialContentsTest {

    @Autowired
    private ContentTypes types;

    @Autowired
    private KaslLocales locales;

    @Autowired
    private HtmlSanitizer sanitizer;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    /** 메모리에 저장하는 페이지. */
    private static class MemoryPages implements InitialContent {

        private final Map<Locale, String> saved = new ConcurrentHashMap<>();

        private final List<Page> pages;

        MemoryPages(Page... pages) {
            this.pages = List.of(pages);
        }

        @Override
        public String type() {
            return "test-article";
        }

        @Override
        public List<Page> pages() {
            return pages;
        }

        @Override
        public boolean exists(Locale locale) {
            return saved.containsKey(locale);
        }

        @Override
        public long create(Page page, SavedBody body) {
            saved.merge(page.locale(), body.html(), (before, after) -> before + after);
            return 1;
        }
    }

    private InitialContents runner(InitialContent content) {
        return runner(content, locales);
    }

    private InitialContents runner(InitialContent content, KaslLocales siteLocales) {
        return new InitialContents(List.of(content), types, siteLocales, sanitizer, auditLog, jdbcClient,
                transactionManager);
    }

    private long auditCount() {
        return auditLog.count(AuditLogQuery.builder()
                .action(ContentAuditAction.INITIAL)
                .build());
    }

    private static InitialContent.Page korean(String html) {
        return new InitialContent.Page(Locale.KOREAN, "이용 안내", html);
    }

    @Nested
    @DisplayName("createMissing 테스트")
    class CreateMissingTest {

        @Test
        @DisplayName("저장한 적이 없는 언어판에 정화한 내용을 저장한다")
        void createMissing_neverSaved_savesSanitized() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p onclick=\"x()\">안내<script>alert(1)</script></p>"));

            // When
            int created = runner(pages).createMissing();

            // Then
            assertThat(created).isEqualTo(1);
            assertThat(pages.saved).containsExactly(Map.entry(Locale.KOREAN, "<p>안내</p>"));
        }

        @Test
        @DisplayName("이미 저장한 언어판은 변경하지 않고 없는 언어판만 저장한다")
        void createMissing_someSaved_keepsSaved() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>처음 내용</p>"), new InitialContent.Page(Locale.ENGLISH,
                    "Guide", "<p>First</p>"));
            pages.saved.put(Locale.KOREAN, "<p>관리자가 저장한 내용</p>");

            // When
            int created = runner(pages, new KaslLocales("ko", List.of("ko", "en"))).createMissing();

            // Then
            assertThat(created).isEqualTo(1);
            assertThat(pages.saved).containsOnly(Map.entry(Locale.KOREAN, "<p>관리자가 저장한 내용</p>"), Map.entry(
                    Locale.ENGLISH, "<p>First</p>"));
        }

        @Test
        @DisplayName("두 번째 시작에서는 아무것도 저장하지 않고 감사 로그도 남기지 않는다")
        void createMissing_secondStart_doesNothing() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>처음 내용</p>"));
            runner(pages).createMissing();

            // When
            int created = runner(pages).createMissing();

            // Then
            assertThat(created).isZero();
            assertThat(auditCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("감사 로그의 행위자는 관리자가 아니라 시스템이다")
        void createMissing_saved_isAuditedAsSystem() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>처음 내용</p>"));

            // When
            runner(pages).createMissing();

            // Then
            assertThat(auditLog.find(AuditLogQuery.builder()
                    .action(ContentAuditAction.INITIAL)
                    .build(), PageRequest.of(0, 10))
                    .getContent()).singleElement()
                    .satisfies(entry -> {
                        assertThat(entry.actorType()).isEqualTo(AuditActorType.SYSTEM);
                        assertThat(entry.actorId()).isNull();
                        assertThat(entry.targetLabel()).isEqualTo("이용 안내");
                    });
        }

        @Test
        @DisplayName("앱 둘이 함께 시작해도 한 번만 저장한다")
        void createMissing_twoAppsAtOnce_savesOnce() throws Exception {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>처음 내용</p>")) {

                @Override
                public long create(Page page, SavedBody body) {
                    try {
                        // 잠금이 없으면 다른 앱이 이 사이에 "없음"을 읽는다
                        Thread.sleep(300);
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                    return super.create(page, body);
                }
            };

            // When
            int created;
            try (ExecutorService apps = Executors.newFixedThreadPool(2)) {
                Future<Integer> first = apps.submit(() -> runner(pages).createMissing());
                Future<Integer> second = apps.submit(() -> runner(pages).createMissing());
                created = first.get() + second.get();
            }

            // Then
            assertThat(created).isEqualTo(1);
            assertThat(pages.saved).containsExactly(Map.entry(Locale.KOREAN, "<p>처음 내용</p>"));
        }

        @ParameterizedTest
        @DisplayName("저장할 수 없는 본문이면 이미 저장한 언어판이어도 거부한다")
        @ValueSource(strings = {"<table><tr><td>칸</td></tr></table>",
                "<p><img src=\"https://example.org/a.png\" alt=\"전경\"></p>"})
        void createMissing_unsavableBody_isRejected(String html) {
            // Given
            MemoryPages pages = new MemoryPages(korean(html));
            pages.saved.put(Locale.KOREAN, "<p>저장됨</p>");

            // When & Then
            assertThatThrownBy(() -> runner(pages).createMissing()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("test-article ko");
        }

        @Test
        @DisplayName("사이트가 사용하지 않는 언어의 처음 내용은 거부한다")
        void createMissing_unknownLocale_isRejected() {
            // Given
            MemoryPages pages = new MemoryPages(new InitialContent.Page(Locale.FRENCH, "Guide", ""));

            // When & Then
            assertThatThrownBy(() -> runner(pages).createMissing()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("언어를 사이트가 사용하지 않습니다");
        }

        @Test
        @DisplayName("같은 언어판이 두 번 있으면 거부한다")
        void createMissing_duplicateLocale_isRejected() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>하나</p>"), korean("<p>둘</p>"));

            // When & Then
            assertThatThrownBy(() -> runner(pages).createMissing()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("두 번");
        }

        @Test
        @DisplayName("등록하지 않은 콘텐츠 종류의 처음 내용은 거부한다")
        void createMissing_unknownType_isRejected() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>하나</p>")) {

                @Override
                public String type() {
                    return "nothing";
                }
            };

            // When & Then
            assertThatThrownBy(() -> runner(pages).createMissing()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("nothing");
        }

        @Test
        @DisplayName("저장한 뒤에도 exists가 찾지 못하는 선언은 거부하고 되돌린다")
        void createMissing_existsNeverTrue_isRejectedAndRolledBack() {
            // Given
            MemoryPages pages = new MemoryPages(korean("<p>하나</p>")) {

                @Override
                public boolean exists(Locale locale) {
                    return false;
                }
            };

            // When & Then
            assertThatThrownBy(() -> runner(pages).createMissing()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("exists");
            assertThat(auditCount()).isZero();
        }
    }
}
