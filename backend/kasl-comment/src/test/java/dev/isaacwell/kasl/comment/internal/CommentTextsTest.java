package dev.isaacwell.kasl.comment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 댓글 글자의 정리와 링크 찾기. 링크 찾기는 화면의 함수와 같은 테스트 표({@code frontend/packages/kasl/test/fixtures/comment-links.json})를 읽는다.
 */
class CommentTextsTest {

    @Nested
    @DisplayName("body 테스트")
    class BodyTest {

        @Test
        @DisplayName("방향 바꿈 글자와 제어 글자를 지우고 이어진 빈 줄은 한 줄로 줄이고 앞뒤 공백을 지운다")
        void body_unsafeCharactersAndBlankLines_areCleaned() {
            // Given
            String raw = "  첫 줄\u202E거꾸로\u0007\r\n\n\n\n둘째 줄  ";

            // When
            String body = CommentTexts.body(raw);

            // Then
            assertThat(body).isEqualTo("첫 줄거꾸로\n\n둘째 줄");
        }
    }

    @Nested
    @DisplayName("links 테스트")
    class LinksTest {

        @Test
        @DisplayName("화면과 같은 테스트 표의 모든 줄에서 같은 링크를 찾는다")
        void links_sharedFixture_matchesExpected() throws IOException {
            // Given
            JsonNode table = JsonMapper.builder()
                    .build()
                    .readTree(Files.readString(Path.of(System.getProperty("kasl.comment-link-fixtures"))));
            List<String> mismatches = new ArrayList<>();

            // When
            for (JsonNode row : table) {
                List<String> expected = new ArrayList<>();
                row.get("links")
                        .forEach(link -> expected.add(link.asString()));
                List<String> actual = CommentTexts.links(row.get("text")
                        .asString());
                if (!actual.equals(expected)) {
                    mismatches.add(row.get("text")
                            .asString() + " → " + actual);
                }
            }

            // Then
            assertThat(mismatches).isEmpty();
        }
    }
}
