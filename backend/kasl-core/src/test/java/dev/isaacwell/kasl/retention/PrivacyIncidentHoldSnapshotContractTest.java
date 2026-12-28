package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.springframework.beans.factory.annotation.Autowired;

/** 유출 사고 기록(코어)의 사본이 계약을 지키는지: 관리자가 적은 칸이 그대로 남는다. 회원이 쓰지 않는 종류다. */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyIncidentHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private AdminTestClient admins;

    @Override
    protected String targetType() {
        return PrivacyFeature.INCIDENT_TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        return admin.json(admin.postJson("/api/admin/privacy-incidents", "{\"title\":\"" + marker
                + "\",\"kind\":\"BREACH\",\"knownAt\":\"2026-01-01T00:00:00Z\",\"knownHow\":\"시험용 경위\","
                + "\"affectedGroups\":[\"FORM_SUBMITTERS\"],\"subjectEstimate\":2,\"sensitiveOrUnique\":\"NO\","
                + "\"externalIntrusion\":\"NO\",\"reportStatus\":\"PENDING\",\"version\":0}"))
                .get("id")
                .asLong();
    }
}
