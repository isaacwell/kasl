package org.example.demo.memberpost;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 회원 글 테스트들이 함께 쓰는 도우미: 실제 가입·로그인으로 회원을 만들고 그 회원의 API로 글을 쓴다. 이메일과 비밀번호는 지어낸 값이고 로그 누출 검사에 알린다.
 */
final class MemberPostFixtures {

    static final String BASE = MemberPostController.BASE;

    static final String PASSWORD = "Maple-Harbor-Lantern-27";

    private MemberPostFixtures() {
    }

    static String emailOf(String name) {
        String local = "demo-post-" + name + "-0199";
        LogLeakMarkers.register(local, PASSWORD);
        return local + "@example.org";
    }

    /** 코드로 이메일을 확인하고 가입한 뒤 로그인한 브라우저. 닉네임은 "회원 {name}"이다. */
    static AdminBrowser createMember(AdminTestClient admins, CapturedMails mails, String name) {
        String email = emailOf(name);
        AdminBrowser browser = admins.newBrowser();
        // 가입은 이메일 → 6자리 코드 → 정보 순서다
        browser.postJson("/api/member/auth/signup/code", "{\"email\":\"" + email + "\"}");
        String code = mails.codeOf(mails.lastTo(email));
        browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":\"" + code + "\"}");
        browser.postJson("/api/member/auth/signup", "{\"password\":\"" + PASSWORD + "\",\"nickname\":\"" + "회원 " + name
                + "\",\"ageOver14\":true,\"termsVersion\":1}");
        browser.postJson("/api/member/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD
                + "\"}");
        return browser;
    }

    /** 요청의 {@code body} 값(JSON): 편집기가 내는 것과 같은 문단 하나와 그 아래의 이미지. 이미지에는 대체 텍스트 "모임 사진"을 넣고, 이 회원이 쓰기 시작한 글로 적는다. */
    static String bodyOf(AdminBrowser member, String text, String... imageFileIds) {
        StringBuilder html = new StringBuilder("<p>").append(text)
                .append("</p>");
        List<String> images = new ArrayList<>();
        for (String fileId : imageFileIds) {
            html.append("<img data-kasl-file=\"")
                    .append(fileId)
                    .append("\">");
            images.add("{\"fileId\":\"" + fileId + "\",\"altState\":\"DESCRIBED\",\"alt\":\"모임 사진\"}");
        }
        return "{\"html\":" + json(html.toString()) + ",\"images\":[" + String.join(",", images) + "],\"writerId\":"
                + memberIdOf(member) + "}";
    }

    /** 이 브라우저에 로그인한 회원의 id. */
    static long memberIdOf(AdminBrowser member) {
        return member.json(member.get("/api/member/me"))
                .get("id")
                .asLong();
    }

    /** 회원이 글을 쓰고 상세 응답을 돌려준다. */
    static JsonNode createPost(AdminBrowser member, String title, String body) {
        MockHttpServletResponse response = member.postJson(BASE,
                "{\"title\":" + json(title) + ",\"body\":" + bodyOf(member, body) + "}");
        assertThat(response.getStatus()).as("글 쓰기의 상태 코드")
                .isEqualTo(201);
        return member.json(response);
    }

    /** DB에 저장된 글의 버전. 행이 없으면 0. */
    static long versionInDb(long id) {
        return superuser().sql("SELECT version FROM site.member_post WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .optional()
                .orElse(0L);
    }

    /** 회원이 자기 글을 지금 버전으로 고치는 요청을 보낸다. */
    static MockHttpServletResponse editPost(AdminBrowser member, long id, String title, String body) {
        return member.putJson(BASE + "/" + id, "{\"title\":" + json(title) + ",\"body\":" + bodyOf(member, body)
                + ",\"version\":" + versionInDb(id) + "}");
    }

    static long memberIdOf(String name) {
        return superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", emailOf(name))
                .query(Long.class)
                .single();
    }

    /** DB에 저장된 글의 제목과 본문(줄바꿈으로 잇고 문단 태그만 뺀다). 행이 없으면 "없음". */
    static String contentInDb(long id) {
        return superuser().sql(
                "SELECT title || E'\\n' || regexp_replace(body, '</?p>', '', 'g') FROM site.member_post WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .optional()
                .orElse("없음");
    }

    static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** JSON 문자열 값(따옴표와 역슬래시만 막는다: 테스트가 넣는 글자는 그 밖의 제어 문자를 쓰지 않는다). */
    static String json(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"") + "\"";
    }
}
