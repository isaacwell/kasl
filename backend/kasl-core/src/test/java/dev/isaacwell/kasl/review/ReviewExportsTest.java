package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.review.ReviewViews.MalwareScanRecord;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.review.internal.Reviewer;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 점검 기록 내보내기: zip 안의 파일, CSV의 BOM과 머리, 담지 않는 항목, 사유 필수, 재인증, 감사 기록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class ReviewExportsTest {

    private static final String WITH_REASON = ReviewTestSupport.EXPORT + "?reason=annual-report";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private ReviewRecordRepository repository;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    /** 재인증까지 마친 최고관리자. 로그인은 문서용 주소에서 한 것으로 한다. */
    private AdminBrowser loginFrom(String remoteAddress) {
        TestAdmin admin = admins.createSuperAdmin();
        AdminBrowser browser = admins.newBrowser()
                .remoteAddress(remoteAddress);
        browser.login(admin);
        return browser.reauthenticate();
    }

    private static Map<String, byte[]> unzip(MockHttpServletResponse response) {
        assertThat(response.getStatus()).as("내려받기 응답")
                .isEqualTo(200);
        Map<String, byte[]> files = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                files.put(entry.getName(), zip.readAllBytes());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    private static String text(Map<String, byte[]> files, String name) {
        byte[] bytes = files.get(name);
        assertThat(bytes).as("zip 안의 " + name)
                .isNotNull();
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /** 자동 삭제 기록을 2025-12-31 10:00(한국 시간)에 남긴 것으로 넣는다. 기록 시각은 DB가 정하므로 관리 연결로 넣는다. */
    private static void createAuditRow(String actorType, String action, String detail) {
        ReviewTestSupport.db()
                .sql("INSERT INTO kasl_audit.audit_log (occurred_at, actor_type, channel, action, detail) "
                        + "VALUES ('2025-12-31T01:00:00Z', :actorType, 'SYSTEM', :action, CAST(:detail AS jsonb))")
                .param("actorType", actorType)
                .param("action", action)
                .param("detail", detail)
                .update();
    }

    private void createScan(MalwareScanKind kind, String finishedAt, @Nullable Integer detections) {
        repository.insertMalwareScan(new MalwareScanRecord(kind, null, Instant.parse(finishedAt), "OK",
                "ClamAV 1.5.3/27800", 1000L, detections));
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("종류를 고르지 않으면 종류별 CSV와 이행 점검의 조치 기록, 통지 의무의 답 CSV가 zip에 들어 있다")
        void export_allKinds_containsEveryCsvFile() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            Map<String, byte[]> files = unzip(browser.get(WITH_REASON));

            // Then
            assertThat(files.keySet()).containsExactly("access-review.csv", "account-review.csv", "plan-review.csv",
                    "plan-review-action.csv", "privacy-training.csv", "usage-notice.csv", "usage-notice-target.csv",
                    "scale-duty.csv", "dormant-account-keep.csv", "malware-scan.csv",
                    "destruction-register.csv",
                    "audit-check.csv");
        }

        @Test
        @DisplayName("종류를 고르면 그 종류의 파일만 들어 있다(이행 점검은 조치 기록 파일도 함께)")
        void export_selectedKind_containsOnlyThatFile() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            Map<String, byte[]> files = unzip(browser.get(WITH_REASON + "&kinds=PLAN_REVIEW"));

            // Then
            assertThat(files.keySet()).containsExactly("plan-review.csv", "plan-review-action.csv");
        }

        @Test
        @DisplayName("이행 점검은 항목마다 한 줄이고 상태·메모·다음 조치·기한, 점검 단위 값, 묶음과 확인한 문장이 줄마다 있다")
        void export_planReview_hasLinePerItem() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            ReviewTestSupport.createInternalPlan(browser, "2026-01-01");
            browser.postJson(ReviewTestSupport.PLAN, ReviewTestSupport.json(ReviewTestSupport.planBody(browser,
                    "groups", ReviewTestSupport.planGroups(Map.of("encryption",
                            ReviewTestSupport.notTrue("백업 파일 암호화 안 함", "백업 암호화 설정", "2026-03-31"))),
                    "summary", "담당자 2명과 점검")));

            // When
            String csv = text(unzip(browser.get(WITH_REASON + "&kinds=PLAN_REVIEW")), "plan-review.csv");

            // Then
            assertThat(List.of(String.valueOf(csv.lines()
                    .filter(line -> line.startsWith("2026-01-01,"))
                    .count()),
                    String.valueOf(csv.contains(",7,암호화,")
                            && csv.contains(
                                    ",미흡,백업 파일 암호화 안 함,백업 암호화 설정,2026-03-31,2026-03-31,조치 중,,담당자 2명과 점검,\"다운로드한 파일, 백업, 종이 문서\",관리자가 다운로드한 개인정보 파일은"))))
                    .containsExactly("18", "true");
        }

        @Test
        @DisplayName("이행 점검 항목 줄에 지금 기한·조치 상태·완료일이 있고, 조치 기록은 기록마다 한 줄로 따로 담긴다")
        void export_planReviewAction_hasLinePerRecord() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            ReviewTestSupport.createInternalPlan(browser, "2026-01-01");
            browser.postJson(ReviewTestSupport.PLAN, ReviewTestSupport.json(ReviewTestSupport.planBody(browser,
                    "groups", ReviewTestSupport.planGroups(Map.of("encryption",
                            ReviewTestSupport.notTrue("백업 파일 암호화 안 함", "백업 암호화 설정", "2026-03-31"))))));
            long itemId = ReviewTestSupport.db()
                    .sql("SELECT id FROM kasl_audit.plan_review_item WHERE item_key = 'encryption'")
                    .query(Long.class)
                    .single();
            String actions = ReviewTestSupport.PLAN + "/items/" + itemId + "/actions";
            browser.postJson(actions, ReviewTestSupport.json(ReviewTestSupport.body("kind", "DUE_CHANGED", "newDueOn",
                    "2026-04-30", "note", "업체 일정이 밀림")));
            browser.postJson(actions, ReviewTestSupport.json(ReviewTestSupport.body("kind", "DONE", "note",
                    "백업 암호화 설정함", "doneBy", "전산팀", "evidence", "결재 문서 2026-031")));

            // When
            Map<String, byte[]> files = unzip(browser.get(WITH_REASON + "&kinds=PLAN_REVIEW"));

            // Then
            assertThat(text(files, "plan-review.csv")).contains(
                    ",미흡,백업 파일 암호화 안 함,백업 암호화 설정,2026-03-31,2026-04-30,조치 완료,2026-01-01,");
            assertThat(text(files, "plan-review-action.csv")).contains(
                    "점검일,호,항목,종류,기록한 일시,기록한 사람,기록한 사람 역할,완료일,새 기한,한 일·사유,조치한 사람이나 부서,증빙이 있는 곳\r\n",
                    ",7,암호화,기한 변경,", ",2026-04-30,업체 일정이 밀림,,\r\n",
                    ",7,암호화,조치 완료,", ",2026-01-01,,백업 암호화 설정함,전산팀,결재 문서 2026-031\r\n");
        }

        @Test
        @DisplayName("사이트가 이메일로 보낸 이용·제공 내역 통지는 전송됨·전송 중·전송 실패의 수가 제 열에 담긴다")
        void export_usageNoticeByMail_hasDeliveryCounts() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            long batchId = ReviewTestSupport.db()
                    .sql("INSERT INTO kasl.mail_batch (total, sent, failed, opened_at) "
                            + "VALUES (10, 7, 1, '2026-01-01T00:00:00Z') RETURNING id")
                    .query(Long.class)
                    .single();
            repository.insertUsageNotice(new Reviewer(1, "김관리", "최고관리자"), LocalDate.parse("2026-01-01"),
                    UsageNoticeMethod.EMAIL, "member-mail", 10, "회원 이메일", batchId);

            // When
            String csv = text(unzip(browser.get(WITH_REASON + "&kinds=USAGE_NOTICE")), "usage-notice.csv");

            // Then
            assertThat(csv).contains(
                    "정보주체 수,이메일 전송됨(통),이메일 전송 중(통),이메일 전송 실패(통),내용 요약,",
                    "2026-01-01,전자우편,member-mail,10,7,2,1,회원 이메일,김관리,최고관리자\r\n");
        }

        @Test
        @DisplayName("CSV는 UTF-8 BOM으로 시작한다")
        void export_csv_startsWithBom() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            Map<String, byte[]> files = unzip(browser.get(WITH_REASON));

            // Then
            assertThat(files.get("access-review.csv")).startsWith(0xEF, 0xBB, 0xBF);
        }

        @Test
        @DisplayName("파일 머리에 기록 종류, 기간, 내려받은 일시, 기반 소프트웨어 버전이 적힌다")
        void export_csv_hasHeaderBlock() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            String csv = text(unzip(browser.get(WITH_REASON)), "access-review.csv");

            // Then
            assertThat(csv).contains("사이트,", "기록 종류,접속기록 점검\r\n", "기간,2025-01-02 ~ 2026-01-01\r\n",
                    "다운로드한 일시(한국 시간),2026-01-01 09:00\r\n", "기반 소프트웨어 버전,");
        }

        @Test
        @DisplayName("접속기록 점검의 점검자 표시 이름, 의견, 이상 징후 건수가 담긴다")
        void export_accessReview_hasReviewerOpinionAndCounts() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");

            // When
            String csv = text(unzip(browser.get(WITH_REASON)), "access-review.csv");

            // Then
            assertThat(csv).contains("근무 시간 외 로그인,근무 시간 외 개인정보 열람·다운로드,반복 실패,대량 조회,새 IP,해외 IP,개인정보 다운로드,패스키 이상",
                    ",최고관리자,이상 없음,예,");
        }

        @Test
        @DisplayName("IP 주소와 이메일 주소는 어느 파일에도 담기지 않는다")
        void export_files_haveNoIpOrEmail() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            ReviewTestSupport.saveAccessReview(browser, "이상 없음");
            browser.postJson(ReviewTestSupport.ACCOUNTS, ReviewTestSupport.json(ReviewTestSupport.body("decisions",
                    List.of(ReviewTestSupport.body("accountId", browser.admin()
                            .id(), "decision", "KEEP", "reason", "최고관리자")))));

            // When
            Map<String, byte[]> files = unzip(browser.get(WITH_REASON));

            // Then
            assertThat(String.join("\n", files.keySet()
                    .stream()
                    .map(name -> text(files, name))
                    .toList())).contains("유지")
                    .doesNotContain("203.0.113.50", "@example.org");
        }

        @Test
        @DisplayName("수식으로 읽힐 수 있는 의견에는 작은따옴표가 붙는다")
        void export_formulaLikeOpinion_isNeutralized() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            ReviewTestSupport.saveAccessReview(browser, "=HYPERLINK(1)");

            // When
            String csv = text(unzip(browser.get(WITH_REASON)), "access-review.csv");

            // Then
            assertThat(csv).contains(",'=HYPERLINK(1),");
        }

        @Test
        @DisplayName("악성프로그램 검사 요약에는 날짜별 기록과 기간 합계, 검사가 빠진 날이 담긴다")
        void export_malwareScan_hasTotalsAndMissedDays() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            createScan(MalwareScanKind.FULL_SCAN, "2025-12-28T16:30:00Z", 0);
            createScan(MalwareScanKind.SIGNATURE_UPDATE, "2025-12-29T03:00:00Z", null);
            createScan(MalwareScanKind.FULL_SCAN, "2025-12-30T16:30:00Z", 2);

            // When
            String csv = text(unzip(browser.get(WITH_REASON)), "malware-scan.csv");

            // Then
            assertThat(csv).contains("2025-12-29 01:30,전체 검사,성공,ClamAV 1.5.3/27800,1000,0\r\n",
                    "전체 검사 횟수,2\r\n", "백신 엔진 업데이트 횟수,1\r\n", "탐지 건수,2\r\n", "전체 검사가 누락된 날 수,1\r\n",
                    "전체 검사가 누락된 날,2025-12-30\r\n");
        }

        @Test
        @DisplayName("파기 기록에는 보류·신고가 끝나 지운 것과 보류를 걸 때 뜬 사본의 파기가 누가 했든 담기고, 기관 요청 서류의 만료 파기는 그 모듈의 기록으로만 센다")
        void export_destructionRegister_includesHoldEndedDestruction() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            createAuditRow("SYSTEM", "file.vault.destroy", "{\"result\": \"DESTROYED\", \"reason\": \"expired\"}");
            createAuditRow("ADMIN", "retention.hold.snapshot-destroy", "{\"reason\": \"snapshot-released\"}");
            createAuditRow("SYSTEM", "retention.hold.snapshot-destroy", "{\"reason\": \"snapshot-expired\"}");
            createAuditRow("ADMIN", "content.purge", "{\"reason\": \"hold-released\"}");
            createAuditRow("ADMIN", "comment.held-purge", "{\"reason\": \"hold-released\"}");
            createAuditRow("SYSTEM", "comment.held-purge", "{\"reason\": \"hold-ended\"}");
            createAuditRow("ADMIN", "retention.hold.release", "{}");

            // When
            String csv = text(unzip(browser.get(WITH_REASON + "&kinds=DESTRUCTION_REGISTER")),
                    "destruction-register.csv");

            // Then
            String holdEnded = "기타 근거의 보류가 끝나 남겨 둔 내용을 파기함(개인정보 보호법 제21조 제1항)";
            String released = "내용을 남겨 둔 이유(기타 근거의 보류나 처리 중인 신고)가 끝나 파기함";
            String snapshot = "보류를 등록할 때 따로 보관했다가 보류가 끝나 삭제한 개인정보";
            assertThat(csv).contains("2025-12-31," + snapshot
                    + ",1,보류 해제: 영장·법원 명령이나 법령상 보존 의무가 끝남(개인정보 보호법 제21조 제1항)\r\n",
                    "2025-12-31," + snapshot
                            + ",1,보류 만료: 영장·법원 명령이나 법령상 보존 의무의 기간이 끝남(개인정보 보호법 제21조 제1항)\r\n",
                    "2025-12-31,영구 삭제한 콘텐츠(휴지통·사이트 기능의 글),1," + released + "\r\n",
                    "2025-12-31,삭제한 뒤 신고·보류 때문에 잠가 둔 댓글,1," + holdEnded + "\r\n",
                    "2025-12-31,삭제한 뒤 신고·보류 때문에 잠가 둔 댓글,1," + released + "\r\n",
                    "기간 합계(건),5\r\n")
                    .doesNotContain("retention.hold.release", "file.vault.destroy");
        }

        @Test
        @DisplayName("파기 기록에는 자동 삭제 기록과 관리자가 직접 파기한 폼 제출이 날짜·항목·근거별 건수로 담기고 관리자의 다른 일은 담기지 않는다")
        void export_destructionRegister_sumsSystemPurges() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");
            createAuditRow("SYSTEM", "review.purge", "{\"deleted_rows\": 4, \"retention\": \"P3Y\"}");
            createAuditRow("SYSTEM", "review.purge", "{\"deleted_rows\": 3, \"retention\": \"P3Y\"}");
            createAuditRow("SYSTEM", "member.purge", "{\"reason\": \"withdrawn\"}");
            createAuditRow("ADMIN", "form.submission.purge",
                    "{\"form\": \"contact\", \"reason\": \"manual-data-subject-request\"}");
            createAuditRow("ADMIN", "content.purge", "{}");
            createAuditRow("SYSTEM", "member.purge-held-alert", "{}");

            // When
            String csv = text(unzip(browser.get(WITH_REASON + "&kinds=DESTRUCTION_REGISTER")),
                    "destruction-register.csv");

            // Then
            assertThat(csv).contains("파기 일자,파기한 개인정보 등,건수,파기 사유·근거\r\n",
                    "2025-12-31,탈퇴·휴면 회원의 개인정보,1,withdrawn\r\n", "2025-12-31,점검 기록,7,P3Y\r\n",
                    "2025-12-31,신청·문의 접수 내용,1,관리자가 직접 파기: 정보주체의 삭제 요구(개인정보 보호법 제36조)\r\n",
                    "기간 합계(건),9\r\n")
                    .doesNotContain("영구 삭제한 콘텐츠", "member.purge-held-alert");
        }

        @Test
        @DisplayName("사유가 없으면 내려받을 수 없다")
        void export_withoutReason_isRejected() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            MockHttpServletResponse response = browser.get(ReviewTestSupport.EXPORT);

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("재인증하지 않으면 내려받을 수 없다")
        void export_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(WITH_REASON);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자가 아니면 내려받을 수 없다")
        void export_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.get(WITH_REASON);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("보관 기간(3년)보다 앞의 날짜부터는 내려받을 수 없다")
        void export_beforeRetention_isRejected() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            MockHttpServletResponse response = browser.get(WITH_REASON + "&from=2022-12-31");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("한 번에 1년까지만 내려받는다")
        void export_longerThanAYear_isRejected() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            int oneYear = browser.get(WITH_REASON + "&from=2025-01-02&to=2026-01-01")
                    .getStatus();
            int longer = browser.get(WITH_REASON + "&from=2025-01-01&to=2026-01-01")
                    .getStatus();

            // Then
            assertThat(oneYear + " " + longer).isEqualTo("200 400");
        }

        @Test
        @DisplayName("내려받은 사실이 사유와 함께 감사 로그에 남는다")
        void export_download_isAuditedWithReason() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            browser.get(WITH_REASON);

            // Then
            assertThat(ReviewTestSupport.auditDetail("review.export", "reason")).isEqualTo("annual-report");
        }

        @Test
        @DisplayName("응답은 첨부 파일이고 캐시하지 않는다")
        void export_response_isAttachmentAndNotCached() {
            // Given
            AdminBrowser browser = loginFrom("203.0.113.50");

            // When
            MockHttpServletResponse response = browser.get(WITH_REASON);

            // Then
            assertThat(response.getHeader("Content-Disposition") + " | " + response.getHeader("Cache-Control"))
                    .contains("attachment", "review-records-2025-01-02_2026-01-01.zip", "no-store");
        }
    }
}
