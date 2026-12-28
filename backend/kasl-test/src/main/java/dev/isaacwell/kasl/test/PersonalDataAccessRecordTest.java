package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.PersonalDataApis;
import dev.isaacwell.kasl.auth.PersonalDataApis.Rule;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 개인정보 열람 기록의 누락 검사 ({@code docs/recipes/README.md} "테스트").
 *
 * <p>
 * "개인정보 처리" 메뉴({@code AdminMenu.withPersonalData()})의 조회 API가 ① 정보주체 참조를 내놓는 응답({@code PersonalDataView})을 쓰는지 ② 실제로
 * 부르면 감사 로그에 열람 기록이 한 행 남는지 확인한다. 새 API를 추가하면 자동으로 검사 대상에 들어간다. 사이트는 상속만 하면 된다.
 *
 * <pre>
 * &#64;KaslIntegrationTest
 * class PersonalDataRecordTest extends PersonalDataAccessRecordTest {
 * }
 * </pre>
 *
 * <p>
 * ②는 경로 변수가 없는 GET API(목록)를 최고관리자로 불러 본다. 메뉴가 경로 변수로 정해지는 API({@code @PersonalDataMenu})와 상세 API는 대상 데이터가 있어야 해서 기능의
 * 테스트가 본다.
 */
public abstract class PersonalDataAccessRecordTest {

    private static final String ADMIN_API = "/api/admin";

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AdminTestClient admins;

    /**
     * ②에서 뺄 주소(경로 패턴). 꼭 필요한 요청 인자가 있어 그냥 부르면 400인 API 등. 빼는 이유를 테스트에 적어 둔다.
     */
    protected Set<String> excludedPaths() {
        return Set.of();
    }

    @Test
    @DisplayName("개인정보 처리 메뉴의 조회·내려받기 API는 정보주체 참조를 내놓는 응답을 쓴다")
    void personalDataApis_responseTypes_exposeSubjectRefs() {
        // Given
        AdminMenus menus = applicationContext.getBean(AdminMenus.class);
        List<String> violations = new ArrayList<>();

        // When
        for (RequestMappingHandlerMapping mapping : applicationContext
                .getBeansOfType(RequestMappingHandlerMapping.class)
                .values()) {
            violations.addAll(PersonalDataApis.findViolations(mapping, menus));
        }

        // Then
        assertThat(violations).as("PersonalDataView를 구현하지 않은 개인정보 조회 API")
                .isEmpty();
    }

    @Test
    @DisplayName("개인정보 처리 메뉴의 목록 조회 API를 부르면 열람 기록이 요청마다 한 행 남는다")
    void personalDataListApis_whenCalled_recordAccess() {
        // Given
        AdminBrowser browser = admins.loginAsSuperAdmin();
        List<String> wrong = new ArrayList<>();

        // When
        for (String path : findListPaths()) {
            long before = accessRecordCount();
            MockHttpServletResponse response = browser.get(path);
            long recorded = accessRecordCount() - before;
            if (response.getStatus() != 200 || recorded != 1) {
                wrong.add("GET " + path + " → " + response.getStatus() + ", 열람 기록 " + recorded + "행");
            }
        }

        // Then
        assertThat(wrong).as("불렀는데 열람 기록이 한 행 남지 않은 개인정보 목록 API")
                .isEmpty();
    }

    /** 고정된 개인정보 처리 메뉴의, 경로 변수가 없는 GET 조회 API. */
    private List<String> findListPaths() {
        AdminMenus menus = applicationContext.getBean(AdminMenus.class);
        Set<String> excluded = excludedPaths();
        List<String> paths = new ArrayList<>();
        for (RequestMappingHandlerMapping mapping : applicationContext
                .getBeansOfType(RequestMappingHandlerMapping.class)
                .values()) {
            for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mapping.getHandlerMethods()
                    .entrySet()) {
                HandlerMethod handler = entry.getValue();
                Optional<Rule> rule = PersonalDataApis.resolve(handler.getMethod(), handler.getBeanType());
                if (rule.isEmpty() || rule.get()
                        .action() != PermissionAction.VIEW
                        || rule.get()
                                .template()
                                .contains("{")) {
                    continue;
                }
                boolean personal = menus.find(rule.get()
                        .template())
                        .map(menu -> menu.personalData())
                        .orElse(false);
                Set<RequestMethod> methods = entry.getKey()
                        .getMethodsCondition()
                        .getMethods();
                if (!personal || !methods.contains(RequestMethod.GET)) {
                    continue;
                }
                for (String pattern : entry.getKey()
                        .getPatternValues()) {
                    if (pattern.startsWith(ADMIN_API + "/") && !pattern.contains("{") && !excluded.contains(pattern)) {
                        paths.add(pattern);
                    }
                }
            }
        }
        return paths.stream()
                .sorted()
                .toList();
    }

    private static long accessRecordCount() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource())
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action LIKE 'personal-data.%'")
                .query(Long.class)
                .single();
    }
}
