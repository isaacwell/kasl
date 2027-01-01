package org.example.demo.openpost;

import static org.example.demo.openpost.OpenPostFixtures.createMember;
import static org.example.demo.openpost.OpenPostFixtures.createPost;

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
 * 회원 이야기가 "개인정보 노출로 숨긴 글의 자리에는 숨긴 사실만 남긴다" 계약을 지키는지 확인한다. 로그인하지 않은 방문자가 읽는다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {
        "kasl.replay.dir=build/tmp/open-post-replay/${random.uuid}"})
class OpenPostExposureHiddenContractTest extends ExposureHiddenContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Override
    protected String targetType() {
        return OpenPostFeature.TYPE;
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
        AdminBrowser visitor = admins.newBrowser();
        return Map.of("상세", visitor.get(OpenPostPublicController.BASE + "/" + id), "목록", visitor.get(
                OpenPostPublicController.BASE));
    }

    @Override
    protected String placeMark() {
        return "\"measure\":\"HIDDEN\"";
    }
}
