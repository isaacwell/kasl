package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.DataSubjectKindContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** 비회원 댓글의 정보주체 종류가 계약을 지키는지: 닉네임과 보이는 본문 앞부분으로만 찾고, 쓴 사람이 삭제하면 빠진다. */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentDataSubjectKindContractTest extends DataSubjectKindContractTest {

    private static final String SHOWN = "첫 모임에서 들은 이야기가 오래 기억에 남아 이렇게 글을 남깁니다. 다음에도 꼭 가겠습니다.";

    private static final String NOT_SHOWN = "제 연락처는 사무실에 남겼습니다";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @BeforeEach
    void enforceGuestDocuments() {
        // 비회원 댓글을 다루는 처리방침이 있어야 비회원의 댓글을 받는다. 상위 클래스가 DB를 비운 뒤에 돈다
        CommentFixtures.cleanUp(mails, admins);
    }

    @Override
    protected String kindType() {
        return CommentFeature.TYPE;
    }

    @Override
    protected Created create() {
        long postId = openPost("BOTH", "IMMEDIATE", "IMMEDIATE");
        AdminBrowser visitor = admins.newBrowser();
        long id = idOf(visitor, writeAsGuest(visitor, postId, null, SHOWN + " " + NOT_SHOWN));
        return new Created(id, List.of("손님", "첫 모임에서"), List.of(NOT_SHOWN));
    }

    @Override
    protected void erase(long id) {
        int status = admins.newBrowser()
                .postJson("/api/public/comments/" + id + "/delete", "{\"password\":" + json(PASSWORD) + "}")
                .getStatus();
        assertThat(status).as("비회원 본인의 삭제 응답")
                .isEqualTo(204);
    }
}
