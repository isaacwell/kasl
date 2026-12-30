package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** 폼 제출의 사본(코어)이 계약을 지키는지: 방문자가 공개 폼으로 낸 답이 그대로 남는다. */
@KaslIntegrationTest(classes = TestApplication.class)
class FormSubmissionHoldSnapshotContractTest extends HoldSnapshotContractTest {

    @Autowired
    private AdminTestClient admins;

    @Override
    protected String targetType() {
        return FormSubmissionService.TARGET;
    }

    @Override
    protected long createTarget(String marker) {
        // 처리방침을 시행하기 전에는 받지 않는다
        admins.enforceRequiredDocuments();
        MockHttpServletResponse response = admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                        "{\"values\":{\"name\":\"김가상\",\"email\":\"visitor@example.com\",\"message\":\"" + marker
                                + "\"},\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}");
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }
}
