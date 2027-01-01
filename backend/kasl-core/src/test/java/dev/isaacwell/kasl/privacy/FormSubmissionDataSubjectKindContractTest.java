package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.DataSubjectKindContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** 폼 제출의 정보주체 종류(코어)가 계약을 지키는지: 이름·이메일·전화번호 모두 전체가 같을 때만 찾고 관리자가 파기하면 빠진다. */
@KaslIntegrationTest(classes = TestApplication.class)
class FormSubmissionDataSubjectKindContractTest extends DataSubjectKindContractTest {

    @Autowired
    private AdminTestClient admins;

    @Override
    protected String kindType() {
        return FormSubmissionService.TARGET;
    }

    @Override
    protected Created create() {
        MockHttpServletResponse response = admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                        "{\"values\":{\"name\":\"김가상\",\"email\":\"visitor@example.com\",\"phone\":\"010-0000-1234\","
                                + "\"message\":\"후원 방법을 알고 싶습니다\"},\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,"
                                + "\"policyVersion\":\"1\"}}");
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        long id = TestArticles.db()
                .sql("SELECT max(id) FROM kasl.form_submission")
                .query((result, rowNumber) -> result.getLong(1))
                .single();
        return new Created(id, List.of("김가상", "visitor@example.com", "010-0000-1234"),
                List.of("김가상", "visitor@example.com", "010-0000-1234", "후원 방법을 알고 싶습니다"));
    }

    @Override
    protected void erase(long id) {
        int status = admins.loginWith("form-test-inquiry:VIEW", "form-test-inquiry:DELETE")
                .deleteJson("/api/admin/forms/" + TestForms.INQUIRY + "/submissions/" + id,
                        "{\"cause\":\"DATA_SUBJECT_REQUEST\"}")
                .getStatus();
        assertThat(status).as("파기 응답")
                .isEqualTo(204);
    }
}
