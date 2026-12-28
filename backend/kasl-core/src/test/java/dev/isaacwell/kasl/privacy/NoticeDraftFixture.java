package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import java.util.ArrayList;
import java.util.List;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 유출 통지 테스트가 함께 쓰는 요청. 관리자 화면이 부르는 주소를 그대로 부른다. */
final class NoticeDraftFixture {

    static final String INCIDENTS = "/api/admin/privacy-incidents";

    /** 메일을 보내지 않고 화면 밖에서 알린 글. */
    static final String OTHER_TEXT = "\"source\":\"OTHER\",\"text\":\"이름과 이메일 주소가 유출되었습니다. 담당 부서로 연락해 주십시오.\"";

    /** 처리방침에 연락처가 없을 때의 답. 있으면 서버가 버린다. */
    static final String CONTACT = "\"contact\":{\"department\":\"개인정보 보호 담당\",\"email\":\"privacy-0199@example.org\"}";

    private NoticeDraftFixture() {
    }

    static String draftPath(long incidentId) {
        return INCIDENTS + "/" + incidentId + "/notice-draft";
    }

    /** 성공한 응답의 본문. */
    static JsonNode ok(AdminBrowser admin, MockHttpServletResponse response) {
        JsonNode body = admin.json(response);
        assertThat(response.getStatus()).as("응답 %s", body)
                .isEqualTo(200);
        return body;
    }

    /** 한 유출 대상의 항목 답({@code "MEMBERS":{…}}). */
    static String leaked(String group, String... items) {
        List<String> quoted = new ArrayList<>();
        for (String item : items) {
            quoted.add("\"" + item + "\"");
        }
        return "\"" + group + "\":{\"items\":[" + String.join(",", quoted) + "],\"others\":[],\"sameAsFirst\":false}";
    }

    /** 답 저장 요청. */
    static String answers(String leakedItems, String more, String languages, long version) {
        return "{\"answers\":{\"incidentType\":\"LEAK\",\"leakedItems\":{" + leakedItems
                + "},\"whenAndHowUnknown\":false," + CONTACT + more
                + "},\"languages\":" + languages + ",\"version\":" + version + "}";
    }

    /** 모든 유출 대상에게 같은 항목(이름, 이메일 주소)을 알리는 통지문. 보낼 수 있는 상태의 버전을 돌려준다. */
    static long createDraft(AdminBrowser admin, long incidentId) {
        return createDraft(admin, incidentId, "\"kind\":\"BREACH\"");
    }

    /** 통지의 종류를 정해 만드는, 보낼 수 있는 상태의 통지문. 이미 통지문이 있으면 새로 시작한다. */
    static long createDraft(AdminBrowser admin, long incidentId, String kind) {
        List<String> leaked = new ArrayList<>();
        for (JsonNode group : ok(admin, admin.get(INCIDENTS + "/" + incidentId)).get("affectedGroups")) {
            leaked.add(leaked(group.asString(), "NAME", "EMAIL"));
        }
        JsonNode before = ok(admin, admin.get(draftPath(incidentId))).at("/draft/version");
        JsonNode started = ok(admin, admin.postJson(draftPath(incidentId) + "/start", "{" + kind + (before.isNumber()
                ? ",\"version\":" + before.asLong()
                : "") + "}"));
        JsonNode view = ok(admin, admin.putJson(draftPath(incidentId) + "/answers", answers(String.join(",", leaked),
                ",\"whenAndHow\":\"시험용 경위입니다\",\"measures\":[\"BLOCKED\"],\"update\":\"더 확인한 내용입니다\"",
                "{\"en\":\"DEFAULT\"}", started.at("/draft/version")
                        .asLong())));
        assertThat(view.get("problems")
                .toString()).as("보낼 수 있는 통지문")
                .isEqualTo("[]");
        return view.at("/draft/version")
                .asLong();
    }

    /** 폼 경로의 미리보기로 확인한 통지문의 버전과 해시, 언어마다 받는 사람의 수. 발송 요청에 그대로 넣는다. */
    static String confirmed(AdminBrowser admin, long incidentId, String target) {
        JsonNode notice = ok(admin, admin.postJson(INCIDENTS + "/" + incidentId + "/form-notices/preview", target))
                .get("notice");
        return "\"draftVersion\":" + notice.get("draftVersion")
                .asLong() + ",\"previewHash\":\""
                + notice.get("previewHash")
                        .asString()
                + "\",\"expectedCounts\":" + notice.get("byLocale");
    }

    /** 통지문을 만들고 미리보기로 확인한 폼 경로의 발송 요청. */
    static String createFormNotice(AdminBrowser admin, long incidentId, String target) {
        createDraft(admin, incidentId);
        return "{\"target\":" + target + "," + confirmed(admin, incidentId, target) + ",\"version\":0}";
    }
}
