package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.html.BodyText;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 검색용 본문의 글자({@code kasl.board_post.body_text}) 테스트. DB의 트리거가 채우므로 본문을 SQL로 직접 넣고 고쳐서 본다.
 */
class BoardPostTextTest {

    private static final List<String> BODIES = List.of("", "<p>안내</p><p>신청</p>", "<p>R&amp;D &lt;b&gt; A&nbsp;B</p>",
            "<p>&amp;lt;글자로 적은 참조&amp;gt;</p>", "<a href=\"https://example.com/?a=1&amp;b=2\">링크</a>",
            "<p>줄\n바꿈\t 탭\u3000전각\u00a0공백</p>", "닫지 않은 <p 태그", "a > b", "<p>역슬래시 \\1 \\& %_</p>");

    private static JdbcClient jdbcClient;

    @BeforeAll
    static void createDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());
        jdbcClient = JdbcClient.create(database.superuserDataSource());
        jdbcClient.sql("""
                INSERT INTO kasl.board (created_at, updated_at, version, slug, description)
                VALUES (now(), now(), 0, 'notice', '')
                """)
                .update();
    }

    private static long createPost(String body) {
        return jdbcClient.sql("""
                INSERT INTO kasl.board_post (created_at, updated_at, version, status, locale, board_id, title, body,
                                             html_sanitizer_version, pinned)
                SELECT now(), now(), 0, 'DRAFT', 'ko', id, '제목', :body, 1, false FROM kasl.board
                RETURNING id
                """)
                .param("body", body)
                .query(Long.class)
                .single();
    }

    private static String textOf(long id) {
        return jdbcClient.sql("SELECT body_text FROM kasl.board_post WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    /** 저장해 두기 전의 검색이 그때마다 계산하던 값. */
    private static String computedTextOf(long id) {
        return jdbcClient.sql("SELECT " + BodyText.sql("body") + " FROM kasl.board_post WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    @Test
    @DisplayName("저장된 글자는 BodyText의 SQL이 내는 글자와 같다")
    void bodyText_insertedPost_equalsBodyTextSql() {
        for (String body : BODIES) {
            // When
            long id = createPost(body);

            // Then
            assertThat(textOf(id)).as(body)
                    .isEqualTo(computedTextOf(id));
        }
    }

    @Test
    @DisplayName("본문을 고치거나 비우면 저장된 글자에 옛 본문이 남지 않는다")
    void bodyText_updatedBody_dropsOldText() {
        // Given
        long id = createPost("<p>지울 이름</p>");

        // When
        jdbcClient.sql("UPDATE kasl.board_post SET body = '' WHERE id = :id")
                .param("id", id)
                .update();

        // Then
        assertThat(textOf(id)).isEmpty();
    }

    @Test
    @DisplayName("저장된 글자만 따로 고칠 수 없다(본문에서 다시 만든다)")
    void bodyText_writtenDirectly_isRecomputedFromBody() {
        // Given
        long id = createPost("<p>본문</p>");

        // When
        jdbcClient.sql("UPDATE kasl.board_post SET body_text = '다른 글자' WHERE id = :id")
                .param("id", id)
                .update();

        // Then
        assertThat(textOf(id)).isEqualTo(" 본문 ");
    }
}
