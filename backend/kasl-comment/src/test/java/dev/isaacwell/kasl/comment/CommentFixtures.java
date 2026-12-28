package dev.isaacwell.kasl.comment;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 댓글 모듈 테스트의 도우미. 값은 모두 지어낸 것이다(예시 도메인, 문서용 IP 대역).
 */
final class CommentFixtures {

    /** 게시판 글의 종류. */
    static final String TYPE = "board-post";

    static final String PUBLIC = "/api/public/comments";

    static final String ADMIN = "/api/admin/comments";

    static final String SETTINGS = "/api/admin/comment-settings";

    static final String MEMBER = "/api/member/comments";

    /** 비회원 댓글의 테스트용 비밀번호. */
    static final String PASSWORD = "가나다라마바사아자차1234567";

    /** 회원의 테스트용 비밀번호(회원 모듈 규칙을 지킨다). */
    static final String MEMBER_PASSWORD = "Maple-Harbor-Lantern-27";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private CommentFixtures() {
    }

    /**
     * 회원으로 댓글을 쓴다. 화면처럼 지금 로그인한 회원의 id를 {@code writerId}로 더한다. 내 정보를 읽을 수 없으면(정지된 회원 등) 0을 보낸다.
     *
     * @param body
     *            {@code writerId}가 없는 요청(JSON 객체)
     */
    static MockHttpServletResponse postComment(AdminBrowser member, String body) {
        MockHttpServletResponse me = member.get("/api/member/me");
        long writerId = me.getStatus() == 200
                ? member.json(me)
                        .get("id")
                        .asLong()
                : 0;
        return member.postJson(MEMBER, body.substring(0, body.lastIndexOf('}')) + ",\"writerId\":" + writerId + "}");
    }

    static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /**
     * DB를 비우고 개인정보 처리방침과 이용약관을 시행해 둔다: 시행하기 전에는 가입·비회원 댓글을 받지 않는다. 두 문서는 비회원 댓글을 켠 상태에서 시행한다: 끈 채 시행한 문서는 비회원이 쓴 댓글을
     * 다루지 않아, 뒤에 켜도 비회원 댓글을 받지 않는다. 켠 설정은 시행한 뒤 지워 테스트는 설정이 없는 상태에서 시작한다.
     */
    static void cleanUp(CapturedMails mails, AdminTestClient admins) {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        allow("*", "BOTH", "IMMEDIATE", "IMMEDIATE");
        admins.enforceRequiredDocuments();
        superuser().sql("DELETE FROM kasl.comment_target_setting")
                .update();
    }

    /**
     * 비회원 댓글을 다루는 처리방침만 시행한다. 켠 상태에서 시행한 뒤 설정을 지워, 테스트는 설정이 없는 상태에서 시작한다.
     */
    static void enforceGuestPrivacyPolicy(AdminTestClient admins) {
        allow("*", "BOTH", "IMMEDIATE", "IMMEDIATE");
        admins.enforceDocument(PolicyKind.PRIVACY_POLICY);
        superuser().sql("DELETE FROM kasl.comment_target_setting")
                .update();
    }

    static String json(@Nullable Object value) {
        return JSON.writeValueAsString(value);
    }

    /** 게시판 하나와 그 안의 공개 글 하나를 만들고 글의 id를 돌려준다. */
    static long publishedPost(String locale) {
        long boardId = board("free");
        return post(boardId, locale, "PUBLISHED");
    }

    /** 게시판(이미 있으면 그것). */
    static long board(String slug) {
        return superuser().sql("""
                INSERT INTO kasl.board (created_at, updated_at, version, slug, description)
                VALUES (now(), now(), 0, :slug, '')
                ON CONFLICT (slug) DO UPDATE SET slug = EXCLUDED.slug RETURNING id
                """)
                .param("slug", slug)
                .query(Long.class)
                .single();
    }

    /** 게시판 글. */
    static long post(long boardId, String locale, String status) {
        return superuser().sql("""
                INSERT INTO kasl.board_post (created_at, updated_at, version, status, published_at, locale, board_id,
                                             title, body, html_sanitizer_version, pinned)
                VALUES (now(), now(), 0, :status, now(), :locale, :board, '시험 글', '<p>본문</p>', 1, false)
                RETURNING id
                """)
                .param("status", status)
                .param("locale", locale)
                .param("board", boardId)
                .query(Long.class)
                .single();
    }

    /** 게시판의 댓글 설정을 정한다(관리자 화면 대신 DB에). */
    static void allow(long boardId, String audience, String memberReview, String guestReview) {
        allow(String.valueOf(boardId), audience, memberReview, guestReview);
    }

