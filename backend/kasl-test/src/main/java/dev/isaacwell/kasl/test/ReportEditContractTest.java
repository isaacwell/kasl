package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 신고를 받는 종류의 "신고가 처리 중인 동안 고치지 못한다" 계약 테스트 ({@code docs/recipes/modules.md}). 신고 대상({@code ReportTarget})의
 * {@code editPolicy()}가 {@code guarded()}인 종류마다 기능 테스트가 상속해, 작성자 본인과 관리자가 고치는 실제 API 경로를 알려 준다. 고치는 경로가 둘 다 없는 종류는
 * {@code notEditable(이유)}로 밝히고 이 계약을 상속하지 않는다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class ClubPostReportEditTest extends ReportEditContractTest {
 *     // targetType(), authorPath(), adminPath(), content(id)
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것(있는 경로마다): 신고 접수(처리 중) 뒤의 고치기는 409({@code under-report})이고 내용이 그대로, 임시조치(차단) 중에도 409, 신고가 끝나면(조치하지 않음, 임시조치 해제)
 * 고칠 수 있음, 관리자의 409에는 신고 상세로 잇는 {@code reportId}가 있음. 신고는 공개 신고 API로 비회원이 하고(회원만 보는 글이면 {@link #reporter}를 고쳐 회원이), 처리는
 * 신고 메뉴 권한이 있는 관리자가 한다. 신고 모듈 ({@code kasl-moderation})이 있는 앱에서 돈다. 로그인을 우회하지 않는다.
 *
 * <p>
 * 한계: 기계가 잡는 것은 여기에 알린 경로뿐이다. 고치는 경로를 더하면(일괄 수정 등) 그 경로도 {@code ReportEdits.check}를 거치게 하고 여기에 알린다.
 */
public abstract class ReportEditContractTest {

    private static final String REPORT = "/api/public/reports";

    private static final String REPORT_ADMIN = "/api/admin/reports";

    /** 처리 중인 신고 때문에 고칠 수 없다는 응답의 {@code code}({@code ReportEdits.CODE}). */
    private static final String CODE = "under-report";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    private int reporterAddress;

    /**
     * 고치는 경로 하나: 그 경로로 고칠 대상을 만들고 고친다. 둘 다 이 기능의 실제 API를 부른다(로그인을 우회하지 않는다).
     */
    public interface EditPath {

        /**
         * 이 경로로 고칠 대상을 만들고 id를 돌려준다. 신고할 수 있는 상태(공개 등)여야 한다. 관리자가 고치는 경로면 관리자가 고칠 수 있는 대상(예: 관리자가 쓴 답글)을 만든다.
         */
        long create();

        /**
         * 대상의 내용을 {@code text}로 고치는 요청을 보내고 응답을 그대로 돌려준다. 성공은 2xx다. 버전이 필요하면 지금 버전을 읽어 넣는다.
         */
        MockHttpServletResponse edit(long id, String text);
    }

    /** 신고 대상의 종류({@code ReportTarget.type()}). */
    protected abstract String targetType();

    /** 작성자 본인이 고치는 경로. 없으면 {@link Optional#empty()}로 밝힌다. */
    protected abstract Optional<EditPath> authorPath();

    /** 관리자가 고치는 경로. 없으면 {@link Optional#empty()}로 밝힌다. */
    protected abstract Optional<EditPath> adminPath();

    /** 대상의 지금 내용(고친 글자가 들어 있는지 본다). DB나 API에서 읽는다. */
    protected abstract String content(long id);

    /**
     * 신고하는 사람의 브라우저. 기본은 비회원이다(신고마다 다른 지어낸 IP). 회원만 보는 글처럼 비회원의 신고를 받지 않는 종류는 로그인한 회원을 돌려준다(비회원의 신고는 없는 글과 같이 거절된다).
     *
     * @param sequence
     *            이 테스트에서 몇 번째 신고인지(1부터). 신고마다 다른 사람·주소를 고르는 데 쓴다
     */
    protected AdminBrowser reporter(int sequence) {
        return admins.newBrowser()
                .remoteAddress("198.51.100." + (100 + sequence));
    }

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        // 비회원의 신고·댓글은 처리방침을 시행한 뒤에 받는다
        admins.enforceRequiredDocuments();
    }

    // ---- 도우미 ----

    private Map<String, EditPath> paths() {
        Map<String, EditPath> paths = new LinkedHashMap<>();
        authorPath().ifPresent(path -> paths.put("작성자", path));
        adminPath().ifPresent(path -> paths.put("관리자", path));
        assertThat(paths).as("고치는 경로가 하나도 없으면 이 계약 대신 editPolicy()를 notEditable(이유)로 밝히세요")
                .isNotEmpty();
        return paths;
    }

    private long report(long id) {
        reporterAddress++;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("targetType", targetType());
        body.put("targetId", id);
        body.put("reason", "SPAM");
        body.put("detail", "계약 시험의 신고");
        AdminBrowser reporter = reporter(reporterAddress);
        ContractSupport.expect(reporter, reporter.postJson(REPORT, ContractSupport.json(body)), 201);
        Long reportId = superuser().sql("SELECT max(id) FROM kasl.report WHERE target_type = :type AND target_id = :id")
                .param("type", targetType())
                .param("id", id)
                .query(Long.class)
                .single();
        assertThat(reportId).as("신고가 접수돼야 합니다(%s %d)", targetType(), id)
                .isNotNull();
        return reportId;
    }

    private void handle(long reportId, String action) {
        AdminBrowser handler = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = ContractSupport.expect(handler, handler.get(REPORT_ADMIN + "/" + reportId), 200)
                .get("version")
                .asLong();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("action", action);
        body.put("note", "계약 시험의 처리");
        body.put("version", version);
        if (action.equals("TEMPORARY_BLOCK")) {
            body.put("days", 7);
        }
        ContractSupport.expect(handler, handler.postJson(REPORT_ADMIN + "/" + reportId + "/handle", ContractSupport
                .json(body)), 200);
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private String code(MockHttpServletResponse response) {
        if (succeeded(response)) {
            return "-";
        }
        return admins.newBrowser()
                .json(response)
                .path("code")
                .asString();
    }

    private static boolean succeeded(MockHttpServletResponse response) {
        return response.getStatus() >= 200 && response.getStatus() < 300;
    }

    // ---- 계약 ----

    @Test
    @DisplayName("신고가 접수돼 처리 중이면 작성자도 관리자도 고칠 수 없고(409) 내용은 그대로다")
    void edit_openReport_isConflictAndKeepsContent() {
        List<String> results = new ArrayList<>();
        for (Map.Entry<String, EditPath> entry : paths().entrySet()) {
            // Given
            long id = entry.getValue()
                    .create();
            String before = content(id);
            report(id);

            // When
            MockHttpServletResponse response = entry.getValue()
                    .edit(id, "신고 뒤에 바꾼 내용");

            // Then
            results.add(entry.getKey() + " " + response.getStatus() + " " + code(response) + " " + content(id)
                    .equals(before));
        }
        assertThat(results).allSatisfy(result -> assertThat(result).endsWith(" 409 " + CODE + " true"));
    }

    @Test
    @DisplayName("관리자의 409에는 신고 상세로 잇는 reportId가 있다")
    void edit_openReportByAdmin_pointsToReport() {
        Optional<EditPath> admin = adminPath();
        if (admin.isEmpty()) {
            return;
        }
        // Given
        long id = admin.get()
                .create();
        long reportId = report(id);

        // When
        MockHttpServletResponse response = admin.get()
                .edit(id, "신고 뒤에 바꾼 내용");

        // Then
        JsonNode problem = admins.newBrowser()
                .json(response);
        assertThat(response.getStatus() + " " + problem.path("reportId")
                .asLong()).isEqualTo("409 " + reportId);
    }

    @Test
    @DisplayName("임시조치(차단) 중에도 작성자와 관리자 모두 고칠 수 없다")
    void edit_blockedReport_isConflict() {
        List<String> results = new ArrayList<>();
        for (Map.Entry<String, EditPath> entry : paths().entrySet()) {
            // Given
            long id = entry.getValue()
                    .create();
            handle(report(id), "TEMPORARY_BLOCK");

            // When
            MockHttpServletResponse response = entry.getValue()
                    .edit(id, "차단 중에 바꾼 내용");

            // Then
            results.add(entry.getKey() + " " + response.getStatus() + " " + code(response) + " " + content(id)
                    .contains("차단 중에 바꾼 내용"));
        }
        assertThat(results).allSatisfy(result -> assertThat(result).endsWith(" 409 " + CODE + " false"));
    }

    @Test
    @DisplayName("신고가 끝나면(조치하지 않음, 임시조치 해제) 다시 고칠 수 있다")
    void edit_afterReportCloses_succeeds() {
        List<String> results = new ArrayList<>();
        for (Map.Entry<String, EditPath> entry : paths().entrySet()) {
            // Given: 하나는 조치하지 않음으로, 하나는 임시조치 뒤 해제로 끝낸다
            long dismissed = entry.getValue()
                    .create();
            handle(report(dismissed), "DISMISS");
            long restored = entry.getValue()
                    .create();
            long reportId = report(restored);
            handle(reportId, "TEMPORARY_BLOCK");
            handle(reportId, "RESTORE");

            // When
            MockHttpServletResponse afterDismiss = entry.getValue()
                    .edit(dismissed, "신고가 끝난 뒤에 고친 내용");
            MockHttpServletResponse afterRestore = entry.getValue()
                    .edit(restored, "해제 뒤에 고친 내용");

            // Then
            results.add(entry.getKey() + " " + succeeded(afterDismiss) + " " + content(dismissed)
                    .contains("신고가 끝난 뒤에 고친 내용") + " " + succeeded(afterRestore) + " "
                    + content(restored)
                            .contains("해제 뒤에 고친 내용"));
        }
        assertThat(results).allSatisfy(result -> assertThat(result).endsWith(" true true true true"));
    }
}
