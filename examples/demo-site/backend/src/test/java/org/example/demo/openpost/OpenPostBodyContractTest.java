package org.example.demo.openpost;

import static org.example.demo.openpost.OpenPostFixtures.BASE;
import static org.example.demo.openpost.OpenPostFixtures.createMember;
import static org.example.demo.openpost.OpenPostFixtures.superuser;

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
 * 회원 이야기의 본문이 회원 본문의 계약을 지키는지 확인한다. 읽는 쪽은 로그인하지 않은 방문자다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/open-post-replay/${random.uuid}"})
class OpenPostBodyContractTest extends MemberBodyContractTest {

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

    /** 테스트마다 회원 한 사람이 작성한다. */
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
        return OpenPostFixtures.memberIdOf(writer());
    }

    @Override
    protected long otherWriterId() {
        return OpenPostFixtures.memberIdOf(other());
    }

    @Override
    protected String ownerType() {
        return OpenPostFeature.TYPE;
    }

    @Override
    protected MockHttpServletResponse write(Map<String, Object> body) {
        return writer().postJson(BASE, json.writeValueAsString(Map.of("title", "본문 확인", "body", body)));
    }

    @Override
    protected MockHttpServletResponse editAsOther(long id, Map<String, Object> body) {
        return other().putJson(BASE + "/" + id, json.writeValueAsString(Map.of("title", "남이 고침", "body", body,
                "version", OpenPostFixtures.versionInDb(id))));
    }

    @Override
    protected long latestId() {
        return superuser().sql("SELECT max(id) FROM site.open_post")
                .query(Long.class)
                .single();
    }

    @Override
    protected String storedHtml(long id) {
        return superuser().sql("SELECT body FROM site.open_post WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    @Override
    protected int storedSanitizerVersion(long id) {
        return superuser().sql("SELECT html_sanitizer_version FROM site.open_post WHERE id = :id")
                .param("id", id)
                .query(Integer.class)
                .single();
    }

    @Override
    protected void storeDirectly(long id, String html) {
        superuser().sql("UPDATE site.open_post SET body = :html WHERE id = :id")
                .param("html", html)
                .param("id", id)
                .update();
    }

    @Override
    protected String readHtml(long id) {
        return admins.newBrowser()
                .json(admins.newBrowser()
                        .get(OpenPostPublicController.BASE + "/" + id))
                .get("renderedHtml")
                .asString();
    }
}
