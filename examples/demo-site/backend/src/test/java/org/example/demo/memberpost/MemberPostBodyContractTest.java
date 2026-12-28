package org.example.demo.memberpost;

import static org.example.demo.memberpost.MemberPostFixtures.BASE;
import static org.example.demo.memberpost.MemberPostFixtures.createMember;
import static org.example.demo.memberpost.MemberPostFixtures.superuser;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MemberBodyContractTest;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * 회원 글의 본문이 정화를 거쳐 저장되고 나가는지, 남의 이미지와 허용하지 않는 동영상을 거부하는지, 본문의 개인정보를 찾는지 본다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/member-post-replay/${random.uuid}"})
class MemberPostBodyContractTest extends MemberBodyContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private JsonMapper json;

    private @Nullable AdminBrowser writer;

    private @Nullable AdminBrowser other;

    @BeforeEach
    void forgetWriter() {
        mails.clear();
        writer = null;
        other = null;
    }

    /** 테스트마다 회원 한 사람이 쓰고 읽는다. */
    private AdminBrowser writer() {
        AdminBrowser current = writer;
        if (current == null) {
            current = createMember(admins, mails, "body-writer");
            writer = current;
        }
        return current;
    }

    private AdminBrowser other() {
        AdminBrowser current = other;
        if (current == null) {
            current = createMember(admins, mails, "body-other");
            other = current;
        }
        return current;
    }

    @Override
    protected long writerId() {
        return MemberPostFixtures.memberIdOf(writer());
    }

    @Override
    protected long otherWriterId() {
        return MemberPostFixtures.memberIdOf(other());
    }

    @Override
    protected String ownerType() {
        return MemberPostFeature.TYPE;
    }

    @Override
    protected MockHttpServletResponse write(Map<String, Object> body) {
        return writer().postJson(BASE, json.writeValueAsString(Map.of("title", "본문 확인", "body", body)));
    }

    @Override
    protected MockHttpServletResponse editAsOther(long id, Map<String, Object> body) {
        return other().putJson(BASE + "/" + id, json.writeValueAsString(Map.of("title", "남이 고침", "body", body,
                "version", MemberPostFixtures.versionInDb(id))));
    }

    @Override
    protected long latestId() {
        return superuser().sql("SELECT max(id) FROM site.member_post")
                .query(Long.class)
                .single();
    }

    @Override
    protected String storedHtml(long id) {
        return superuser().sql("SELECT body FROM site.member_post WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    @Override
    protected int storedSanitizerVersion(long id) {
        return superuser().sql("SELECT html_sanitizer_version FROM site.member_post WHERE id = :id")
                .param("id", id)
                .query(Integer.class)
                .single();
    }

    @Override
    protected void storeDirectly(long id, String html) {
        superuser().sql("UPDATE site.member_post SET body = :html WHERE id = :id")
                .param("html", html)
                .param("id", id)
                .update();
    }

    @Override
    protected String readHtml(long id) {
        return writer().json(writer().get(BASE + "/" + id))
                .get("renderedHtml")
                .asString();
    }
}
