package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.DataSubjectKindContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;

/** 회원의 정보주체 종류가 계약을 지키는지: 닉네임은 일부로, 이메일은 전체로만 찾고 탈퇴하면 빠진다. */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberDataSubjectKindContractTest extends DataSubjectKindContractTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    /** 회원 id → 그 회원의 로그인한 브라우저(탈퇴에 쓴다). */
    private final Map<Long, AdminBrowser> browsers = new HashMap<>();

    @Override
    protected String kindType() {
        return MemberFeature.MEMBER_TYPE;
    }

    @Override
    protected Created create() {
        mails.clear();
        String email = MemberFixtures.email("subject");
        AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "푸른하늘");
        long id = MemberFixtures.memberId(email);
        browsers.put(id, member);
        return new Created(id, List.of("푸른하늘", "른하", email), List.of(email));
    }

    @Override
    protected void erase(long id) {
        int status = Objects.requireNonNull(browsers.get(id))
                .postJson("/api/member/me/withdrawal", "{\"currentPassword\":" + MemberFixtures.json(
                        MemberFixtures.PASSWORD) + ",\"contentChoice\":\"KEEP\"}")
                .getStatus();
        assertThat(status).as("탈퇴 응답")
                .isEqualTo(204);
    }
}
