package dev.isaacwell.kasl.retention;

import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.springframework.beans.factory.annotation.Autowired;

/** 정보주체 요구 기록(코어)의 사본이 계약을 지키는지: 관리자가 적은 칸이 그대로 남는다. 회원이 쓰지 않는 종류다. */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyRequestHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private AdminTestClient admins;

    @Override
    protected String targetType() {
        return PrivacyFeature.REQUEST_TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        return admin.json(admin.postJson("/api/admin/privacy-requests", "{\"receivedOn\":\"2026-01-01\","
                + "\"channel\":\"EMAIL\",\"kinds\":[\"ACCESS\"],\"relation\":\"SELF\",\"requestDetail\":\"" + marker
                + "\",\"requesterName\":\"홍길동\",\"requesterContact\":\"hong-0199@example.com\",\"version\":0}"))
                .get("id")
                .asLong();
    }
}
