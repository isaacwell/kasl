package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.auth.AdminAccountDraft;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminLink;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminRole;
import dev.isaacwell.kasl.auth.AdminRoles;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 관리자 API 테스트의 출발점: 필요한 권한만 가진 계정을 만들어 <b>실제 경로로</b> 로그인한 브라우저를 내준다.
 *
 * <p>
 * 인증을 우회하지 않는다. 계정은 코어의 계정 관리 서비스로 초대하고, 초대 토큰으로 테스트용 인증기({@link TestAuthenticator})의 패스키를 등록하고, 그 패스키의 서명으로 로그인한다. 그래서
 * 테스트가 운영과 같은 필터 체인, 세션, CSRF, 권한 검사를 거친다.
 *
 * <pre>
 * &#64;Autowired
 * AdminTestClient admins;
 *
 * AdminBrowser editor = admins.loginWith("notice:VIEW", "notice:UPDATE");
 * assertThat(editor.get("/api/admin/notices").getStatus()).isEqualTo(200);
 * assertThat(editor.delete("/api/admin/notices/1").getStatus()).isEqualTo(403);
 * </pre>
 *
 * <p>
 * 권한에 쓰는 메뉴는 앱에 등록돼 있어야 한다. 사이트 기능의 테스트는 그 기능이 등록한 메뉴를 그대로 쓰고, 메뉴가 없는 테스트용 API는 테스트 설정에 {@code AdminMenu} 빈을 더한다.
 * {@link #loginAsSuperAdmin()}은 최고관리자 전용 기능의 테스트에만 쓴다.
 */
public final class AdminTestClient {

    private static final String REASON = "테스트";

    private final MockMvc mockMvc;

    private final AdminAccounts accounts;

    private final AdminRoles roles;

    private final AtomicInteger sequence = new AtomicInteger();

    private final Clock clock;

    private final Supplier<PolicyDocuments> documents;

    private final Supplier<Settings> settings;

    /**
     * @param mockMvc
     *            보안 필터까지 거치는 요청 도구
     * @param accounts
     *            계정 관리
     * @param roles
     *            역할 관리
     * @param clock
     *            앱이 쓰는 시계(처리방침의 시행일을 앱의 오늘로 맞춘다)
     * @param documents
     *            처리방침과 이용약관(시행일이 된 버전을 시행한다)
     * @param settings
     *            설정 저장소(계정을 만들 때마다 캐시를 비운다: 표를 비워도 캐시에는 앞 테스트의 값이 남는다)
     */
    public AdminTestClient(MockMvc mockMvc, AdminAccounts accounts, AdminRoles roles, Clock clock,
            Supplier<PolicyDocuments> documents, Supplier<Settings> settings) {
        this.mockMvc = mockMvc;
        this.accounts = accounts;
        this.roles = roles;
        this.clock = clock;
        this.documents = documents;
        this.settings = settings;
    }

    /**
     * 개인정보를 받기 전에 시행해야 하는 문서(개인정보 처리방침과, 이용약관을 두는 앱이면 이용약관) 가운데 시행 중인 버전이 없는 것을 관리 API로 만들어 오늘 시행한다. 시행하기 전에는 회원 가입,
     * 개인정보를 받는 공개 폼 제출, 비회원 댓글 작성을 받지 않으므로, 빈 DB에서 이것들을 하는 테스트가 준비 단계에서 부른다. 이미 시행 중이면 아무것도 하지 않는다.
     *
     * <p>
     * 비회원 댓글을 쓰는 테스트는 댓글 설정에서 비회원 댓글을 켠 뒤에 부른다: 회원 모듈이 있는 앱에서 끈 채 시행한 이용약관과, 회원 모듈이 없는 앱에서도 끈 채 시행한 처리방침은 비회원 댓글을 다루지
     * 않아, 뒤에 켜도 받지 않는다.
     */
    public void enforceRequiredDocuments() {
        RequiredDocumentsFixture.enforce(this, clock, documents);
    }

    /**
     * 개인정보 처리방침이나 이용약관의 새 버전을 관리 API로 만들어 오늘 시행한다. 둘 가운데 하나만 시행한 상태나 이용약관이 바뀐 상태를 만드는 테스트가 부른다. 이용약관의 새 버전은 회원에게 불리한
     * 변경이 없는 것으로 시행한다(불리한 변경은 {@link #enforceAdverseTerms()}). 처리방침의 새 버전은 권장 예고 기간보다 이른 사유를 적어 시행한다. 판매하는 사이트의 이용약관은
     * 예고 기간보다 이르게 시행할 수 없으므로, 변경하는 이유와 함께 예약한 뒤 예약한 시행일을 지금으로 변경해 시행한다(테스트의 시계는 그대로다).
     *
     * @param kind
     *            {@link PolicyKind#PRIVACY_POLICY}나 {@link PolicyKind#TERMS}
     */
    public void enforceDocument(PolicyKind kind) {
        RequiredDocumentsFixture.enforce(loginAsSuperAdmin().reauthenticate(), kind, clock, documents);
    }

    /**
     * 회원에게 불리한 변경이 있는 이용약관의 새 버전이 30일의 예고를 거쳐 방금 시행된 상태를 만든다. 관리 API로 30일 뒤에 예약하고, 테스트의 시계 대신 예약한 시행일을 지금으로 옮긴 뒤 예약 작업과
     * 같은 길로 시행한다(시계를 30일 옮기면 앞서 로그인한 세션이 끝난다). 앞 버전에 동의한 회원은 다시 동의할 때까지 회원 기능을 쓸 수 없다. 시행 중인 이용약관이 있어야 한다
     * ({@link #enforceRequiredDocuments()}).
     */
    public void enforceAdverseTerms() {
        RequiredDocumentsFixture.enforceAdverseTerms(loginAsSuperAdmin().reauthenticate(), clock, documents);
    }

    /**
     * 로그인하지 않은 새 브라우저.
     */
    public AdminBrowser newBrowser() {
        return new AdminBrowser(mockMvc);
    }

    /**
     * 주어진 권한만 가진 역할과 계정을 만들고 로그인한 브라우저.
     *
     * @param permissions
     *            {@code 메뉴:동작} 모양의 권한(예: {@code "notice:VIEW"}). 조회를 쓰는 메뉴에는 다른 동작과 함께 조회도 준다. 하나도 주지 않으면 아무 권한 없는 계정이다
     */
    public AdminBrowser loginWith(String... permissions) {
        return login(createAdmin(permissions));
    }

    /**
     * 그 메뉴의 조회 권한 없이 다른 동작만 가진 관리자로 로그인한 브라우저. 역할 관리는 이런 역할을 만들지 않지만, 메뉴에 조회가 나중에 생긴 역할처럼 DB에는 있을 수 있다. 조회 API가 다른 동작의
     * 권한만으로는 열리지 않는지 볼 때 쓴다: 조회까지 준 역할을 만든 뒤 조회 권한 행만 지운다.
     *
     * @param menu
     *            메뉴 키
     * @param permissions
     *            남길 권한({@code 메뉴:동작})
     */
    public AdminBrowser loginWithoutView(String menu, String... permissions) {
        List<String> granted = new ArrayList<>(List.of(permissions));
        granted.add(menu + ":VIEW");
        TestAdmin admin = createAdmin(granted.toArray(String[]::new));
        JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("""
                        DELETE FROM kasl.admin_role_permission
                         WHERE admin_role_id = :roleId AND menu_key = :menu AND action = 'VIEW'
                        """)
                .param("roleId", admin.roleId())
                .param("menu", menu)
                .update();
        return login(admin);
    }

    /**
     * 최고관리자 계정을 만들고 로그인한 브라우저.
     */
    public AdminBrowser loginAsSuperAdmin() {
        return login(createSuperAdmin());
    }

    /**
     * 계정으로 로그인한 새 브라우저. 같은 계정으로 여러 번 부르면 세션이 여러 개 생긴다.
     *
     * @throws IllegalStateException
     *             로그인이 거부됐을 때
     */
    public AdminBrowser login(TestAdmin admin) {
        AdminBrowser browser = newBrowser();
        MockHttpServletResponse response = browser.login(admin);
        if (response.getStatus() != 200) {
            throw new IllegalStateException("테스트 계정의 로그인이 거부됐습니다: 상태 코드 " + response.getStatus());
        }
        return browser;
    }

    /**
     * 주어진 권한만 가진 역할과 계정을 만들고 패스키를 등록한다. 로그인은 하지 않는다.
     */
    public TestAdmin createAdmin(String... permissions) {
        Set<AdminPermission> granted = Arrays.stream(permissions)
                .map(AdminPermission::parse)
                .collect(Collectors.toSet());
        AdminRole role = roles.create("test-role-" + nextSuffix(), null, granted, REASON);
        return createAdminInRole(role.id());
    }

    /**
     * 최고관리자 계정을 만들고 패스키를 등록한다. 로그인은 하지 않는다.
     */
    public TestAdmin createSuperAdmin() {
        return createAdminInRole(roles.superAdminRole()
                .id());
    }

    /**
     * 이미 있는 역할로 계정을 만들고 패스키를 등록한다. 로그인은 하지 않는다.
     */
    public TestAdmin createAdminInRole(long roleId) {
        // 표를 비운 테스트가 앞 테스트의 설정(처리방침의 답 등)을 캐시에서 보지 않게 한다
        settings.get()
                .invalidate();
        AdminLink link = invite(roleId);
        TestAuthenticator authenticator = new TestAuthenticator();
        int status = newBrowser().setUp(link.token(), authenticator, "테스트 패스키");
        if (status != 200) {
            throw new IllegalStateException("테스트 계정의 패스키 등록이 거부됐습니다: 상태 코드 " + status);
        }
        return new TestAdmin(link.adminUserId(), link.username(), roleId, authenticator);
    }

    /**
     * 그 역할의 계정을 초대만 한다(설정 대기 상태). 돌려준 링크의 토큰으로 설정 흐름을 테스트한다.
     */
    public AdminLink invite(long roleId) {
        String username = "tester-" + nextSuffix();
        AdminLink link = accounts.invite(new AdminAccountDraft(username, "테스트 " + username, username + "@example.org",
                roleId, null), REASON);
        // 링크의 토큰은 로그에 나오면 안 된다(로그 전체 누출 검사).
        LogLeakMarkers.register(link.token());
        return link;
    }

    private String nextSuffix() {
        return sequence.incrementAndGet() + "-" + UUID.randomUUID()
                .toString()
                .substring(0, 8);
    }
}
