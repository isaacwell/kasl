package org.example.demo.memberpost;

import static org.example.demo.memberpost.MemberPostFixtures.contentInDb;
import static org.example.demo.memberpost.MemberPostFixtures.createMember;
import static org.example.demo.memberpost.MemberPostFixtures.createPost;
import static org.example.demo.memberpost.MemberPostFixtures.editPost;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.ReportEditContractTest;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 글이 "신고가 처리 중인 동안 고치지 못한다" 계약을 지키는지 본다. 작성자는 회원 본인의 수정({@code PUT /api/member/member-posts/{id}})으로 고친다. 관리자가 회원 글을
 * 고치는 경로는 없다. 회원만 보는 글이라 신고도 로그인한 다른 회원이 한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/member-post-replay/${random.uuid}"})
class MemberPostReportEditContractTest extends ReportEditContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    /** 글 id → 쓴 회원의 로그인한 브라우저. */
    private final Map<Long, AdminBrowser> writers = new HashMap<>();

    private int created;

    @BeforeEach
    void clearWriters() {
        writers.clear();
    }

    @Override
    protected String targetType() {
        return MemberPostFeature.TYPE;
    }

    @Override
    protected Optional<EditPath> authorPath() {
        return Optional.of(new EditPath() {

            @Override
            public long create() {
                created++;
                AdminBrowser writer = createMember(admins, mails, "edit-writer-" + created);
                long id = createPost(writer, "모임 안내", "처음 쓴 내용").get("id")
                        .asLong();
                writers.put(id, writer);
                return id;
            }

            @Override
            public MockHttpServletResponse edit(long id, String text) {
                AdminBrowser writer = writers.get(id);
                if (writer == null) {
                    throw new IllegalStateException("이 테스트가 만들지 않은 글입니다: " + id);
                }
                return editPost(writer, id, "모임 안내", text);
            }
        });
    }

    /** 관리자는 회원 글을 고치지 않는다: 남이 쓴 글은 신고 조치로 가리거나 지운다. */
    @Override
    protected Optional<EditPath> adminPath() {
        return Optional.empty();
    }

    @Override
    protected String content(long id) {
        return contentInDb(id);
    }

    @Override
    protected AdminBrowser reporter(int sequence) {
        return createMember(admins, mails, "edit-reporter-" + sequence);
    }
}
