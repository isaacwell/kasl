package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.HoldSnapshotContractTest;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * 기관 요청 기록의 사본(신고 모듈)이 계약을 지키는지: 관리자가 등록한 요청의 기록과 받은 서류가 남는다. 요청은 회원이 쓰지 않고, 지우는 경로는 보관 기간의 자동 파기뿐이다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class LegalRequestHoldSnapshotContractTest extends HoldSnapshotContractTest {

    private static final byte[] PDF = "%PDF-1.4 시험 시정요구서 0911".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private MutableClock clock;

    @Override
    protected String targetType() {
        return LegalRequests.RETENTION_TYPE;
    }

    @Override
    protected long createTarget(String marker) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long postId = posts.create();
        String body = "{\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"방송미디어통신심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                + "\"notifyReason\":\"시험\",\"documentNo\":\"" + marker + "\",\"receivedOn\":\"" + KstTime.today(clock)
                + "\",\"targets\":[{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + postId + "}]}";
        MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.multipart(
                "/api/admin/legal-requests/with-files")
                .file(new MockMultipartFile("request", "", MediaType.APPLICATION_JSON_VALUE, body.getBytes(
                        StandardCharsets.UTF_8)))
                .file(new MockMultipartFile("requestDocuments", "시정요구서.pdf",
                        MediaType.APPLICATION_OCTET_STREAM_VALUE, PDF)));
        assertThat(response.getStatus()).as("요청 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    @Test
    @DisplayName("받은 서류는 새 키로 다시 암호화해 사본에 함께 뜨고 풀면 원본과 같다")
    void register_courtOrder_capturesDocuments() {
        // Given
        long id = createTarget("심의-2026-0911");

        // When
        long holdId = register(id);

        // Then
        RetainedSnapshot snapshot = holds.snapshots(holdId)
                .get(0);
        List<RetainedSnapshot.File> files = holds.openSnapshot(holdId, snapshot.id())
                .files();
        assertThat(files).extracting(file -> file.originalName() + " " + file.sha256())
                .containsExactly("시정요구서.pdf " + FileVault.sha256(PDF));
    }

    private long register(long requestId) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson("/api/admin/retention-holds", "{\"targetType\":\""
                + LegalRequests.RETENTION_TYPE + "\",\"targetId\":" + requestId
                + ",\"basis\":\"STATUTORY\",\"reason\":\"법령상 보존 의무\",\"reference\":\"시험-2026-0911\","
                + "\"expiresOn\":\"" + KstTime.today(clock)
                        .plusDays(30)
                + "\"" + RetentionHoldRequests.requiredFields("STATUTORY") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }
}