    /** 댓글 설정의 줄 하나를 정한다. 범위는 게시판 id나 모든 게시판({@code *})이다. */
    private static void allow(String scope, String audience, String memberReview, String guestReview) {
        superuser()
                .sql("""
                        INSERT INTO kasl.comment_target_setting (owner_type, scope, audience, member_review, guest_review, updated_at)
                        VALUES ('board-post', :scope, :audience, :memberReview, :guestReview, now())
                        ON CONFLICT (owner_type, scope) DO UPDATE SET audience = EXCLUDED.audience,
                            member_review = EXCLUDED.member_review, guest_review = EXCLUDED.guest_review
                        """)
                .param("scope", scope)
                .param("audience", audience)
                .param("memberReview", memberReview)
                .param("guestReview", guestReview)
                .update();
    }

    /** 글의 게시판 id. */
    static long boardOf(long postId) {
        return superuser().sql("SELECT board_id FROM kasl.board_post WHERE id = :id")
                .param("id", postId)
                .query(Long.class)
                .single();
    }

    /** 공개 글 하나를 만들고 댓글을 켠다. */
    static long openPost(String audience, String memberReview, String guestReview) {
        long postId = publishedPost("ko");
        allow(boardOf(postId), audience, memberReview, guestReview);
        return postId;
    }

    /** 작성 표를 받는다. */
    static String formToken(AdminBrowser browser, long postId) {
        MockHttpServletResponse response = browser.get(PUBLIC + "/form-token?type=" + TYPE + "&id=" + postId);
        assertThat(response.getStatus()).as("작성 표의 상태 코드")
                .isEqualTo(200);
        return browser.json(response)
                .get("token")
                .asString();
    }

    /** 비회원 작성 본문. */
    static String guestBody(long postId, @Nullable Long parentId, String nickname, String body, String token) {
        return "{\"type\":\"" + TYPE + "\",\"id\":" + postId + ",\"parentId\":" + parentId + ",\"nickname\":" + json(
                nickname) + ",\"password\":" + json(PASSWORD) + ",\"body\":" + json(body) + ",\"token\":"
                + json(
                        token)
                + "}";
    }

    /** 비회원이 쓴다(작성 표를 받고 최소 작성 시간을 넘긴 뒤). 응답을 돌려준다. */
    static MockHttpServletResponse writeAsGuest(AdminBrowser browser, long postId, @Nullable Long parentId,
            String body) {
        String token = formToken(browser, postId);
        return browser.postJson(PUBLIC, guestBody(postId, parentId, "손님", body, token));
    }

    /** 이메일(수집·이용에 동의)을 더한 비회원 작성 본문. */
    static String withEmail(String guestBody, String email, boolean replyNotice) {
        return guestBody.substring(0, guestBody.length() - 1) + ",\"email\":" + json(email)
                + ",\"emailConsent\":true,\"replyNotice\":" + replyNotice + "}";
    }

    /** 이메일 인증 코드를 요청한다. */
    static MockHttpServletResponse requestEmailCode(AdminBrowser browser, String guestBody, boolean resend) {
        return browser.postJson(PUBLIC + "/email-code", "{\"comment\":" + guestBody + ",\"resend\":" + resend + "}");
    }

    /** 인증 코드를 확인한다. */
    static MockHttpServletResponse verifyEmailCode(AdminBrowser browser, String code) {
        return browser.postJson(PUBLIC + "/email-code/verify", "{\"code\":" + json(code) + "}");
    }

    /** 이메일이 든 본문을 화면과 같은 순서로 등록한다: 코드를 요청하고, 새로 받았으면 메일의 코드를 확인한 뒤 쓴다. 등록의 응답을 돌려준다. */
    static MockHttpServletResponse writeVerified(AdminBrowser browser, CapturedMails mails, String guestBody) {
        MockHttpServletResponse requested = requestEmailCode(browser, guestBody, false);
        assertThat(requested.getStatus()).as("인증 코드 요청의 상태 코드")
                .isEqualTo(200);
        if (!browser.json(requested)
                .get("verified")
                .asBoolean()) {
            String email = JSON.readTree(guestBody)
                    .get("email")
                    .asString()
                    .toLowerCase(Locale.ROOT);
            assertThat(verifyEmailCode(browser, mails.codeOf(mails.lastTo(email))).getStatus()).as("인증 코드 확인의 상태 코드")
                    .isEqualTo(204);
        }
        return browser.postJson(PUBLIC, guestBody);
    }

    /** 비회원이 이메일을 인증하고 쓴다(수집·이용에 동의). 등록의 응답을 돌려준다. */
    static MockHttpServletResponse writeAsGuest(AdminBrowser browser, CapturedMails mails, long postId,
            @Nullable Long parentId, String body, String email, boolean replyNotice) {
        return writeVerified(browser, mails, withEmail(guestBody(postId, parentId, "손님", body, formToken(browser,
                postId)), email, replyNotice));
    }

    /** 메일의 링크에서 그 화면의 {@code #} 뒤 값. 로그 누출 검사에 알린다. */
    static String linkToken(MailMessage mail, String page) {
        Matcher matcher = Pattern.compile(Pattern.quote(page) + "#([A-Za-z0-9_.-]+)")
                .matcher(mail.text());
        assertThat(matcher.find()).as("메일의 링크 " + page)
                .isTrue();
        String token = matcher.group(1);
        LogLeakMarkers.register(token);
        return token;
    }

