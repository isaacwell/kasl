package org.example.demo.openpost;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.TestImages;
import java.util.ArrayList;
import java.util.List;
import org.example.demo.DemoMembers;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 회원 이야기 테스트가 함께 사용하는 도우미: {@link DemoMembers}가 만든 회원의 API로 글을 등록한다.
 */
final class OpenPostFixtures {

    static final String BASE = OpenPostMemberController.BASE;

    private OpenPostFixtures() {
    }

    static String emailOf(String name) {
        return DemoMembers.emailOf(name);
    }

    static AdminBrowser createMember(AdminTestClient admins, CapturedMails mails, String name) {
        return DemoMembers.create(admins, mails, name);
    }

    /** 요청의 {@code body} 값(JSON): 문단 하나와 이미지. 이미지의 대체 텍스트는 "모임 사진"이다. */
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

    /** 이 브라우저로 로그인한 회원의 id. */
    static long memberIdOf(AdminBrowser member) {
        return member.json(member.get("/api/member/me"))
                .get("id")
                .asLong();
    }

    /** 글을 등록하고 응답을 돌려준다. */
    static JsonNode createPost(AdminBrowser member, String title, String body) {
        MockHttpServletResponse response = member.postJson(BASE,
                "{\"title\":" + json(title) + ",\"body\":" + bodyOf(member, body) + "}");
        assertThat(response.getStatus()).as("글 등록의 상태 코드")
                .isEqualTo(201);
        return member.json(response);
    }

    /** DB에 저장된 글의 버전. 행이 없으면 0. */
    static long versionInDb(long id) {
        return superuser().sql("SELECT version FROM site.open_post WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .optional()
                .orElse(0L);
    }

    /** 현재 버전으로 글을 수정하는 요청을 보낸다. */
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

    /** DB에 저장된 글의 제목과 본문(줄바꿈으로 연결하고 문단 태그만 제외한다). 행이 없으면 "없음". */
    static String contentInDb(long id) {
        return superuser().sql(
                "SELECT title || E'\\n' || regexp_replace(body, '</?p>', '', 'g') FROM site.open_post WHERE id = :id")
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

    /** JSON 문자열 값(따옴표와 역슬래시만 처리한다). */
    static String json(String value) {
        return "\"" + value.replace("\\", "\\\\")
                .replace("\"", "\\\"") + "\"";
    }

    /** 대표 이미지(대체 텍스트 "대표 사진")와 본문 이미지가 있는 글을 등록한다. */
    static JsonNode createPostWithImages(AdminBrowser member, String title, String body) {
        MockHttpServletResponse response = member.postJson(BASE, "{\"title\":" + json(title) + ",\"body\":" + bodyOf(
                member, body, uploadImage(member)) + ",\"cover\":{\"fileId\":\"" + uploadImage(member)
                + "\",\"altState\":\"DESCRIBED\",\"alt\":\"대표 사진\"}}");
        assertThat(response.getStatus()).as("이미지가 있는 글 등록의 상태 코드")
                .isEqualTo(201);
        return member.json(response);
    }

    /** 회원이 이미지를 업로드하고 파일 id를 돌려준다. 업로드마다 다른 파일이 된다. */
    static String uploadImage(AdminBrowser member) {
        return member.json(member.perform(MockMvcRequestBuilders.multipart("/api/member/uploads/images")
                .file(new MockMultipartFile("file", "사진.jpg", "image/jpeg", TestImages.jpeg(320, 240)))
                .param("slot", "content")))
                .get("fileId")
                .asString();
    }

    /** 방문자가 일반 사유로 신고하고 신고의 id를 돌려준다. */
    static long report(AdminTestClient admins, long id) {
        MockHttpServletResponse response = admins.newBrowser()
                .postJson("/api/public/reports", "{\"targetType\":\"" + OpenPostFeature.TYPE + "\",\"targetId\":" + id
                        + ",\"reason\":\"SPAM\",\"detail\":\"테스트의 신고\"}");
        assertThat(response.getStatus()).as("신고 접수의 상태 코드")
                .isEqualTo(201);
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    /** 신고를 처리한다. */
    static void handle(AdminTestClient admins, long reportId, String action) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        String url = "/api/admin/reports/" + reportId;
        long version = admin.json(admin.get(url))
                .get("version")
                .asLong();
        String days = action.equals("TEMPORARY_BLOCK") ? ",\"days\":7" : "";
        assertThat(admin.postJson(url + "/handle", "{\"action\":\"" + action + "\",\"note\":\"테스트의 처리\",\"version\":"
                + version + days + "}")
                .getStatus()).as("신고 처리의 상태 코드")
                .isEqualTo(200);
    }
}
