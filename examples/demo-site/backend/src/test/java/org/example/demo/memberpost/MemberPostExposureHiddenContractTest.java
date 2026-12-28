package org.example.demo.memberpost;

import static org.example.demo.memberpost.MemberPostFixtures.BASE;
import static org.example.demo.memberpost.MemberPostFixtures.createMember;
import static org.example.demo.memberpost.MemberPostFixtures.createPost;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.ExposureHiddenContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.List;
import java.util.Map;
import org.example.demo.DemoApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 글이 "개인정보 노출로 숨긴 글의 자리에는 숨긴 사실만 남긴다" 계약을 지키는지 본다. 회원만 보는 글이라 로그인한 다른 회원이 읽는다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/member-post-replay/${random.uuid}"})
class MemberPostExposureHiddenContractTest extends ExposureHiddenContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    private int readers;

    @Override
    protected String targetType() {
        return MemberPostFeature.TYPE;
    }

    @Override
    protected Written write() {
        AdminBrowser writer = createMember(admins, mails, "hidden-writer");
        long id = createPost(writer, "모임 명단", "연락처를 적은 글").get("id")
                .asLong();
        return new Written(id, List.of("모임 명단", "연락처를 적은 글", "회원 hidden-writer"));
    }

    @Override
    protected Map<String, MockHttpServletResponse> readByOthers(long id) {
        readers++;
        AdminBrowser reader = createMember(admins, mails, "hidden-reader-" + readers);
        return Map.of("상세", reader.get(BASE + "/" + id), "목록", reader.get(BASE));
    }

    @Override
    protected String placeMark() {
        return "\"measure\":\"HIDDEN\"";
    }
}
