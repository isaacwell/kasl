package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import java.util.List;
import java.util.OptionalLong;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 보류 시점 사본({@code HoldSnapshotSource})의 계약 테스트. 보류 종류를 등록한 기능의 테스트가 상속해, 대상을 만드는 법과 (있으면) 고치고 지우는 실제 API 호출을 알려 준다.
 * 로그인을 우회하지 않는다: 보류는 최고관리자가 재인증하고 관리 API로 등록·해제한다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class CounselHoldSnapshotContractTest extends HoldSnapshotContractTest {
 *     // targetType(), createTarget(marker), 필요하면 editTarget, deleteTarget, authorOf
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것:
 * <ol>
 * <li>영장 보류를 등록하면 그 순간의 내용이 사본에 있다(대상에 직접 건 사본 하나).
 * <li>고쳐도 사본은 처음 내용 그대로다(고치는 경로가 있을 때. 없으면 볼 것 없이 통과한다).
 * <li>지워도 사본은 남는다(지우는 경로가 있을 때. 없으면 볼 것 없이 통과한다).
 * <li>회원이 쓰는 종류면 그 회원에 건 영장 보류가 그 대상을 함께 뜬다(아니면 볼 것 없이 통과한다).
 * <li>근거가 "기타"인 보류는 사본을 뜨지 않는다.
 * <li>해제하면 사본과 파일의 암호문이 없어지고 파기 감사 기록이 남는다.
 * <li>없는 대상에는 법적 근거의 보류를 걸지 못한다(400).
 * </ol>
 * 매번 빈 DB에서 시작한다.
 */
public abstract class HoldSnapshotContractTest {

    private static final String BASE = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ObjectProvider<FileVault> fileVault;

    /** 보류 종류의 이름(빈으로 등록한 {@code RetentionHoldType}의 {@code type()}). */
    protected abstract String targetType();

    /**
     * 대상을 만들고 id를 돌려준다. 사본에서 찾을 글자 {@code marker}를 대상의 내용(본문, 제목, 답 등)에 넣는다. 로그인을 우회하지 않는다.
     *
     * @param marker
     *            내용에 넣을 글자
     */
    protected abstract long createTarget(String marker);

    /**
     * 대상의 내용을 고친다(본인, 또는 그 기능에서 내용을 고치는 사람의 실제 API). 고치는 경로가 없는 종류는 거짓을 돌려준다(그 검사는 건너뛴다).
     *
     * @param marker
     *            고친 내용에 넣을 글자
     * @return 고쳤으면 참
     */
    protected boolean editTarget(long id, String marker) {
        return false;
    }

    /**
     * 대상을 지운다(본인, 또는 그 기능에서 지우는 사람의 실제 API). 지우는 경로가 없는 종류는 거짓을 돌려준다(그 검사는 건너뛴다).
     *
     * @return 지웠으면 참
     */
    protected boolean deleteTarget(long id) {
        return false;
    }

    /**
     * 대상을 쓴 회원. 회원이 쓰는 종류({@code MemberAuthored.by})만 돌려준다. 아니면 빈 값(그 검사는 건너뛴다).
     */
    protected OptionalLong authorOf(long id) {
        return OptionalLong.empty();
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    @Test
    @DisplayName("영장 보류를 등록하면 그 순간의 내용이 사본에 있다")
    void register_courtOrder_capturesCurrentContent() {
        // Given
        long id = createTarget("처음-내용-0199");

        // When
        long holdId = register(targetType(), id, "COURT_ORDER");

        // Then
        List<RetainedSnapshot> snapshots = holds.snapshots(holdId);
        assertThat(snapshots).extracting(snapshot -> snapshot.targetType() + ":" + snapshot.targetId() + " "
                + snapshot.via())
                .containsExactly(targetType() + ":" + id + " DIRECT");
        assertThat(text(holdId, snapshots.get(0))).contains("처음-내용-0199");
    }

    @Test
    @DisplayName("고쳐도 사본은 처음 내용 그대로다")
    void edit_afterHold_snapshotKeepsOriginal() {
        // Given
        long id = createTarget("처음-내용-0299");
        long holdId = register(targetType(), id, "COURT_ORDER");

        // When
        boolean edited = editTarget(id, "고친-내용-0299");
        if (!edited) {
            // 고치는 경로가 없는 종류: 볼 것이 없다(건너뛴 테스트로 두면 MockMvc가 요청을 모두 출력한다)
            return;
        }

        // Then
        String text = text(holdId, holds.snapshots(holdId)
                .get(0));
        assertThat(text).contains("처음-내용-0299")
                .doesNotContain("고친-내용-0299");
    }

    @Test
    @DisplayName("지워도 사본은 남는다")
    void delete_afterHold_snapshotRemains() {
        // Given
        long id = createTarget("지울-내용-0399");
        long holdId = register(targetType(), id, "COURT_ORDER");

        // When
        boolean deleted = deleteTarget(id);
        if (!deleted) {
            // 지우는 경로가 없는 종류: 볼 것이 없다
            return;
        }

        // Then
        List<RetainedSnapshot> snapshots = holds.snapshots(holdId);
        assertThat(snapshots).hasSize(1);
        assertThat(text(holdId, snapshots.get(0))).contains("지울-내용-0399");
    }

    @Test
    @DisplayName("회원이 쓰는 종류는 그 회원에 건 영장 보류가 함께 뜬다")
    void registerMemberHold_authoredTarget_capturedViaMember() {
        // Given
        long id = createTarget("회원이-쓴-내용-0499");
        OptionalLong author = authorOf(id);
        if (author.isEmpty()) {
            // 회원이 쓰지 않는 종류: 볼 것이 없다
            return;
        }

        // When
        long holdId = register("member", author.getAsLong(), "COURT_ORDER");

        // Then
        List<RetainedSnapshot> authored = holds.snapshots(holdId)
                .stream()
                .filter(snapshot -> snapshot.targetType()
                        .equals(targetType()) && snapshot.targetId() == id)
                .toList();
        assertThat(authored).extracting(RetainedSnapshot::via)
                .containsExactly(RetainedSnapshot.Via.MEMBER);
        assertThat(text(holdId, authored.get(0))).contains("회원이-쓴-내용-0499");
    }

    @Test
    @DisplayName("근거가 \"기타\"인 보류는 사본을 뜨지 않는다")
    void register_otherBasis_noSnapshot() {
        // Given
        long id = createTarget("기타-근거-0599");

        // When
        long holdId = register(targetType(), id, "OTHER");

        // Then
        assertThat(holds.snapshots(holdId)).isEmpty();
    }

    @Test
    @DisplayName("해제하면 사본과 파일의 암호문이 없어지고 파기 감사 기록이 남는다")
    void release_courtOrder_destroysSnapshotAndFiles() {
        // Given
        long id = createTarget("해제할-내용-0699");
        long holdId = register(targetType(), id, "COURT_ORDER");
        List<String> vaultNames = superuser().sql("""
                SELECT f.vault_name FROM kasl_retained.hold_snapshot_file f
                  JOIN kasl_retained.hold_snapshot s ON s.id = f.snapshot_id
                 WHERE s.hold_id = :hold
                """)
                .param("hold", holdId)
                .query((result, rowNumber) -> result.getString(1))
                .list();

        // When
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        RetentionHold hold = holds.find(holdId)
                .orElseThrow();
        int status = admin.postJson(BASE + "/" + holdId + "/release", "{\"reason\":\"요청 기관의 종결 통보\",\"version\":"
                + hold.version() + "}")
                .getStatus();

        // Then
        FileVault vault = fileVault.getIfAvailable();
        long remainingFiles = vaultNames.stream()
                .filter(name -> vault != null && vault.preservedExists(name))
                .count();
        long rows = superuser().sql("SELECT count(*) FROM kasl_retained.hold_snapshot WHERE hold_id = :hold")
                .param("hold", holdId)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
        long audits = superuser().sql("""
                SELECT count(*) FROM kasl_audit.audit_log
                 WHERE action = 'retention.hold.snapshot-destroy' AND target_id = :hold
                """)
                .param("hold", String.valueOf(holdId))
                .query((result, rowNumber) -> result.getLong(1))
                .single();
        assertThat(status + " " + rows + " " + remainingFiles + " " + audits).isEqualTo("200 0 0 1");
    }

    @Test
    @DisplayName("없는 대상에는 법적 근거의 보류를 걸지 못한다 (400)")
    void register_missingTarget_rejected() {
        // When
        MockHttpServletResponse response = post(targetType(), 987_654_321L, "STATUTORY");

        // Then
        assertThat(response.getStatus()).isEqualTo(400);
    }

    private long register(String type, long id, String basis) {
        MockHttpServletResponse response = post(type, id, basis);
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admins.newBrowser()
                .json(response)
                .get("id")
                .asLong();
    }

    private MockHttpServletResponse post(String type, long id, String basis) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        return admin.postJson(BASE, "{\"targetType\":\"" + type + "\",\"targetId\":" + id + ",\"basis\":\"" + basis
                + "\",\"reason\":\"보전 요청 공문에 따른 보류\",\"reference\":\"계약-2026-0199\",\"expiresOn\":\""
                + KstTime.today(clock)
                        .plusDays(90)
                + "\"" + RetentionHoldRequests.requiredFields(basis) + "}");
    }

    /** 사본을 열어 칸의 값을 한 글로 잇는다. */
    private String text(long holdId, RetainedSnapshot snapshot) {
        return holds.openSnapshot(holdId, snapshot.id())
                .fields()
                .stream()
                .map(RetainedField::value)
                .collect(Collectors.joining("\n"));
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }
}
