package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 옛 주소 리다이렉트의 규칙 관리: 경로 검사(사이트 안의 경로만, 쓸 수 없는 경로), 사슬 정리, 돌고 도는 규칙 거부, 자동 기록, 캐시. 관리자 API는 {@link RedirectApiTest}, 301
 * 응답은 {@link RedirectPageTest}가 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class RedirectsTest {

    @Autowired
    private Redirects redirects;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        redirects.invalidate();
    }

    private RedirectRule createRule(String oldPath, String newPath) {
        return redirects.add(new RedirectRequest(oldPath, newPath, false, null));
    }

    private RedirectRule createPrefixRule(String oldPath, String newPath) {
        return redirects.add(new RedirectRequest(oldPath, newPath, true, null));
    }

    private void insertPrefixRule(String oldPath, String newPath) {
        JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("""
                        INSERT INTO kasl.redirect (old_path, new_path, prefix, source, created_at)
                        VALUES (:oldPath, :newPath, true, 'admin', now())
                        """)
                .param("oldPath", oldPath)
                .param("newPath", newPath)
                .update();
        redirects.invalidate();
    }

    private List<String> findRules() {
        List<String> rules = new ArrayList<>();
        for (RedirectRule rule : redirects.list(null, new PageRequestParams(1, 100))
                .items()) {
            rules.add(rule.oldPath() + (rule.prefix() ? " =>* " : " => ") + rule.newPath());
        }
        return rules;
    }

    private @Nullable String fieldOf(Throwable thrown) {
        if (thrown instanceof InvalidInputException invalid) {
            return invalid.fieldMessages()
                    .get(0)
                    .field();
        }
        return null;
    }

    @Nested
    @DisplayName("다른 사이트로 나가지 않기 테스트")
    class StayInsideSiteTest {

        @Test
        @DisplayName("첫 화면으로 보내는 접두 규칙은 뒷부분을 다른 사이트의 주소로 만들지 않는다")
        void locate_prefixRuleToRoot_staysInsideSite() {
            // Given
            createPrefixRule("/old", "/");

            // When
            String target = redirects.locate("/old/example.org")
                    .orElse(null);

            // Then
            assertThat(target).isEqualTo("/example.org");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/old//example.org", "/old/\\example.org", "/old/%5Cexample.org",
                "/old/%2Fexample.org"})
        @DisplayName("바로 찾은 새 주소가 다른 사이트로 읽힐 수 있으면 보내지 않는다")
        void locate_externalLookingTarget_isEmpty(String path) {
            // Given
            createPrefixRule("/old", "/");

            // When
            Optional<String> target = redirects.locate(path);

            // Then
            assertThat(target).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"/first//example.org", "/first/%5Cexample.org"})
        @DisplayName("규칙을 끝까지 따라간 새 주소가 다른 사이트로 읽힐 수 있어도 보내지 않는다")
        void locate_externalLookingChainEnd_isEmpty(String path) {
            // Given: 서로 이어지는 규칙은 넣을 때 정리되므로 DB에 바로 넣어 사슬을 만든다
            insertPrefixRule("/first", "/second");
            insertPrefixRule("/second", "/");

            // When
            Optional<String> target = redirects.locate(path);

            // Then
            assertThat(target).isEmpty();
        }

        @Test
        @DisplayName("첫 화면으로 보내는 접두 규칙을 더하면, 그 아래를 가리키던 규칙도 사이트 안의 주소로 고쳐진다")
        void add_prefixRuleToRoot_retargetsWithSingleSlash() {
            // Given
            createRule("/page", "/old/about");
            createRule("/home", "/old");

            // When
            createPrefixRule("/old", "/");

            // Then
            assertThat(findRules()).containsExactlyInAnyOrder("/old =>* /", "/page => /about", "/home => /");
        }
    }

    @Nested
    @DisplayName("add 테스트")
    class AddTest {

        @Test
        @DisplayName("규칙을 넣으면 옛 경로로 들어온 요청을 새 경로로 보낸다")
        void add_validRule_isLocated() {
            // Given
            createRule("/old-page", "/new-page");

            // When
            String target = redirects.locate("/old-page")
                    .orElse(null);

            // Then
            assertThat(target).isEqualTo("/new-page");
        }

        @Test
        @DisplayName("끝의 빗금과 퍼센트 인코딩은 풀어서 저장한다")
        void add_encodedPathWithTrailingSlash_isNormalized() {
            // Given
            RedirectRequest request = new RedirectRequest("/%EC%98%9B%EA%B8%80/", "/새글", false, " 이사 ");

            // When
            RedirectRule rule = redirects.add(request);

            // Then
            assertThat(rule.oldPath() + " " + rule.newPath() + " " + rule.note()).isEqualTo("/옛글 /새글 이사");
        }

        @ParameterizedTest
        @ValueSource(strings = {"https://evil.example/page", "//evil.example/page", "/\\evil.example", "page",
                "/a//b"})
        @DisplayName("사이트 밖으로 가는 새 경로는 거부한다")
        void add_externalNewPath_isRejected(String newPath) {
            // Given
            RedirectRequest request = new RedirectRequest("/old-page", newPath, false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("newPath");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api", "/api/public/things", "/kasl-admin", "/kasl-admin/login", "/assets/app.js",
                "/"})
        @DisplayName("API, 관리자 주소, 번들 파일 폴더, 첫 화면은 옛 경로로 쓸 수 없다")
        void add_reservedOldPath_isRejected(String oldPath) {
            // Given
            RedirectRequest request = new RedirectRequest(oldPath, "/new-page", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("oldPath");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/admin/accounts", "/kasl-admin"})
        @DisplayName("API와 관리자 주소는 새 경로로도 쓸 수 없다")
        void add_reservedNewPath_isRejected(String newPath) {
            // Given
            RedirectRequest request = new RedirectRequest("/old-page", newPath, false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("newPath");
        }

        @ParameterizedTest
        @ValueSource(strings = {"/old?page=2", "/old#top", "/old/../secret", "/old%zz"})
        @DisplayName("쿼리, #, 점 구간, 깨진 인코딩이 든 경로는 거부한다")
        void add_malformedOldPath_isRejected(String oldPath) {
            // Given
            RedirectRequest request = new RedirectRequest(oldPath, "/new-page", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("oldPath");
        }

        @Test
        @DisplayName("옛 경로와 새 경로가 같으면 거부한다")
        void add_samePaths_isRejected() {
            // Given
            RedirectRequest request = new RedirectRequest("/page", "/page/", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("newPath");
        }

        @Test
        @DisplayName("돌고 도는 규칙은 거부한다")
        void add_cycle_isRejected() {
            // Given
            createRule("/a", "/b");
            RedirectRequest request = new RedirectRequest("/b", "/a", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("newPath");
        }

        @Test
        @DisplayName("접두 규칙의 새 경로가 옛 경로 아래면 거부한다")
        void add_prefixIntoItself_isRejected() {
            // Given
            RedirectRequest request = new RedirectRequest("/docs", "/docs/v2", true, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(fieldOf(thrown)).isEqualTo("newPath");
        }

        @Test
        @DisplayName("같은 옛 경로의 규칙이 이미 있으면 충돌이다")
        void add_duplicateOldPath_isConflict() {
            // Given
            createRule("/old-page", "/new-page");
            RedirectRequest request = new RedirectRequest("/old-page", "/other-page", false, null);

            // When
            Throwable thrown = catchThrowable(() -> redirects.add(request));

            // Then
            assertThat(thrown).isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("새 경로가 다른 규칙의 옛 경로면 그 규칙의 끝으로 바로 보낸다")
        void add_newPathIsOldPathOfAnother_pointsToFinalTarget() {
            // Given
            createRule("/b", "/c");

            // When
            RedirectRule rule = createRule("/a", "/b");

            // Then
            assertThat(rule.newPath()).isEqualTo("/c");
        }

        @Test
        @DisplayName("새 규칙의 옛 경로를 가리키던 규칙들은 새 목적지로 고친다")
        void add_existingRulesPointingAtOldPath_areRetargeted() {
            // Given
            createRule("/a", "/b");
            createRule("/x", "/b");

            // When
            createRule("/b", "/c");

            // Then
            assertThat(findRules()).containsExactlyInAnyOrder("/a => /c", "/x => /c", "/b => /c");
        }

        @Test
        @DisplayName("접두 규칙을 넣으면 그 아래를 가리키던 규칙도 새 자리로 고친다")
        void add_prefixRule_retargetsRulesPointingBelow() {
            // Given
            createRule("/legacy/12", "/boards/old/12");

            // When
            createPrefixRule("/boards/old", "/boards/new");

            // Then
            assertThat(findRules()).containsExactlyInAnyOrder("/legacy/12 => /boards/new/12",
                    "/boards/old =>* /boards/new");
        }
    }

    @Nested
    @DisplayName("moved 테스트")
    class MovedTest {

        @Test
        @DisplayName("주소가 바뀌면 옛 주소 아래 전부를 새 주소 아래로 보내는 규칙이 남는다")
        void moved_prefix_recordsPrefixRule() {
            // Given
            String source = "board";

            // When
            redirects.moved("/boards/old", "/boards/new", true, source);

            // Then
            assertThat(redirects.locate("/boards/old/12")).contains("/boards/new/12");
        }

        @Test
        @DisplayName("이름을 되돌리면 되살아난 주소에 걸려 있던 옛 규칙은 지우고 반대 방향 규칙만 남긴다")
        void moved_backToOriginal_replacesOppositeRule() {
            // Given
            redirects.moved("/boards/a", "/boards/b", true, "board");

            // When
            redirects.moved("/boards/b", "/boards/a", true, "board");

            // Then
            assertThat(findRules()).containsExactly("/boards/b =>* /boards/a");
        }

        @Test
        @DisplayName("이름을 거듭 바꾸면 처음 이름의 규칙도 마지막 이름으로 고친다")
        void moved_twice_retargetsFirstRule() {
            // Given
            redirects.moved("/boards/a", "/boards/b", true, "board");

            // When
            redirects.moved("/boards/b", "/boards/c", true, "board");

            // Then
            assertThat(findRules()).containsExactlyInAnyOrder("/boards/a =>* /boards/c", "/boards/b =>* /boards/c");
        }

        @Test
        @DisplayName("규칙으로 쓸 수 없는 경로면 예외 없이 건너뛴다")
        void moved_reservedPath_isSkipped() {
            // Given
            String reserved = "/api/public/things";

            // When
            redirects.moved(reserved, "/things", false, "board");

            // Then
            assertThat(findRules()).isEmpty();
        }
    }

    @Nested
    @DisplayName("remove 테스트")
    class RemoveTest {

        @Test
        @DisplayName("지운 규칙은 캐시에 남지 않고 바로 적용되지 않는다")
        void remove_cachedRule_isNoLongerLocated() {
            // Given
            RedirectRule rule = createRule("/old-page", "/new-page");
            redirects.locate("/old-page");

            // When
            redirects.remove(rule.id());

            // Then
            assertThat(redirects.locate("/old-page")).isEmpty();
        }
    }

    @Nested
    @DisplayName("locate 테스트")
    class LocateTest {

        @Test
        @DisplayName("한글 경로는 인코딩된 요청 경로로 찾고 인코딩한 주소를 돌려준다")
        void locate_encodedKoreanPath_returnsEncodedTarget() {
            // Given
            createRule("/옛글", "/새글");

            // When
            String target = redirects.locate("/%EC%98%9B%EA%B8%80")
                    .orElse(null);

            // Then
            assertThat(target).isEqualTo("/%EC%83%88%EA%B8%80");
        }

        @Test
        @DisplayName("깨진 인코딩의 요청 경로는 규칙이 없는 것으로 본다")
        void locate_brokenEncoding_returnsEmpty() {
            // Given
            createRule("/old-page", "/new-page");

            // When
            boolean found = redirects.locate("/old-page%zz")
                    .isPresent();

            // Then
            assertThat(found).isFalse();
        }

        @Test
        @DisplayName("다른 인스턴스가 넣은 규칙은 캐시 시간이 지난 뒤에 보인다")
        void locate_ruleInsertedElsewhere_appearsAfterCacheExpires() {
            // Given
            redirects.locate("/old-page");
            TestArticles.db()
                    .sql("""
                            INSERT INTO kasl.redirect (old_path, new_path, prefix, source, created_at)
                            VALUES ('/old-page', '/new-page', false, 'admin', now())
                            """)
                    .update();
            boolean before = redirects.locate("/old-page")
                    .isPresent();
            clock.advance(Duration.ofSeconds(11));

            // When
            boolean after = redirects.locate("/old-page")
                    .isPresent();

            // Then
            assertThat(List.of(before, after)).containsExactly(false, true);
        }
    }
}
