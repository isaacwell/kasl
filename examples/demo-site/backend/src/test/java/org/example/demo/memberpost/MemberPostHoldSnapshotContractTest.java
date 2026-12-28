package org.example.demo.memberpost;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.demo.memberpost.MemberPostFixtures.BASE;
import static org.example.demo.memberpost.MemberPostFixtures.contentInDb;
import static org.example.demo.memberpost.MemberPostFixtures.createMember;
import static org.example.demo.memberpost.MemberPostFixtures.createPost;
import static org.example.demo.memberpost.MemberPostFixtures.editPost;
import static org.example.demo.memberpost.MemberPostFixtures.memberIdOf;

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
 * 회원 글의 보류 시점 사본({@code MemberPostHoldSnapshots})이 계약을 지키는지 본다. 회원 본인의 실제 API로 고치고 지운다: 보류가 걸려 있어도 고친 내용이 저장되고, 지운 글은
 * 행까지 정말 지워지며, 사본은 처음 내용 그대로다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/member-post-replay/${random.uuid}"})
class MemberPostHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    /** 글 id → 쓴 회원의 로그인한 브라우저. */
    private final Map<Long, AdminBrowser> writers = new HashMap<>();

    /** 글 id → 쓴 회원의 id. */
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
        return MemberPostFeature.TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        created++;
        String name = "snapshot-" + created;
        AdminBrowser member = createMember(admins, mails, name);
        long id = createPost(member, "사본 시험 글", marker).get("id")
                .asLong();
        writers.put(id, member);
        authors.put(id, memberIdOf(name));
        return id;
    }

    @Override
    protected boolean editTarget(long id, String marker) {
        int status = editPost(writer(id), id, "사본 시험 글", marker).getStatus();
        // 보류가 걸려 있어도 평소대로 고친다: 응답과 저장된 내용이 보류가 없을 때와 같다
        assertThat(status + " " + contentInDb(id)).as("본인 수정 응답과 저장된 내용")
                .isEqualTo("200 사본 시험 글\n" + marker);
        return true;
    }

    @Override
    protected boolean deleteTarget(long id) {
        int status = writer(id).delete(BASE + "/" + id)
                .getStatus();
        // 미루지 않고 정말 지운다: 잠가 두지 않고 행까지 지운다
        assertThat(status + " " + contentInDb(id)).as("본인 삭제 응답과 지운 뒤의 행")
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