    /** 메일의 링크 화면이 부르는 API({@code notice-off}, {@code email-remove}). 상태 코드를 돌려준다. */
    static int useLink(AdminBrowser browser, String action, String token) {
        return browser.postJson(PUBLIC + "/" + action, "{\"token\":" + json(token) + "}")
                .getStatus();
    }

    /** 응답의 댓글 id. */
    static long idOf(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .get("id")
                .asLong();
    }

    /** 댓글의 열 하나. */
    static @Nullable String column(long commentId, String column) {
        return superuser().sql("SELECT " + column + "::text FROM kasl.comment WHERE id = :id")
                .param("id", commentId)
                .query((result, rowNumber) -> result.getString(1))
                .optional()
                .orElse(null);
    }

    /** 공개 목록. */
    static JsonNode list(AdminBrowser browser, long postId) {
        MockHttpServletResponse response = browser.get(PUBLIC + "?type=" + TYPE + "&id=" + postId);
        assertThat(response.getStatus()).as("공개 목록의 상태 코드")
                .isEqualTo(200);
        return browser.json(response);
    }

    /** 감사 로그의 작업 종류(쌓인 순서). */
    static List<String> auditActions() {
        return superuser().sql("SELECT action FROM kasl_audit.audit_log ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 테스트용 회원 이메일. 아이디 부분을 로그 누출 검사에 알린다. */
    static String email(String name) {
        String local = "comment-" + name + "-0199";
        LogLeakMarkers.register(local, MEMBER_PASSWORD, PASSWORD);
        return local + "@example.org";
    }

    /** 가입·확인·로그인까지 마친 회원의 브라우저. 처리방침이 시행 중이 아니면 먼저 시행한다. */
    static AdminBrowser activeMember(AdminTestClient admins, CapturedMails mails, String email, String nickname) {
        admins.enforceRequiredDocuments();
        AdminBrowser browser = admins.newBrowser();
        MockHttpServletResponse code = browser.postJson("/api/member/auth/signup/code", "{\"email\":" + json(email)
                + "}");
        assertThat(code.getStatus()).isEqualTo(204);
        String value = mails.codeOf(mails.lastTo(email));
        assertThat(browser.postJson("/api/member/auth/signup/code/verify", "{\"code\":" + json(value) + "}")
                .getStatus()).isEqualTo(200);
        assertThat(browser.postJson("/api/member/auth/signup", "{\"password\":" + json(MEMBER_PASSWORD)
                + ",\"nickname\":" + json(nickname) + ",\"ageOver14\":true,\"termsVersion\":1}")
                .getStatus()).isEqualTo(200);
        assertThat(browser.postJson("/api/member/auth/login", "{\"email\":" + json(email) + ",\"password\":" + json(
                MEMBER_PASSWORD) + "}")
                .getStatus()).isEqualTo(200);
        return browser;
    }

    /**
     * 최고관리자의 대시보드가 이용약관에 관해 알리는 것(화면이 부르는 API의 응답): 사이트 공개 준비의 약관 단계마다 "이름 상태 이유의 첫 문장", 그리고 점검 알림에 남은 약관 알림의 글.
     */
    static List<String> termsNotices(AdminTestClient admins) {
        AdminBrowser browser = admins.loginAsSuperAdmin();
        MockHttpServletResponse checklist = browser.get("/api/admin/dashboard/launch-checklist");
        MockHttpServletResponse alerts = browser.get("/api/admin/dashboard/review-alerts");
        assertThat(List.of(checklist.getStatus(), alerts.getStatus())).as("공개 준비와 점검 알림의 상태 코드")
                .containsExactly(200, 200);
        return Stream.concat(browser.json(checklist)
                .get("steps")
                .valueStream()
                .filter(step -> step.get("code")
                        .asString()
                        .startsWith("terms-"))
                .map(step -> step.get("code")
                        .asString() + " "
                        + step.get("state")
                                .asString()
                        + " " + step.get("reason")
                                .asString()
                                .replaceFirst("(?<=다\\.) .*", "")),
                browser.json(alerts)
                        .valueStream()
                        .filter(alert -> alert.get("kind")
                                .asString()
                                .equals("terms-missing"))
                        .map(alert -> alert.toString()))
                .toList();
    }

    static long memberId(String email) {
        return superuser().sql("SELECT id FROM kasl.member WHERE email = :email")
                .param("email", email)
                .query(Long.class)
                .single();
    }

    /** 사이트 이름을 정하지 않은 상태로 되돌린다. 한 번 정하면 비울 수 없는 설정이라 테이블에서 지운다. */
    static void clearSiteName(Settings settings) {
        superuser().sql("DELETE FROM kasl.setting WHERE key = :key")
                .param("key", SiteSettings.SITE_NAME.name())
                .update();
        settings.invalidate();
    }
}
