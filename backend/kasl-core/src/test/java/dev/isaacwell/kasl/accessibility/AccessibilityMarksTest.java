package dev.isaacwell.kasl.accessibility;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarkLayoutData;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarks;
import dev.isaacwell.kasl.files.FileVisibility;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestFiles;
import dev.isaacwell.kasl.test.TestImages;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 웹 접근성 인증마크: 최고관리자가 인증기관이 준 마크와 인증 정보를 적고·고치고·지우며 모두 감사 로그에 남는다. 공개 API와 모든 공개 페이지의 첫 HTML은 유효기간 안에만 마크를 낸다. 만료 60일
 * 전부터 점검 알림과 운영 알림 메일로 갱신을 알린다.
 */
// 운영 알림 메일을 받는 주소가 있는 설정. 같은 설정을 쓰는 자동 삭제 보류 테스트와 앱 컨텍스트를 함께 쓴다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {"kasl.i18n.locales=ko,en",
        "kasl.ops-alert.recipients=" + AccessibilityMarksTest.OPS_EMAIL})
class AccessibilityMarksTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

    private static final String BASE = "/api/admin/accessibility-mark";

    private static final String PUBLIC = "/api/public/accessibility-mark";

    /** 테스트의 처음 시각(2026-01-01, 한국 시간)보다 한 달 앞선 인증일과 그 유효기간의 끝. */
    private static final LocalDate CERTIFIED = LocalDate.parse("2025-12-01");

    private static final LocalDate EXPIRES = LocalDate.parse("2026-11-30");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AccessibilityMarks marks;

    @Autowired
    private MutableClock clock;

    @Autowired
    private TestFiles testFiles;

    @Autowired
    private AccessibilityMarkLayoutData layoutData;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private StoredFiles files;

    @Autowired
    private MailOutbox outbox;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        marks.invalidate();
    }

    private String uploadMark(AdminBrowser admin) {
        StoredFile file = testFiles.uploadImage("인증마크.png", TestImages.png(300, 120), "logo", null, admin.admin()
                .id());
        return file.id();
    }

    private static String body(String certifier, LocalDate certifiedOn, LocalDate expiresOn, String scope,
            String fileId, @Nullable Long version) {
        return "{\"certifier\":\"" + certifier + "\",\"certifiedOn\":\"" + certifiedOn + "\",\"expiresOn\":\""
                + expiresOn + "\",\"scope\":\"" + scope + "\",\"imageFileId\":\"" + fileId + "\",\"version\":"
                + version + "}";
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    /** 파일의 지금 공개 상태. 지워졌으면 {@code "DELETED"}. */
    private String fileState(String fileId) {
        return files.find(fileId)
                .map(file -> file.visibility()
                        .name())
                .orElse("DELETED");
    }

    /** 마크를 그림 파일과 함께 API로 적고 그림 파일 id를 돌려준다. */
    private String createWithFile(AdminBrowser admin, LocalDate certifiedOn, LocalDate expiresOn) {
        String fileId = uploadMark(admin);
        assertThat(admin.putJson(BASE, body("한국정보접근성인증평가원", certifiedOn, expiresOn, "https://www.example.or.kr",
                fileId, null))
                .getStatus()).as("마크 적기")
                .isEqualTo(200);
        return fileId;
    }

    /** 마크를 API로 적고 버전을 돌려준다. */
    private long create(AdminBrowser admin, LocalDate certifiedOn, LocalDate expiresOn) {
        MockHttpServletResponse response = admin.putJson(BASE, body("한국정보접근성인증평가원", certifiedOn, expiresOn,
                "https://www.example.or.kr", uploadMark(admin), null));
        assertThat(response.getStatus()).as("마크 적기")
                .isEqualTo(200);
        return admin.json(response)
                .get("version")
                .asLong();
    }

    private JsonNode publicMark() {
        marks.invalidate();
        AdminBrowser visitor = admins.newBrowser();
        return visitor.json(visitor.get(PUBLIC))
                .get("mark");
    }

    private String alertMessage() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            if ("accessibility-mark-expiring".equals(alert.get("kind")
                    .asString())) {
                return alert.get("link")
                        .asString() + " "
                        + alert.get("message")
                                .asString();
            }
        }
        return "";
    }

    private long opsMails() {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .map(MailMessage::subject)
                .filter(subject -> subject.contains("웹 접근성 품질인증 갱신 필요"))
                .count();
    }

    @Nested
    @DisplayName("save 테스트")
    class SaveTest {

        @Test
        @DisplayName("최고관리자가 적으면 정보·상태·대체 텍스트가 나오고 감사 로그에 남는다")
        void put_superAdmin_savesAndAudits() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            create(admin, CERTIFIED, EXPIRES);
            JsonNode mark = admin.json(admin.get(BASE))
                    .get("mark");

            // Then
            assertThat(List.of(mark.get("certifier")
                    .asString(),
                    mark.get("expiresOn")
                            .asString(),
                    mark.get("status")
                            .asString(),
                    mark.get("altText")
                            .asString(),
                    mark.get("image")
                            .get("altState")
                            .asString(),
                    String.valueOf(auditCount("accessibility.mark.create"))))
                    .containsExactly("한국정보접근성인증평가원", "2026-11-30", "SHOWN",
                            "웹 접근성 품질인증 마크 (인증기관 한국정보접근성인증평가원, 유효기간 2026. 11. 30.까지)", "DESCRIBED", "1");
        }

        @Test
        @DisplayName("고칠 때는 버전을 보내야 하고, 지난 버전이면 409, 맞으면 고치고 감사 로그에 남는다")
        void put_existing_requiresVersion() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            long version = create(admin, CERTIFIED, EXPIRES);
            String fileId = uploadMark(admin);

            // When
            int withoutVersion = admin.putJson(BASE, body("다른 기관", CERTIFIED, EXPIRES, "범위", fileId, null))
                    .getStatus();
            int stale = admin.putJson(BASE, body("다른 기관", CERTIFIED, EXPIRES, "범위", fileId, version + 5))
                    .getStatus();
            int updated = admin.putJson(BASE, body("다른 기관", CERTIFIED, EXPIRES, "범위", fileId, version))
                    .getStatus();

            // Then
            assertThat(List.of(withoutVersion, stale, updated, (int) auditCount("accessibility.mark.update")))
                    .containsExactly(409, 409, 200, 1);
        }

        @Test
        @DisplayName("만료일이 인증일보다 앞이거나 인증일부터 1년을 넘으면 만료일 칸의 오류로 거부한다")
        void put_invalidPeriod_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = uploadMark(admin);

            // When
            MockHttpServletResponse reversed = admin.putJson(BASE, body("기관", EXPIRES, CERTIFIED, "범위", fileId,
                    null));
            MockHttpServletResponse tooLong = admin.putJson(BASE, body("기관", CERTIFIED, CERTIFIED.plusYears(1)
                    .plusDays(1), "범위", fileId, null));
            int oneYear = admin.putJson(BASE, body("기관", CERTIFIED, CERTIFIED.plusYears(1), "범위", fileId, null))
                    .getStatus();

            // Then
            assertThat(List.of(reversed.getStatus(), tooLong.getStatus(), oneYear, admin.json(tooLong)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()))
                    .containsExactly(400, 400, 200, "expiresOn");
        }

        @Test
        @DisplayName("인증기관이나 인증 범위가 비었거나 여러 줄이면 그 칸의 오류로 거부한다")
        void put_blankOrMultiline_isRejected() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = uploadMark(admin);

            // When
            MockHttpServletResponse blank = admin.putJson(BASE, body(" ", CERTIFIED, EXPIRES, "범위", fileId, null));
            MockHttpServletResponse multiline = admin.putJson(BASE, body("기관", CERTIFIED, EXPIRES, "첫 줄\\n둘째 줄",
                    fileId, null));

            // Then
            assertThat(List.of(admin.json(blank)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString(),
                    admin.json(multiline)
                            .get("errors")
                            .get(0)
                            .get("field")
                            .asString()))
                    .containsExactly("certifier", "scope");
        }

        @Test
        @DisplayName("새 마크 그림으로 바꾸면 앞의 그림 파일은 지워지고 새 그림이 공개된다")
        void put_newImage_deletesOldFile() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String oldFile = createWithFile(admin, CERTIFIED, EXPIRES);
            long version = admin.json(admin.get(BASE))
                    .get("mark")
                    .get("version")
                    .asLong();
            String newFile = uploadMark(admin);

            // When
            int status = admin.putJson(BASE, body("한국정보접근성인증평가원", CERTIFIED, EXPIRES, "범위", newFile, version))
                    .getStatus();

            // Then
            assertThat(status + " " + fileState(oldFile) + " " + fileState(newFile)).isEqualTo("200 DELETED PUBLIC");
        }

        @Test
        @DisplayName("이미 만료된 인증을 적으면 마크 그림 파일을 처음부터 공개하지 않는다")
        void put_expiredPeriod_keepsFilePrivate() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            String fileId = createWithFile(admin, LocalDate.parse("2024-12-01"), LocalDate.parse("2025-11-30"));

            // Then
            assertThat(fileState(fileId)).isEqualTo(FileVisibility.PRIVATE.name());
        }

        @Test
        @DisplayName("최고관리자가 아니면 적을 수 없다")
        void put_notSuperAdmin_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("popup-zone:VIEW");

            // When
            int status = admin.putJson(BASE, body("기관", CERTIFIED, EXPIRES, "범위", "x", null))
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("notice 테스트")
    class NoticeTest {

        @Test
        @DisplayName("유효기간 안이면 공개 API가 인증기관·유효기간·범위와 그림을 낸다")
        void notice_withinPeriod_isPublic() {
            // Given
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);

            // When
            JsonNode mark = publicMark();

            // Then
            assertThat(List.of(mark.get("certifier")
                    .asString(),
                    mark.get("expiresOn")
                            .asString(),
                    mark.get("scope")
                            .asString(),
                    String.valueOf(mark.get("image")
                            .get("width")
                            .asInt() > 0)))
                    .containsExactly("한국정보접근성인증평가원", "2026-11-30", "https://www.example.or.kr", "true");
        }

        @Test
        @DisplayName("만료일 당일까지 보이고 그다음 날(한국 날짜)부터는 공개 API에서 빠지며 관리자에게는 만료됨으로 보인다")
        void notice_afterExpiry_isHidden() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            create(admin, CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-11-30T14:59:00Z"));
            boolean lastDay = !publicMark().isNull();
            clock.set(Instant.parse("2026-11-30T15:00:00Z"));

            // When
            boolean nextDay = !publicMark().isNull();
            AdminBrowser later = admins.loginAsSuperAdmin();
            String status = later.json(later.get(BASE))
                    .get("mark")
                    .get("status")
                    .asString();

            // Then
            assertThat(lastDay + " " + nextDay + " " + status).isEqualTo("true false EXPIRED");
        }

        @Test
        @DisplayName("인증일 전에는 보이지 않는다")
        void notice_beforeCertifiedOn_isHidden() {
            // Given
            create(admins.loginAsSuperAdmin(), LocalDate.parse("2026-02-01"), LocalDate.parse("2027-01-31"));

            // When
            JsonNode mark = publicMark();

            // Then
            assertThat(mark.isNull()).isTrue();
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("지우면 공개 API에서 바로 빠지고 감사 로그에 남으며, 다시 지우면 404")
        void delete_existing_removesAndAudits() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            create(admin, CERTIFIED, EXPIRES);

            // When
            int first = admin.delete(BASE)
                    .getStatus();
            int second = admin.delete(BASE)
                    .getStatus();

            // Then
            assertThat(List.of(String.valueOf(first), String.valueOf(second), String.valueOf(publicMark().isNull()),
                    String.valueOf(auditCount("accessibility.mark.delete"))))
                    .containsExactly("204", "404", "true", "1");
        }

        @Test
        @DisplayName("지우면 마크 그림 파일도 지워진다")
        void delete_existing_deletesFile() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = createWithFile(admin, CERTIFIED, EXPIRES);

            // When
            admin.delete(BASE);

            // Then
            assertThat(fileState(fileId)).isEqualTo("DELETED");
        }
    }

    @Nested
    @DisplayName("unpublishExpired 테스트")
    class UnpublishExpiredTest {

        @Test
        @DisplayName("만료일이 지나면 마크 그림 파일을 공개에서 내리고 감사 로그에 남기며, 관리자 화면에는 그림과 함께 만료됨으로 남는다")
        void unpublishExpired_afterExpiry_makesFilePrivate() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String fileId = createWithFile(admin, CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-11-30T15:00:00Z"));
            String before = fileState(fileId);

            // When
            boolean first = marks.unpublishExpired();
            boolean again = marks.unpublishExpired();
            AdminBrowser later = admins.loginAsSuperAdmin();
            JsonNode mark = later.json(later.get(BASE))
                    .get("mark");

            // Then
            assertThat(List.of(before, String.valueOf(first), String.valueOf(again), fileState(fileId), String.valueOf(
                    auditCount("accessibility.mark.expire")),
                    mark.get("status")
                            .asString(),
                    mark.get("image")
                            .get("fileId")
                            .asString()))
                    .containsExactly("PUBLIC", "true", "false", "PRIVATE", "1", "EXPIRED", fileId);
        }

        @Test
        @DisplayName("만료일 당일까지는 마크 그림 파일을 내리지 않는다")
        void unpublishExpired_onLastDay_keepsFilePublic() {
            // Given
            String fileId = createWithFile(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-11-30T14:59:00Z"));

            // When
            boolean unpublished = marks.unpublishExpired();

            // Then
            assertThat(unpublished + " " + fileState(fileId)).isEqualTo("false PUBLIC");
        }

        @Test
        @DisplayName("만료된 마크를 새 인증으로 고치면 새 그림이 공개되고 지난 그림 파일은 지워진다")
        void unpublishExpired_thenRenewed_publishesNewFile() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String oldFile = createWithFile(admin, CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-12-02T00:00:00Z"));
            marks.unpublishExpired();
            AdminBrowser later = admins.loginAsSuperAdmin();
            long version = later.json(later.get(BASE))
                    .get("mark")
                    .get("version")
                    .asLong();
            String newFile = uploadMark(later);

            // When
            later.putJson(BASE, body("한국정보접근성인증평가원", LocalDate.parse("2026-12-01"), LocalDate.parse(
                    "2027-11-30"), "범위", newFile, version));

            // Then
            assertThat(fileState(oldFile) + " " + fileState(newFile) + " " + publicMark().isNull()).isEqualTo(
                    "DELETED PUBLIC false");
        }
    }

    @Nested
    @DisplayName("layoutData 테스트")
    class LayoutDataTest {

        private List<InitialData> layoutOf(Locale locale, boolean defaultLocale) {
            marks.invalidate();
            return layoutData.layoutData(new PublicPageRequest("/", Map.of(), locale, defaultLocale, Map.of()));
        }

        @Test
        @DisplayName("보일 마크가 있으면 기본 언어의 첫 HTML에만 싣고, 없으면 싣지 않는다(외국어 화면은 따로 인증받는 사이트다)")
        void layoutData_withMark_hasMark() {
            // Given
            boolean none = layoutOf(Locale.KOREAN, true).isEmpty();
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);

            // When
            List<InitialData> korean = layoutOf(Locale.KOREAN, true);
            List<InitialData> english = layoutOf(Locale.ENGLISH, false);

            // Then
            assertThat(List.of(String.valueOf(none), korean.get(0)
                    .url(), String.valueOf(english.isEmpty())))
                    .containsExactly("true", PUBLIC, "true");
        }

        @Test
        @DisplayName("공개 API도 기본 언어가 아니면 마크를 내지 않는다(화면이 언어를 바꿀 때 부른다)")
        void accessibilityMark_otherLocale_hasNoMark() {
            // Given
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);
            AdminBrowser visitor = admins.newBrowser();

            // When
            JsonNode english = visitor.json(visitor.get(PUBLIC + "?locale=en"));

            // Then
            assertThat(english.get("mark")
                    .isNull()).isTrue();
        }
    }

    @Nested
    @DisplayName("alert 테스트")
    class AlertTest {

        @Test
        @DisplayName("만료 60일 전부터 점검 알림이 인증마크 화면을 가리키며 뜨고 운영 알림 메일을 7일에 한 번 보낸다")
        void alert_withinSixtyDays_alertsAndMailsWeekly() {
            // Given
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-09-30T00:00:00Z"));
            boolean early = marks.alert();
            clock.set(Instant.parse("2026-10-01T00:00:00Z"));
            boolean first = marks.alert();
            clock.set(Instant.parse("2026-10-04T00:00:00Z"));
            boolean sameWeek = marks.alert();
            clock.set(Instant.parse("2026-10-08T00:00:00Z"));

            // When
            boolean second = marks.alert();

            // Then
            assertThat(early + " " + first + " " + sameWeek + " " + second + " " + opsMails() + " " + alertMessage())
                    .startsWith("false true false true 2 accessibility-mark ")
                    .contains("2026. 11. 30.에 만료됩니다(53일 남음)");
        }

        @Test
        @DisplayName("갱신 알림 메일은 새 마크를 받아 올리고 마크에 적힌 인증기관과 유효기간을 똑같이 적으라고 안내한다")
        void alert_mail_explainsNewMarkOnRenewal() {
            // Given
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-10-01T00:00:00Z"));
            marks.alert();

            // When
            outbox.deliverPending();
            String text = mails.to(OPS_EMAIL)
                    .stream()
                    .map(MailMessage::text)
                    .filter(body -> body.contains("2026. 11. 30."))
                    .findFirst()
                    .orElse("");

            // Then
            assertThat(text).contains("인증기관에서 새 마크를 받아 업로드해 주세요")
                    .contains("인증기관과 유효기간을 화면의 입력란에 똑같이 입력합니다");
        }

        @Test
        @DisplayName("만료가 지나면 점검 알림이 마크를 내렸다고 알린다")
        void alert_afterExpiry_saysRemoved() {
            // Given
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);
            clock.set(Instant.parse("2026-12-02T00:00:00Z"));

            // When
            String message = alertMessage();

            // Then
            assertThat(message).contains("만료되어 공개 화면에서 마크를 내렸습니다");
        }

        @Test
        @DisplayName("만료가 먼 인증은 알리지 않는다")
        void alert_farFromExpiry_sendsNothing() {
            // Given
            create(admins.loginAsSuperAdmin(), CERTIFIED, EXPIRES);

            // When
            boolean alerted = marks.alert();

            // Then
            assertThat(alerted + " " + alertMessage()).isEqualTo("false ");
        }
    }
}
