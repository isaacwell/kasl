package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.FakeIdentityVerifier;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 성인 여부와 성명까지 보관하도록 고른 사이트: 고른 항목이 저장되고 생년월일은 어디에도 없다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.member.identity.store=DI,ADULT,NAME")
class MemberIdentityStoreTest {

    private static final String DI = "DI-TEST-0199-CCCC-DDDD";

    private static final String NAME = "시험성명영일구구";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        LogLeakMarkers.register(DI, NAME);
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("성인 여부와 성명을 고른 사이트에서는 성인 확인 날짜와 성명이 함께 저장된다")
        void verify_storeAdultAndName_keepsBoth() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("store"), "회원");

            // When
            String requestId = MemberFixtures.startIdentity(member, FakeIdentityVerifier.PROVIDER);
            JsonNode identity = member.json(MemberFixtures.sendIdentity(member, FakeIdentityVerifier.PROVIDER, "ok|"
                    + requestId + "|" + DI + "|" + NAME + "|true"))
                    .get("identity");

            // Then
            assertThat(List.of(identity.get("adult")
                    .asString(),
                    identity.get("adultVerifiedOn")
                            .asString(),
                    identity.get("name")
                            .asString()))
                    .containsExactly("true", "2026-01-01", NAME);
        }
    }
}
