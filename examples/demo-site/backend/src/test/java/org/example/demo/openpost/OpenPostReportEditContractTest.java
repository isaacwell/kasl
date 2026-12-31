package org.example.demo.openpost;

import static org.example.demo.openpost.OpenPostFixtures.contentInDb;
import static org.example.demo.openpost.OpenPostFixtures.createMember;
import static org.example.demo.openpost.OpenPostFixtures.createPost;
import static org.example.demo.openpost.OpenPostFixtures.editPost;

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
 * 회원 이야기가 "신고가 처리 중인 동안 수정하지 못한다" 계약을 지키는지 확인한다. 관리자가 수정하는 경로는 없다. 신고는 비회원이 한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/open-post-replay/${random.uuid}"})
class OpenPostReportEditContractTest extends ReportEditContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    /** 글 id → 작성한 회원의 로그인한 브라우저. */
    private final Map<Long, AdminBrowser> writers = new HashMap<>();

    private int created;

    @BeforeEach
    void clearWriters() {
        writers.clear();
    }

    @Override
    protected String targetType() {
        return OpenPostFeature.TYPE;
    }

    @Override
    protected Optional<EditPath> authorPath() {
        return Optional.of(new EditPath() {

            @Override
            public long create() {
                created++;
                AdminBrowser writer = createMember(admins, mails, "edit-writer-" + created);
                long id = createPost(writer, "모임 안내", "처음 작성한 내용").get("id")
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

    /** 관리자는 회원 이야기를 수정하지 않는다. */
    @Override
    protected Optional<EditPath> adminPath() {
        return Optional.empty();
    }

    @Override
    protected String content(long id) {
        return contentInDb(id);
    }
}
