package org.example.demo.openpost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.demo.openpost.OpenPostFixtures.BASE;
import static org.example.demo.openpost.OpenPostFixtures.contentInDb;
import static org.example.demo.openpost.OpenPostFixtures.createMember;
import static org.example.demo.openpost.OpenPostFixtures.createPost;
import static org.example.demo.openpost.OpenPostFixtures.editPost;
import static org.example.demo.openpost.OpenPostFixtures.memberIdOf;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;
import org.example.demo.DemoApplication;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 회원 이야기의 보류 시점 사본({@code OpenPostHoldSnapshots})이 계약을 지키는지 확인한다. 작성자의 실제 API로 수정하고 삭제한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/open-post-replay/${random.uuid}"})
class OpenPostHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    /** 글 id → 작성한 회원의 로그인한 브라우저. */
    private final Map<Long, AdminBrowser> writers = new HashMap<>();

    /** 글 id → 작성한 회원의 id. */
    private final Map<Long, Long> authors = new HashMap<>();

    private int created;

    @BeforeEach
    void enforceRequiredDocuments() {
        // 처리방침을 시행하기 전에는 가입을 받지 않는다. 상위 클래스가 DB를 비운 뒤에 실행된다
        admins.enforceRequiredDocuments();
        writers.clear();
        authors.clear();
    }

    @Override
    protected String targetType() {
        return OpenPostFeature.TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        created++;
        String name = "snapshot-" + created;
        AdminBrowser member = createMember(admins, mails, name);
        long id = createPost(member, "사본 테스트 글", marker).get("id")
                .asLong();
        writers.put(id, member);
        authors.put(id, memberIdOf(name));
        return id;
    }

    @Override
    protected boolean editTarget(long id, String marker) {
        int status = editPost(writer(id), id, "사본 테스트 글", marker).getStatus();
        // 보류가 있어도 응답과 저장된 내용은 보류가 없을 때와 같다
        assertThat(status + " " + contentInDb(id)).as("본인 수정 응답과 저장된 내용")
                .isEqualTo("200 사본 테스트 글\n" + marker);
        return true;
    }

    @Override
    protected boolean deleteTarget(long id) {
        int status = writer(id).delete(BASE + "/" + id)
                .getStatus();
        // 보류가 있어도 행까지 삭제한다
        assertThat(status + " " + contentInDb(id)).as("본인 삭제 응답과 삭제한 뒤의 행")
                .isEqualTo("204 없음");
        return true;
    }

    @Override
    protected OptionalLong authorOf(long id) {
        Long author = authors.get(id);
        return author == null ? OptionalLong.empty() : OptionalLong.of(author);
    }

    private AdminBrowser writer(long id) {
        AdminBrowser writer = writers.get(id);
        if (writer == null) {
            throw new IllegalStateException("이 테스트가 만들지 않은 글입니다: " + id);
        }
        return writer;
    }
}
