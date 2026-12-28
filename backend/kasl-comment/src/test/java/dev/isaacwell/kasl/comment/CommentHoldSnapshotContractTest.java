package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.activeMember;
import static dev.isaacwell.kasl.comment.CommentFixtures.email;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.memberId;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 댓글의 보류 시점 사본({@code CommentHoldSnapshots})이 계약을 지키는지 본다. 회원이 쓴 댓글을 회원 본인의 실제 API로 고치고 지운다. 비회원 댓글과 운영자 답글의 수정은
 * {@code CommentRetentionHoldTest}가 본다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentHoldSnapshotContractTest extends HoldSnapshotContractTest {

    private static final String MEMBER = "/api/member/comments";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    /** 댓글 id → 쓴 회원의 로그인한 브라우저. */
    private final Map<Long, AdminBrowser> writers = new HashMap<>();

    /** 댓글 id → 쓴 회원의 id. */
    private final Map<Long, Long> authors = new HashMap<>();

    private int created;

    @BeforeEach
    void enforceRequiredDocuments() {
        // 처리방침을 시행하기 전에는 가입을 받지 않는다. 상위 클래스가 DB를 비운 뒤에 돈다
        admins.enforceRequiredDocuments();
        writers.clear();
        authors.clear();
    }

    @Override
    protected String targetType() {
        return CommentFeature.TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        created++;
        long postId = openPost("MEMBERS", "IMMEDIATE", "IMMEDIATE");
        String address = email("snapshot-writer-" + created);
        AdminBrowser member = activeMember(admins, mails, address, "사본 글쓴이 " + created);
        long id = idOf(member,
                CommentFixtures.postComment(member, "{\"type\":\"" + CommentFixtures.TYPE + "\",\"id\":" + postId
                        + ",\"parentId\":null,\"body\":" + json(marker) + "}"));
        writers.put(id, member);
        authors.put(id, memberId(address));
        return id;
    }

    @Override
    protected boolean editTarget(long id, String marker) {
        int status = writer(id)
                .putJson(MEMBER + "/" + id,
                        "{\"body\":" + json(marker) + ",\"version\":" + CommentFixtures.column(id, "body_version")
                                + "}")
                .getStatus();
        assertThat(status).as("본인 수정 응답")
                .isEqualTo(200);
        return true;
    }

    @Override
    protected boolean deleteTarget(long id) {
        int status = writer(id).delete(MEMBER + "/" + id)
                .getStatus();
        assertThat(status).as("본인 삭제 응답")
                .isEqualTo(204);
        // 미루지 않고 정말 지운다: 내용을 비우고 잠그지 않는다
        assertThat(CommentFixtures.column(id, "body") + " " + CommentFixtures.column(id, "delete_held_at")).as(
                "지운 뒤의 댓글 행")
                .isEqualTo("null null");
        return true;
    }

    private AdminBrowser writer(long id) {
        AdminBrowser writer = writers.get(id);
        if (writer == null) {
            throw new IllegalStateException("이 테스트가 만들지 않은 댓글입니다: " + id);
        }
        return writer;
    }

    @Override
    protected OptionalLong authorOf(long id) {
        Long author = authors.get(id);
        return author == null ? OptionalLong.empty() : OptionalLong.of(author);
    }
}
