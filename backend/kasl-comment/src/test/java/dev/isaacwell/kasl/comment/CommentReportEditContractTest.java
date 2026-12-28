package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.ADMIN;
import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.ReportEditContractTest;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 댓글이 "신고가 처리 중인 동안 고치지 못한다" 계약을 지키는지 본다. 작성자는 비회원 댓글의 비밀번호 수정으로, 관리자는 운영자 답글 고치기로 고친다. 회원 댓글의 수정도 같은
 * {@code Comments.edit}을 거친다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentReportEditContractTest extends ReportEditContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    private int writers;

    @BeforeEach
    void enforceTermsCoveringGuests() {
        // 상위 클래스는 비회원 댓글을 켜기 전에 약관을 시행한다. 그 약관은 비회원이 쓴 댓글을 다루지 않으므로, 켠 상태에서 시행한 것으로 다시 준비한다
        CommentFixtures.cleanUp(mails, admins);
    }

    @Override
    protected String targetType() {
        return CommentFeature.TYPE;
    }

    private AdminBrowser writer(long id) {
        return admins.newBrowser()
                .remoteAddress("203.0.113." + (10 + id % 200));
    }

    private long guestComment(String body) {
        writers++;
        long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
        AdminBrowser writer = writer(writers);
        return idOf(writer, writeAsGuest(writer, postId, null, body));
    }

    private AdminBrowser moderator() {
        return admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");
    }

    @Override
    protected Optional<EditPath> authorPath() {
        return Optional.of(new EditPath() {

            @Override
            public long create() {
                return guestComment("방문자가 쓴 댓글");
            }

            @Override
            public MockHttpServletResponse edit(long id, String text) {
                return writer(id).postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(PASSWORD)
                        + ",\"body\":" + json(text) + ",\"version\":" + column(id, "body_version") + "}");
            }
        });
    }

    @Override
    protected Optional<EditPath> adminPath() {
        return Optional.of(new EditPath() {

            @Override
            public long create() {
                long root = guestComment("질문입니다");
                AdminBrowser moderator = moderator();
                return idOf(moderator, moderator.postJson(ADMIN + "/" + root + "/reply", "{\"body\":\"운영자 답변\"}"));
            }

            @Override
            public MockHttpServletResponse edit(long id, String text) {
                AdminBrowser moderator = moderator();
                long version = moderator.json(moderator.get(ADMIN + "/" + id))
                        .get("version")
                        .asLong();
                return moderator.putJson(ADMIN + "/" + id, "{\"body\":" + json(text) + ",\"version\":" + version
                        + "}");
            }
        });
    }

    @Override
    protected String content(long id) {
        String body = column(id, "body");
        return body == null ? "" : body;
    }
}
