package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.superuser;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeVerified;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentHoldSnapshots;
import dev.isaacwell.kasl.comment.internal.CommentKeys;
import dev.isaacwell.kasl.comment.internal.Comments;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

/**
 * 마스터 키를 변경한 뒤의 비회원 댓글: 변경하기 전에 정한 비밀번호와 남긴 이메일을 다시 잠그기 전에도 뒤에도 쓴다. 키로 쓰는 글자는 테스트용으로 지어낸 값이다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class, properties = {
        "kasl.security.master-key=" + CommentMasterKeyRotationTest.NEW,
        "kasl.security.previous-master-keys.20261224=" + CommentMasterKeyRotationTest.OLD})
class CommentMasterKeyRotationTest {

    static final String OLD = "test-old-master-key-not-a-real-secret-0011";

    static final String NEW = "test-new-master-key-not-a-real-secret-0012";

    private static final String EMAIL = "guest-rotated-0211@example.org";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private List<RekeyTargetProvider> providers;

    @BeforeEach
    void resetSharedTestState() {
        LogLeakMarkers.register(OLD, NEW, "guest-rotated-0211");
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    /** 앱이 새 키로 잠근 값을 예전 키로 잠근 것으로 되돌린다: "키를 변경하기 전에 쓴 댓글"을 만든다. */
    private static void sealWithOld(Sealer sealer, String column, Function<Map<String, Object>, String> context) {
        SealedColumn.of(sealer, "kasl.test")
                .column("kasl.comment", column)
                .context(context)
                .build(superuser(), new DataSourceTransactionManager(KaslPostgres.shared()
                        .database()
                        .superuserDataSource()))
                .rekey(100);
    }

    /** 키를 변경하기 전에 비회원이 이메일을 남기고 쓴 댓글. */
    private long createOldComment(AdminBrowser browser) {
        long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
        String body = guestBody(postId, null, "손님", "변경 전 댓글", formToken(browser, postId)).replace("}",
                ",\"email\":" + json(EMAIL) + ",\"emailConsent\":true}");
        long id = idOf(browser, writeVerified(browser, mails, body));
        ServerKeys oldFirst = new ServerKeys(OLD, List.of(NEW));
        sealWithOld(CommentKeys.passwordSealer(oldFirst), "password_hash", row -> CommentKeys.passwordContext(row.get(
                "id")));
        sealWithOld(CommentKeys.emailSealer(oldFirst), "guest_email", row -> Comments.emailContext(row.get("id")));
        return id;
    }

    private int edit(AdminBrowser browser, long id, String password, String body) {
        return browser
                .postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(password) + ",\"body\":" + json(body)
                        + ",\"version\":" + column(id, "body_version") + "}")
                .getStatus();
    }

    private void rekey() {
        providers.forEach(provider -> provider.rekeyTargets()
                .forEach(target -> target.rekey(1000)));
    }

    private static String keyIds(long id) {
        return Sealer.keyIdOf(String.valueOf(column(id, "password_hash")))
                .orElse("-") + " "
                + Sealer.keyIdOf(String.valueOf(column(id, "guest_email")))
                        .orElse("-");
    }

    @Nested
    @DisplayName("editGuest 테스트")
    class EditGuestTest {

        @Test
        @DisplayName("변경하기 전에 정한 비밀번호가 다시 잠그기 전에도 뒤에도 맞고, 틀린 비밀번호는 여전히 틀리다")
        void editGuest_passwordFromBeforeRotation_works() {
            // Given
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.211");
            long id = createOldComment(browser);
            String before = keyIds(id);
            int first = edit(browser, id, PASSWORD, "다시 잠그기 전에 고침");

            // When
            rekey();

            // Then
            String oldId = ServerKeys.keyIdOf(OLD);
            String newId = ServerKeys.keyIdOf(NEW);
            assertThat(before + " / " + keyIds(id)).isEqualTo(oldId + " " + oldId + " / " + newId + " " + newId);
            assertThat(List.of(first, edit(browser, id, PASSWORD, "다시 잠근 뒤에 고침"), edit(browser, id,
                    PASSWORD + "틀림", "못 고침"))).containsExactly(200, 200, 403);
            assertThat(column(id, "body")).isEqualTo("다시 잠근 뒤에 고침");
        }
    }

    @Nested
    @DisplayName("requestDeleteLink 테스트")
    class RequestDeleteLinkTest {

        @Test
        @DisplayName("변경하기 전에 남긴 이메일로 다시 잠근 뒤에도 삭제 확인 링크를 보낸다")
        void requestDeleteLink_emailFromBeforeRotation_sends() {
            // Given
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.212");
            long id = createOldComment(browser);
            rekey();

            // When
            browser.postJson(PUBLIC + "/" + id + "/delete-link", "{\"email\":" + json(EMAIL) + "}");

            // Then
            assertThat(superuser().sql("SELECT count(*) FROM kasl.comment_delete_token WHERE comment_id = :id")
                    .param("id", id)
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("snapshot 테스트")
    class SnapshotTest {

        @Test
        @DisplayName("보류 시점 사본에는 이메일을 풀어 비밀 칸으로 담고, 행의 JSON에는 암호문도 비밀번호 해시도 넣지 않는다")
        void snapshot_guestComment_keepsEmailAsSecretOnly() {
            // Given
            long id = createOldComment(admins.newBrowser()
                    .remoteAddress("203.0.113.213"));
            CommentHoldSnapshots snapshots = new CommentHoldSnapshots(superuser(),
                    CommentKeys.emailSealer(new ServerKeys(NEW, List.of(OLD))), () -> true);

            // When
            List<RetainedField> fields = snapshots.snapshot(id)
                    .orElseThrow()
                    .fields();

            // Then
            assertThat(fields).filteredOn(RetainedField::secret)
                    .singleElement()
                    .extracting(RetainedField::value)
                    .isEqualTo(EMAIL);
            assertThat(fields).extracting(RetainedField::value)
                    .noneMatch(value -> value.contains("\"guest_email\"") || value.contains("password_hash") || value
                            .contains("k2."));
        }
    }
}
