package org.example.demo.openpost;

import static org.example.demo.openpost.OpenPostFixtures.createMember;
import static org.example.demo.openpost.OpenPostFixtures.createPostWithImages;
import static org.example.demo.openpost.OpenPostFixtures.memberIdOf;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MemberPublicContentContractTest;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.example.demo.DemoApplication;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 회원 이야기를 숨기는 모든 경로가 글과 이미지 주소를 함께 차단하는지 확인한다. 데모의 기본 설정은 회원 업로드를 사용하지 않으므로 이 테스트에서 활성화한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class, properties = {"kasl.member.upload.enabled=true",
        "kasl.replay.dir=build/tmp/open-post-replay/${random.uuid}"})
class OpenPostPublicContentContractTest extends MemberPublicContentContractTest {

    private static final String TITLE = "주말-산행-후기-0199";

    private static final String BODY = "정상에서-본-풍경-0199";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    private @Nullable AdminBrowser author;

    @Override
    protected String ownerType() {
        return OpenPostFeature.TYPE;
    }

    @Override
    protected PublicPost write() {
        AdminBrowser member = createMember(admins, mails, "open-writer");
        author = member;
        long id = createPostWithImages(member, TITLE, BODY).get("id")
                .asLong();
        return new PublicPost(id, memberIdOf(member), "회원 open-writer", List.of(TITLE, BODY, "대표 사진", "모임 사진"));
    }

    @Override
    protected Map<String, MockHttpServletResponse> readByVisitor(long id) {
        AdminBrowser visitor = admins.newBrowser();
        return Map.of("상세 API", visitor.get(OpenPostPublicController.BASE + "/" + id), "목록 API", visitor.get(
                OpenPostPublicController.BASE), "상세의 첫 HTML", visitor.get(OpenPostFeature.PAGE + "/" + id),
                "목록의 첫 HTML",
                visitor.get(OpenPostFeature.PAGE), "RSS", visitor.get(OpenPostFeature.PAGE + "/rss.xml"));
    }

    @Override
    protected List<String> placeMarks() {
        return List.of("\"measure\":\"BLOCKED\"", "\"measure\":\"HIDDEN\"");
    }

    @Override
    protected MockHttpServletResponse deleteByAuthor(long id) {
        return Objects.requireNonNull(author)
                .delete(OpenPostMemberController.BASE + "/" + id);
    }
}
