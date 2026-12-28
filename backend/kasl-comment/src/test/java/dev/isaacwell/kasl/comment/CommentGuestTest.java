package dev.isaacwell.kasl.comment;

import static dev.isaacwell.kasl.comment.CommentFixtures.PASSWORD;
import static dev.isaacwell.kasl.comment.CommentFixtures.PUBLIC;
import static dev.isaacwell.kasl.comment.CommentFixtures.TYPE;
import static dev.isaacwell.kasl.comment.CommentFixtures.column;
import static dev.isaacwell.kasl.comment.CommentFixtures.formToken;
import static dev.isaacwell.kasl.comment.CommentFixtures.guestBody;
import static dev.isaacwell.kasl.comment.CommentFixtures.idOf;
import static dev.isaacwell.kasl.comment.CommentFixtures.json;
import static dev.isaacwell.kasl.comment.CommentFixtures.openPost;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeAsGuest;
import static dev.isaacwell.kasl.comment.CommentFixtures.writeVerified;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.internal.CommentKeys;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 비회원 댓글: 작성과 검토 방식, 비밀번호(암호화한 Argon2 해시, 5회 잠금, IP 한도), 수정·삭제, 삭제 확인 링크, 봇 함정·작성 표·금지어·링크 수·개인정보 패턴·막은 방문자·닉네임 예약어.
 * 메일은 실제로 보내지 않는다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class CommentGuestTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private ServerKeys serverKeys;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        CommentFixtures.cleanUp(mails, admins);
    }

    private AdminBrowser guest(String ip) {
        return admins.newBrowser()
                .remoteAddress(ip);
    }

    private static String status(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .get("status")
                .asString();
    }

    @Nested
    @DisplayName("createGuest 테스트")
    class CreateGuestTest {

        @Test
        @DisplayName("승인 뒤 방식이면 비회원 댓글은 승인 대기로 받고 공개 목록에 보이지 않는다")
        void createGuest_approvalReview_isPendingAndHidden() {
            // Given
            long postId = openPost("BOTH", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.10");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "좋은 글 감사합니다.");

            // Then
            JsonNode list = CommentFixtures.list(browser, postId);
            assertThat(response.getStatus() + " " + status(browser, response) + " " + list.get("total")
                    .asInt() + " "
                    + list.get("items")
                            .size())
                    .isEqualTo("201 PENDING 0 0");
        }

        @Test
        @DisplayName("바로 공개 방식이면 공개되고 응답에 댓글의 모양이 실린다(IP 해시·회원 id는 없다)")
        void createGuest_immediateReview_isPublishedWithView() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.11");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "바로 보이는 댓글");

            // Then
            JsonNode comment = browser.json(response)
                    .get("comment");
            assertThat(comment.get("author")
                    .toString() + " "
                    + comment.get("state")
                            .asString())
                    .isEqualTo("{\"kind\":\"GUEST\",\"name\":\"손님\"} PUBLISHED");
            assertThat(response.getContentAsString()).doesNotContain("ipHash", "memberId", "password");
        }

        @Test
        @DisplayName("비밀번호는 Argon2id 해시를 암호화해 둔다")
        void createGuest_password_isStoredAsSealedArgon2() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.12");

            // When
            long id = idOf(browser, writeAsGuest(browser, postId, null, "해시 확인"));

            // Then
            assertThat(column(id, "password_hash")).startsWith("k2.")
                    .doesNotContain(PASSWORD, "argon2id");
            assertThat(CommentKeys.passwordSealer(serverKeys).open(CommentKeys.passwordContext(id),
                    String.valueOf(column(id, "password_hash")))).hasValueSatisfying(
                            hash -> assertThat(hash)
                                    .startsWith("$argon2id$"));
        }

        @Test
        @DisplayName("봇 함정 칸에 값이 있으면 201(승인 대기)로 답하고 저장하지 않는다")
        void createGuest_honeypot_answersPendingWithoutSaving() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.13");
            String token = formToken(browser, postId);
            String body = guestBody(postId, null, "봇", "광고", token).replace("}",
                    ",\"website\":\"http://spam.example\"}");

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC, body);

            // Then
            Integer saved = CommentFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.comment")
                    .query(Integer.class)
                    .single();
            assertThat(response.getStatus() + " " + status(browser, response) + " " + saved).isEqualTo("201 PENDING 0");
        }

        @Test
        @DisplayName("작성 표가 없거나 위조되면 400(token)이다")
        void createGuest_forgedToken_isRejected() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.14");

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC, guestBody(postId, null, "손님", "본문",
                    "1700000000000.forged"));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString()).startsWith("400")
                    .contains("\"token\"");
        }

        @Test
        @DisplayName("금지어는 전각·띄어쓰기·폭 없는 글자로 바꿔 써도 걸려 승인 대기로 간다(어느 낱말인지 남는다)")
        void createGuest_disguisedBannedWord_isPending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            CommentFixtures.superuser()
                    .sql("INSERT INTO kasl.comment_banned_word (word, created_at) VALUES ('도박사이트', now())")
                    .update();
            AdminBrowser browser = guest("203.0.113.15");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "여기 도\u200B박 사 이 트 ＠ 있어요");

            // Then
            long id = idOf(browser, response);
            assertThat(status(browser, response) + " " + column(id, "flag_reasons") + " " + column(id, "flag_word"))
                    .isEqualTo("PENDING {banned-word} 도박사이트");
        }

        @Test
        @DisplayName("링크가 셋이면(상한 2) 승인 대기로 간다")
        void createGuest_tooManyLinks_isPending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.16");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null,
                    "https://a.example https://b.example https://c.example");

            // Then
            assertThat(status(browser, response) + " " + column(idOf(browser, response), "flag_reasons")).isEqualTo(
                    "PENDING {links}");
        }

        @Test
        @DisplayName("개인정보로 보이는 글은 먼저 422로 알리고, 그대로 보내면 승인 대기로 받는다")
        void createGuest_personalData_warnsThenPending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.17");
            String token = formToken(browser, postId);
            String body = guestBody(postId, null, "손님", "연락은 010-0000-0000으로", token);

            // When
            MockHttpServletResponse warned = browser.postJson(PUBLIC, body);
            MockHttpServletResponse confirmed = browser.postJson(PUBLIC, body.replace("}",
                    ",\"personalDataConfirmed\":true}"));

            // Then
            assertThat(warned.getStatus() + " " + browser.json(warned)
                    .get("kinds") + " " + status(browser, confirmed) + " "
                    + column(idOf(browser, confirmed),
                            "flag_reasons"))
                    .isEqualTo("422 [\"PHONE\"] PENDING {personal-data}");
        }

        @Test
        @DisplayName("관리자·운영자·admin을 정규화해 담은 닉네임은 400이다")
        void createGuest_reservedNickname_isRejected() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.18");
            String token = formToken(browser, postId);

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC, guestBody(postId, null, "운 영 자_1", "본문",
                    token));

            // Then
            assertThat(response.getStatus() + " " + response.getContentAsString()).startsWith("400")
                    .contains("\"nickname\"");
        }

        @Test
        @DisplayName("관리자가 저장한 사이트 이름은 어느 언어의 것이든 닉네임으로 쓸 수 없고, 이름을 바꾸면 다음 검사부터 새 이름을 본다")
        void createGuest_siteNameAsNickname_isRejected() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.28");
            settings.set(SiteSettings.SITE_NAME, "ko", "사랑", SettingChange.withoutReason());
            settings.set(SiteSettings.SITE_NAME, "en", "Love House", SettingChange.withoutReason());
            List<Integer> statuses = new ArrayList<>();

            // When
            for (String nickname : List.of("사 랑", "love-house", "사랑해")) {
                statuses.add(browser.postJson(PUBLIC, guestBody(postId, null, nickname, "본문", formToken(browser,
                        postId)))
                        .getStatus());
            }
            CommentFixtures.clearSiteName(settings);
            statuses.add(browser.postJson(PUBLIC, guestBody(postId, null, "사랑", "본문", formToken(browser, postId)))
                    .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 400, 201, 201);
        }

        @Test
        @DisplayName("닉네임이 막히면 걸린 낱말을 오류로 알리고, 그 낱말이 다른 영문 낱말의 일부이면 받는다")
        void createGuest_latinReservedWord_namesWordAndIgnoresPartOfAnotherWord() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.29");

            // When
            MockHttpServletResponse refused = browser.postJson(PUBLIC, guestBody(postId, null, "admin2", "본문",
                    formToken(browser, postId)));
            MockHttpServletResponse accepted = browser.postJson(PUBLIC, guestBody(postId, null, "badminton", "본문",
                    formToken(browser, postId)));

            // Then
            assertThat(browser.json(refused)
                    .path("errors")
                    .path(0)
                    .path("message")
                    .asString()).startsWith("닉네임에 사용할 수 없는 말이 들어 있습니다: admin.");
            assertThat(List.of(refused.getStatus(), accepted.getStatus())).containsExactly(400, 201);
        }

        @Test
        @DisplayName("회원만 받는 글에 비회원이 쓰면 403 comment-audience다")
        void createGuest_membersOnly_isForbidden() {
            // Given
            long postId = openPost("MEMBERS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.19");

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "본문");

            // Then
            assertThat(response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("403 comment-audience");
        }

        @Test
        @DisplayName("통지용 이메일은 동의와 함께만 받고 암호화해 둔다")
        void createGuest_email_isSealedWithConsent() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.20");
            String token = formToken(browser, postId);
            String email = "guest-sealed-0199@example.org";
            LogLeakMarkers.register("guest-sealed-0199");
            String base = guestBody(postId, null, "손님", "이메일 남김", token);

            // When
            MockHttpServletResponse withoutConsent = browser.postJson(PUBLIC, base.replace("}", ",\"email\":" + json(
                    email) + "}"));
            MockHttpServletResponse withConsent = writeVerified(browser, mails, base.replace("}", ",\"email\":" + json(
                    email) + ",\"emailConsent\":true}"));

            // Then
            String sealed = column(idOf(browser, withConsent), "guest_email");
            assertThat(withoutConsent.getStatus() + " " + withConsent.getStatus()).isEqualTo("400 201");
            assertThat(sealed).startsWith("k2.")
                    .doesNotContain("example.org");
        }

        @Test
        @DisplayName("코어의 주소 검사를 통과하지 못하는 통지용 이메일(주소 리터럴)은 400이다")
        void createGuest_addressLiteralEmail_isInvalid() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.22");
            String token = formToken(browser, postId);
            String base = guestBody(postId, null, "손님", "이메일 남김", token);

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC, base.replace("}",
                    ",\"email\":\"victim@[127.0.0.1]\",\"emailConsent\":true}"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("막은 방문자의 비회원 댓글은 201(승인 대기)로 받고 큐에 막은 방문자로 쌓인다")
        void createGuest_blockedVisitor_isPending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.21");
            long first = idOf(browser, writeAsGuest(browser, postId, null, "첫 댓글"));
            CommentFixtures.superuser()
                    .sql("""
                            INSERT INTO kasl.comment_block (ip_hash, until, created_at)
                            SELECT ip_hash, now() + interval '7 days', now() FROM kasl.comment WHERE id = :id
                            """)
                    .param("id", first)
                    .update();

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "막힌 뒤 댓글");

            // Then
            assertThat(status(browser, response) + " " + column(idOf(browser, response), "flag_reasons")).isEqualTo(
                    "PENDING {blocked-visitor}");
        }

        @Test
        @DisplayName("한 방문자가 10분에 다섯 건을 넘겨 쓰면 429다")
        void createGuest_overRateLimit_isTooManyRequests() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.22");
            for (int index = 0; index < 5; index++) {
                writeAsGuest(browser, postId, null, "도배 " + index);
            }

            // When
            MockHttpServletResponse response = writeAsGuest(browser, postId, null, "여섯째");

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }
    }

    @Nested
    @DisplayName("editGuest 테스트")
    class EditGuestTest {

        @Test
        @DisplayName("승인 대기인 비회원 댓글도 작성할 때 정한 비밀번호로 고치고, 고쳐도 승인 대기 그대로다")
        void editGuest_pending_editsAndStaysPending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.28");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "확인을 기다리는 글"));

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"고친 대기 글\",\"version\":" + column(id, "body_version") + "}");

            // Then
            assertThat(response.getStatus() + " " + status(browser, response) + " " + column(id, "body") + " "
                    + column(id, "status")).isEqualTo("200 PENDING 고친 대기 글 PENDING");
        }

        @Test
        @DisplayName("비회원도 목록이 준 버전으로 고치고, 그 뒤 그 전에 읽은 버전으로 고치면 409이고 먼저 저장한 내용이 남는다")
        void editGuest_staleVersion_isConflictAndKeepsFirstSave() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.31");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "처음 글"));
            String version = CommentFixtures.list(browser, postId)
                    .get("items")
                    .get(0)
                    .get("version")
                    .toString();
            String request = "{\"password\":" + json(PASSWORD) + ",\"version\":" + version + ",\"body\":";
            int first = browser.postJson(PUBLIC + "/" + id + "/edit", request + "\"첫 탭\"}")
                    .getStatus();

            // When
            int second = browser.postJson(PUBLIC + "/" + id + "/edit", request + "\"둘째 탭\"}")
                    .getStatus();

            // Then
            assertThat(first + " " + second + " " + column(id, "body")).isEqualTo("200 409 첫 탭");
        }

        @Test
        @DisplayName("승인하고 숨겼다가 되돌린 댓글도 공개 목록의 버전은 그대로이고, 그 버전으로 고칠 수 있다. 고치면 하나 오른다")
        void list_guestVersion_changesOnlyByAuthorEdit() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.33");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "처음 글"));
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE",
                    "board:VIEW", "comment-settings:VIEW", "comment-settings:UPDATE");
            for (String action : List.of("{\"action\":\"APPROVE\"}", "{\"action\":\"HIDE\",\"reason\":\"SPAM\"}",
                    "{\"action\":\"UNHIDE\"}")) {
                assertThat(moderator.postJson(CommentFixtures.ADMIN + "/" + id + "/actions", action)
                        .getStatus()).as(action)
                        .isEqualTo(200);
            }

            // When
            String shown = CommentFixtures.list(browser, postId)
                    .get("items")
                    .get(0)
                    .get("version")
                    .toString();
            MockHttpServletResponse edited = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"고친 글\",\"version\":" + shown + "}");

            // Then
            assertThat(shown + " " + edited.getStatus() + " " + browser.json(edited)
                    .get("version")).isEqualTo("0 200 1");
        }

        @Test
        @DisplayName("승인 뒤 방식의 공개 댓글을 같은 비밀번호로 고치면 다시 승인 대기로 간다")
        void editGuest_approvalReviewPublished_returnsToPending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.30");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "처음 글"));
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET status = 'PUBLISHED', flag_reasons = NULL WHERE id = :id")
                    .param("id", id)
                    .update();

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"고친 글\",\"version\":" + column(id, "body_version") + "}");

            // Then
            assertThat(response.getStatus() + " " + status(browser, response) + " " + column(id, "body")).isEqualTo(
                    "200 PENDING 고친 글");
        }

        @Test
        @DisplayName("틀린 비밀번호를 다섯 번 넣으면 잠기고(429), 30분이 지나면 맞는 비밀번호로 고칠 수 있다")
        void editGuest_fiveWrongPasswords_locksForThirtyMinutes() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.31");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "잠금 시험"));
            String wrong = "{\"password\":\"wrong-pass\",\"body\":\"고침\"}";
            StringBuilder statuses = new StringBuilder();
            for (int index = 0; index < 5; index++) {
                statuses.append(browser.postJson(PUBLIC + "/" + id + "/edit", wrong)
                        .getStatus())
                        .append(' ');
            }
            int lockedRight = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(PASSWORD)
                    + ",\"body\":\"고침\",\"version\":" + column(id, "body_version") + "}")
                    .getStatus();
            clock.advance(Duration.ofMinutes(31));

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"풀린 뒤 고침\",\"version\":" + column(id, "body_version") + "}");

            // Then
            assertThat(statuses + "/" + lockedRight + "/" + response.getStatus()).isEqualTo(
                    "403 403 403 403 429 /429/200");
        }

        @Test
        @DisplayName("한 방문자가 비밀번호를 10분에 스무 번 넘게 넣으면 해시를 계산하기 전에 429다")
        void editGuest_overPasswordLimit_isTooManyRequests() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.32");
            AdminBrowser guesser = guest("203.0.113.33");
            List<Long> targets = new ArrayList<>();
            for (int index = 0; index < 5; index++) {
                targets.add(idOf(writer, writeAsGuest(writer, postId, null, "글 " + index)));
            }
            // 댓글마다 네 번씩(잠그지 않을 만큼) 모두 스무 번
            for (Long target : targets) {
                for (int index = 0; index < 4; index++) {
                    guesser.postJson(PUBLIC + "/" + target + "/delete", "{\"password\":\"guess-" + index + "\"}");
                }
            }

            // When
            int last = guesser.postJson(PUBLIC + "/" + targets.getFirst() + "/delete", "{\"password\":\"guess-x\"}")
                    .getStatus();

            // Then
            assertThat(last).isEqualTo(429);
        }
    }

    @Nested
    @DisplayName("deleteGuest 테스트")
    class DeleteGuestTest {

        @Test
        @DisplayName("승인 대기인 비회원 댓글도 작성할 때 정한 비밀번호로 지운다")
        void deleteGuest_pending_deletes() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.29");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "지울 대기 글"));

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":"
                    + json(PASSWORD) + "}");

            // Then
            assertThat(response.getStatus() + " " + column(id, "status")).isEqualTo("204 DELETED");
        }

        @Test
        @DisplayName("답글이 있는 댓글을 지우면 자리만 남고 그 자리에서 내용·닉네임·해시가 비워진다")
        void deleteGuest_withReplies_leavesPlaceholderAndClearsData() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.40");
            long root = idOf(browser, writeAsGuest(browser, postId, null, "원 댓글"));
            writeAsGuest(guest("203.0.113.41"), postId, root, "답글");

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/" + root + "/delete", "{\"password\":"
                    + json(PASSWORD) + "}");

            // Then
            JsonNode item = CommentFixtures.list(browser, postId)
                    .get("items")
                    .get(0);
            String cleared = CommentFixtures.superuser()
                    .sql("""
                            SELECT concat_ws('/', status, coalesce(body, '-'), coalesce(nickname, '-'),
                                             coalesce(password_hash, '-'), coalesce(ip_hash, '-'))
                              FROM kasl.comment WHERE id = :id
                            """)
                    .param("id", root)
                    .query(String.class)
                    .single();
            assertThat(response.getStatus() + " " + item.get("state")
                    .asString() + " "
                    + item.get("body")
                            .isNull()
                    + " " + item.get("replies")
                            .size()
                    + " " + cleared).isEqualTo("204 DELETED true 1 DELETED/-/-/-/-");
        }

        @Test
        @DisplayName("답글이 없는 댓글을 지우면 공개 목록에서 빠진다")
        void deleteGuest_withoutReplies_disappears() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.42");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "지울 댓글"));

            // When
            browser.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":" + json(PASSWORD) + "}");

            // Then
            JsonNode list = CommentFixtures.list(browser, postId);
            assertThat(list.get("items")
                    .size() + " "
                    + list.get("total")
                            .asInt())
                    .isEqualTo("0 0");
        }

        @Test
        @DisplayName("통지용 이메일로 받은 삭제 확인 링크로 지운다. 다른 주소면 메일을 보내지 않고 응답은 같다")
        void requestDeleteLink_matchingEmail_sendsLinkThatDeletes() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.43");
            String email = "guest-link-0199@example.org";
            LogLeakMarkers.register("guest-link-0199");
            String token = formToken(browser, postId);
            long id = idOf(browser, writeVerified(browser, mails, guestBody(postId, null, "손님", "링크로 지울 글", token)
                    .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}")));
            mails.clear();
            int wrong = browser.postJson(PUBLIC + "/" + id + "/delete-link",
                    "{\"email\":\"someone-else-0199@example.org\"}")
                    .getStatus();
            int sentBefore = mails.to(email)
                    .size();
            int right = browser.postJson(PUBLIC + "/" + id + "/delete-link", "{\"email\":" + json(email) + "}")
                    .getStatus();
            String link = mails.tokenOf(mails.lastTo(email));
            LogLeakMarkers.register(link);

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/delete-by-link", "{\"token\":" + json(link)
                    + "}");

            // Then
            assertThat(wrong + " " + sentBefore + " " + right + " " + response.getStatus() + " " + column(id,
                    "status")).isEqualTo("204 0 204 204 DELETED");
        }

        @Test
        @DisplayName("같은 댓글·주소로 IP를 바꿔 요청해도 한 시간에 세 통만 보내고 넷째부터는 같은 204로 답하며, 한 시간이 지나면 다시 보낸다")
        void requestDeleteLink_overHourlyLimit_answersSameWithoutMail() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            String email = "guest-limit-0199@example.org";
            LogLeakMarkers.register("guest-limit-0199");
            AdminBrowser writer = guest("203.0.113.60");
            long id = idOf(writer, writeVerified(writer, mails, guestBody(postId, null, "손님", "한도 시험", formToken(
                    writer, postId))
                    .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}")));
            mails.clear();
            StringBuilder statuses = new StringBuilder();
            for (int index = 0; index < 4; index++) {
                statuses.append(guest("203.0.113." + (61 + index)).postJson(PUBLIC + "/" + id + "/delete-link",
                        "{\"email\":" + json(email) + "}")
                        .getStatus())
                        .append(' ');
            }
            int withinHour = mails.to(email)
                    .size();
            clock.advance(Duration.ofMinutes(61));

            // When
            int later = guest("203.0.113.65").postJson(PUBLIC + "/" + id + "/delete-link", "{\"email\":" + json(
                    email) + "}")
                    .getStatus();

            // Then
            assertThat(statuses + "/" + withinHour + "/" + later + " " + mails.to(email)
                    .size()).isEqualTo("204 204 204 204 /3/204 4");
        }

        @Test
        @DisplayName("틀린 주소로 한 요청도 댓글별 한도에 들어가 한 시간에 세 번을 넘기면 맞는 주소로도 보내지 않는다")
        void requestDeleteLink_wrongAddresses_countForComment() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            String email = "guest-perpost-0199@example.org";
            LogLeakMarkers.register("guest-perpost-0199");
            AdminBrowser writer = guest("203.0.113.66");
            long id = idOf(writer, writeVerified(writer, mails, guestBody(postId, null, "손님", "댓글 한도", formToken(
                    writer, postId))
                    .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}")));
            mails.clear();
            for (int index = 0; index < 3; index++) {
                guest("203.0.113." + (67 + index)).postJson(PUBLIC + "/" + id + "/delete-link",
                        "{\"email\":\"other-" + index + "-0199@example.org\"}");
            }

            // When
            int status = guest("203.0.113.70").postJson(PUBLIC + "/" + id + "/delete-link", "{\"email\":" + json(
                    email) + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + mails.to(email)
                    .size()).isEqualTo("204 0");
        }

        @Test
        @DisplayName("한 주소로 여러 댓글의 링크를 요청해도 그 주소로는 한 시간에 세 통만 간다")
        void requestDeleteLink_sameAddressManyComments_isLimitedPerAddress() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            String email = "guest-peraddr-0199@example.org";
            LogLeakMarkers.register("guest-peraddr-0199");
            AdminBrowser writer = guest("203.0.113.71");
            List<Long> ids = new ArrayList<>();
            for (int index = 0; index < 4; index++) {
                ids.add(idOf(writer, writeVerified(writer, mails, guestBody(postId, null, "손님", "주소 한도 " + index,
                        formToken(writer, postId))
                        .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}"))));
            }

            mails.clear();

            // When
            for (int index = 0; index < ids.size(); index++) {
                guest("203.0.113." + (72 + index)).postJson(PUBLIC + "/" + ids.get(index) + "/delete-link",
                        "{\"email\":" + json(email) + "}");
            }

            // Then
            assertThat(mails.to(email)
                    .size()).isEqualTo(3);
        }

        @Test
        @DisplayName("삭제 확인 링크는 24시간이 지나면 쓸 수 없다")
        void deleteByLink_expired_isRejected() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.44");
            String email = "guest-expire-0199@example.org";
            LogLeakMarkers.register("guest-expire-0199");
            String token = formToken(browser, postId);
            long id = idOf(browser, writeVerified(browser, mails, guestBody(postId, null, "손님", "기한 시험", token)
                    .replace("}", ",\"email\":" + json(email) + ",\"emailConsent\":true}")));
            browser.postJson(PUBLIC + "/" + id + "/delete-link", "{\"email\":" + json(email) + "}");
            String link = mails.tokenOf(mails.lastTo(email));
            LogLeakMarkers.register(link);
            clock.advance(Duration.ofHours(25));

            // When
            MockHttpServletResponse response = browser.postJson(PUBLIC + "/delete-by-link", "{\"token\":" + json(link)
                    + "}");

            // Then
            assertThat(response.getStatus() + " " + column(id, "status")).isEqualTo("400 PUBLISHED");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("공개 목록은 30초 공개 캐시이고 작성 표는 저장하지 않는다")
        void list_cacheHeaders_arePublicShortAndNoStoreForToken() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.50");

            // When
            MockHttpServletResponse list = browser.get(PUBLIC + "?type=" + TYPE + "&id=" + postId);
            MockHttpServletResponse token = browser.get(PUBLIC + "/form-token?type=" + TYPE + "&id=" + postId);

            // Then
            assertThat(list.getHeader("Cache-Control") + " / " + token.getHeader("Cache-Control")).isEqualTo(
                    "max-age=30, public / no-store");
        }

        @Test
        @DisplayName("답글이 있는 공개 원 댓글을 고쳐 승인 대기가 되면 공개 목록에는 자리만 남고(본문·이름 없음) 답글은 그대로 보인다")
        void list_pendingRootWithReplies_showsPlaceholderOnly() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.51");
            long root = idOf(writer, writeAsGuest(writer, postId, null, "처음 원 댓글"));
            writeAsGuest(guest("203.0.113.52"), postId, root, "답글");
            MockHttpServletResponse edited = writer.postJson(PUBLIC + "/" + root + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"검토안된글 https://a.example https://b.example https://c.example\",\"version\":"
                    + column(root, "body_version") + "}");

            // When
            JsonNode item = CommentFixtures.list(guest("203.0.113.53"), postId)
                    .get("items")
                    .get(0);

            // Then
            assertThat(status(writer, edited) + " " + item.get("state")
                    .asString() + " "
                    + item.get("body")
                            .isNull()
                    + " " + item.get("author")
                            .get("name")
                            .isNull()
                    + " " + item.get("replies")
                            .size())
                    .isEqualTo("PENDING PENDING true true 1");
        }

        @Test
        @DisplayName("승인 대기로 돌아간 원 댓글을 관리자가 승인하면 고친 본문이 공개 목록에 다시 보인다")
        void list_pendingRootApproved_showsEditedBody() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser writer = guest("203.0.113.54");
            long root = idOf(writer, writeAsGuest(writer, postId, null, "처음 원 댓글"));
            writeAsGuest(guest("203.0.113.55"), postId, root, "답글");
            writer.postJson(PUBLIC + "/" + root + "/edit", "{\"password\":" + json(PASSWORD)
                    + ",\"body\":\"고친 글 https://a.example https://b.example https://c.example\",\"version\":"
                    + column(root, "body_version") + "}");
            AdminBrowser admin = admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW");

            // When
            int approved = admin.postJson(CommentFixtures.ADMIN + "/" + root + "/actions",
                    "{\"action\":\"APPROVE\",\"version\":" + column(root, "version") + "}")
                    .getStatus();

            // Then
            JsonNode item = CommentFixtures.list(guest("203.0.113.56"), postId)
                    .get("items")
                    .get(0);
            assertThat(approved + " " + item.get("state")
                    .asString() + " "
                    + item.get("body")
                            .asString())
                    .isEqualTo(
                            "200 PUBLISHED 고친 글 https://a.example https://b.example https://c.example");
        }
    }

    /** 응답에 온, 상태를 확인하는 값. */
    private static String stateToken(AdminBrowser browser, MockHttpServletResponse response) {
        return browser.json(response)
                .get("stateToken")
                .asString();
    }

    private static MockHttpServletResponse askState(AdminBrowser browser, long id, String token) {
        return browser.postJson(PUBLIC + "/guest-states", "{\"comments\":[{\"id\":" + id + ",\"token\":" + json(token)
                + "}]}");
    }

    private static String stateOf(AdminBrowser browser, long id, String token) {
        return browser.json(askState(browser, id, token))
                .get("items")
                .get(0)
                .get("state")
                .asString();
    }

    @Nested
    @DisplayName("guestStates 테스트")
    class GuestStatesTest {

        @Test
        @DisplayName("승인 대기로 받은 비회원 댓글은 상태를 확인하는 값을 주고, 관리자가 승인·숨김·삭제한 대로 답한다")
        void guestStates_adminActions_followComment() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.61");
            MockHttpServletResponse written = writeAsGuest(browser, postId, null, "확인을 기다리는 글");
            long id = idOf(browser, written);
            String token = stateToken(browser, written);
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE",
                    "board:VIEW");
            List<String> states = new ArrayList<>(List.of(stateOf(browser, id, token)));

            // When
            for (String action : List.of("{\"action\":\"HIDE\",\"reason\":\"SPAM\"}", "{\"action\":\"UNHIDE\"}",
                    "{\"action\":\"DELETE\",\"reason\":\"SPAM\"}")) {
                assertThat(moderator.postJson(CommentFixtures.ADMIN + "/" + id + "/actions", action)
                        .getStatus()).as(action)
                        .isEqualTo(200);
                states.add(stateOf(browser, id, token));
            }

            // Then
            assertThat(states).containsExactly("PENDING", "HIDDEN", "PUBLISHED", "DELETED");
        }

        @Test
        @DisplayName("승인하면 공개, 승인 없이 바로 삭제하면 삭제로 답한다")
        void guestStates_approvedOrDeletedDirectly_areTold() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.67");
            MockHttpServletResponse first = writeAsGuest(browser, postId, null, "승인할 글");
            MockHttpServletResponse second = writeAsGuest(browser, postId, null, "바로 지울 글");
            AdminBrowser moderator = admins.loginWith("comments:VIEW", "comments:UPDATE", "comments:DELETE",
                    "board:VIEW");

            // When
            List<Integer> handled = List.of(moderator.postJson(CommentFixtures.ADMIN + "/" + idOf(browser, first)
                    + "/actions", "{\"action\":\"APPROVE\"}")
                    .getStatus(),
                    moderator.postJson(CommentFixtures.ADMIN + "/" + idOf(browser, second) + "/actions",
                            "{\"action\":\"DELETE\",\"reason\":\"SPAM\"}")
                            .getStatus());

            // Then
            assertThat(handled + " " + stateOf(browser, idOf(browser, first), stateToken(browser, first)) + " "
                    + stateOf(browser, idOf(browser, second), stateToken(browser, second))).isEqualTo(
                            "[200, 200] PUBLISHED DELETED");
        }

        @Test
        @DisplayName("답은 번호와 상태뿐이고 저장하지 않는다(본문·닉네임·숨긴 까닭 없음)")
        void guestStates_response_hasOnlyStateAndIsNoStore() throws Exception {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.62");
            MockHttpServletResponse written = writeAsGuest(browser, postId, null, "확인을 기다리는 글");
            long id = idOf(browser, written);

            // When
            MockHttpServletResponse response = askState(browser, id, stateToken(browser, written));

            // Then
            assertThat(response.getStatus() + " " + response.getHeader("Cache-Control") + " " + response
                    .getContentAsString())
                    .isEqualTo("200 no-store {\"items\":[{\"id\":" + id + ",\"state\":\"PENDING\"}]}");
        }

        @Test
        @DisplayName("틀린 값, 다른 댓글의 값, 기한이 지난 값, 없는 번호는 모두 같은 답이다")
        void guestStates_wrongForeignExpiredOrMissing_areAllUnknown() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.63");
            MockHttpServletResponse first = writeAsGuest(browser, postId, null, "첫 글");
            MockHttpServletResponse second = writeAsGuest(browser, postId, null, "둘째 글");
            long id = idOf(browser, first);
            String token = stateToken(browser, first);

            // When
            List<String> states = new ArrayList<>(List.of(stateOf(browser, id, "틀린 값"), stateOf(browser, id,
                    stateToken(browser, second)), stateOf(browser, 999_999_999L, token)));
            clock.advance(Duration.ofDays(30));
            states.add(stateOf(browser, id, token));

            // Then
            assertThat(states).containsOnly("UNKNOWN")
                    .hasSize(4);
        }

        @Test
        @DisplayName("신고로 가렸거나 보이는 답글이 있어 자리가 남는 숨김은 공개 목록에 자리가 있다고만 답한다")
        void guestStates_placeholderInList_isListed() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.64");
            MockHttpServletResponse blocked = writeAsGuest(browser, postId, null, "신고로 가릴 글");
            MockHttpServletResponse parent = writeAsGuest(browser, postId, null, "답글이 있는 글");
            MockHttpServletResponse reply = writeAsGuest(browser, postId, null, "답글");
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET report_blocked = true WHERE id = :id")
                    .param("id", idOf(browser, blocked))
                    .update();
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET status = 'HIDDEN' WHERE id = :id")
                    .param("id", idOf(browser, parent))
                    .update();
            CommentFixtures.superuser()
                    .sql("UPDATE kasl.comment SET status = 'PUBLISHED', parent_id = :parent, depth = 1 WHERE id = :id")
                    .param("parent", idOf(browser, parent))
                    .param("id", idOf(browser, reply))
                    .update();

            // When
            List<String> states = List.of(stateOf(browser, idOf(browser, blocked), stateToken(browser, blocked)),
                    stateOf(browser, idOf(browser, parent), stateToken(browser, parent)));

            // Then
            assertThat(states).containsExactly("LISTED", "LISTED");
        }

        @Test
        @DisplayName("바로 공개된 댓글과 봇 함정에는 값이 없고, 공개된 댓글을 고쳐 승인 대기가 되면 값을 준다")
        void guestStates_token_isGivenOnlyWhilePending() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "IMMEDIATE");
            AdminBrowser browser = guest("203.0.113.65");
            MockHttpServletResponse published = writeAsGuest(browser, postId, null, "바로 공개");
            long id = idOf(browser, published);
            MockHttpServletResponse trapped = browser.postJson(PUBLIC, guestBody(postId, null, "봇", "광고", formToken(
                    browser, postId)).replace("}", ",\"website\":\"http://spam.example\"}"));

            // When
            MockHttpServletResponse edited = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(
                    PASSWORD) + ",\"body\":\"https://a.example https://b.example https://c.example\",\"version\":0}");

            // Then
            assertThat(browser.json(published)
                    .get("stateToken")
                    .isNull() + " "
                    + browser.json(trapped)
                            .get("stateToken")
                            .isNull()
                    + " " + stateOf(browser, id, stateToken(browser, edited))).isEqualTo("true true PENDING");
        }
    }

    @Nested
    @DisplayName("관리자가 숨긴 비회원 댓글 테스트")
    class HiddenByAdminTest {

        @Test
        @DisplayName("작성할 때 정한 비밀번호로 고치지는 못하고(409) 지울 수는 있다")
        void hiddenComment_password_deletesButDoesNotEdit() {
            // Given
            long postId = openPost("GUESTS", "IMMEDIATE", "APPROVAL");
            AdminBrowser browser = guest("203.0.113.66");
            long id = idOf(browser, writeAsGuest(browser, postId, null, "숨길 글"));
            admins.loginWith("comments:VIEW", "comments:UPDATE", "board:VIEW")
                    .postJson(CommentFixtures.ADMIN + "/" + id + "/actions",
                            "{\"action\":\"HIDE\",\"reason\":\"SPAM\"}");
            String hidden = column(id, "status");

            // When
            int edited = browser.postJson(PUBLIC + "/" + id + "/edit", "{\"password\":" + json(PASSWORD)
                    + ",\"body\":\"고친 글\",\"version\":0}")
                    .getStatus();
            int deleted = browser.postJson(PUBLIC + "/" + id + "/delete", "{\"password\":" + json(PASSWORD) + "}")
                    .getStatus();

            // Then
            assertThat(hidden + " " + edited + " " + deleted + " " + column(id, "status")).isEqualTo(
                    "HIDDEN 409 204 DELETED");
        }
    }
}
