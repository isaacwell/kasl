package dev.isaacwell.kasl.comment.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentKeys.NoticeOff;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.ServerKeys;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 메일 링크의 서명 값: 만든 값만 읽히고, 한 용도의 값이 다른 용도로 통하지 않는다.
 */
class CommentKeysTest {

    private static CommentKeys createKeys() {
        return new CommentKeys(new ServerKeys("comment-keys-test-master-key-0123456789abcdef", List.of()),
                new Argon2Hashing(1));
    }

    @Nested
    @DisplayName("readNoticeOffToken 테스트")
    class ReadNoticeOffTokenTest {

        @Test
        @DisplayName("댓글의 값은 댓글로, 글의 값은 글로 읽힌다")
        void readNoticeOffToken_ownTokens_tellCommentFromPost() {
            // Given
            CommentKeys keys = createKeys();

            // When
            List<NoticeOff> read = List.of(keys.readNoticeOffToken(keys.commentNoticeOffToken(7))
                    .orElseThrow(),
                    keys.readNoticeOffToken(keys.postNoticeOffToken(7))
                            .orElseThrow());

            // Then
            assertThat(read).containsExactly(new NoticeOff(false, 7), new NoticeOff(true, 7));
        }

        @Test
        @DisplayName("종류 글자나 번호를 바꾼 값, 다른 용도의 값, 깨진 값은 읽히지 않는다")
        void readNoticeOffToken_tamperedOrForeign_isEmpty() {
            // Given
            CommentKeys keys = createKeys();
            String comment = keys.commentNoticeOffToken(7);

            // When
            List<String> tokens = List.of("p" + comment.substring(1), comment.replace("c7.", "c8."), "c" + keys
                    .emailRemoveToken(7), "", "c", "c7", "c7.", "cx.y", "x7.y");

            // Then
            assertThat(tokens).allSatisfy(token -> assertThat(keys.readNoticeOffToken(token)).isEmpty());
        }
    }

    @Nested
    @DisplayName("readEmailRemoveToken 테스트")
    class ReadEmailRemoveTokenTest {

        @Test
        @DisplayName("지우기 값은 읽히고, 번호를 바꾼 값과 알림 끄기 값은 읽히지 않는다")
        void readEmailRemoveToken_ownAndForeign_onlyOwnPurposeReads() {
            // Given
            CommentKeys keys = createKeys();
            String remove = keys.emailRemoveToken(7);

            // When
            String read = keys.readEmailRemoveToken(remove) + " " + keys.readEmailRemoveToken(remove.replace("7.",
                    "8.")) + " "
                    + keys.readEmailRemoveToken(keys.commentNoticeOffToken(7)
                            .substring(1));

            // Then
            assertThat(read).isEqualTo("Optional[7] Optional.empty Optional.empty");
        }
    }

    @Nested
    @DisplayName("emailCodeHash 테스트")
    class EmailCodeHashTest {

        @Test
        @DisplayName("같은 행의 같은 코드만 같고, 행이나 코드나 서버 키가 다르면 다르다")
        void emailCodeHash_otherRowCodeOrKey_differs() {
            // Given
            CommentKeys keys = createKeys();
            CommentKeys otherKeys = new CommentKeys(new ServerKeys("comment-keys-test-other-key-0123456789abcdef", List
                    .of()), new Argon2Hashing(1));

            // When
            String hash = keys.emailCodeHash(7, "012345");

            // Then
            assertThat(hash).isEqualTo(createKeys().emailCodeHash(7, "012345"))
                    .hasSize(64)
                    .doesNotContain("012345");
            assertThat(List.of(keys.emailCodeHash(8, "012345"), keys.emailCodeHash(7, "012346"), otherKeys
                    .emailCodeHash(7, "012345"))).doesNotContain(hash);
        }
    }
}
