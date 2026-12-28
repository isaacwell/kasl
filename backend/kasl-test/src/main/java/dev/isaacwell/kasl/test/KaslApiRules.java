package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.security.AdminApiDeclarations;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 사이트의 API 핸들러가 경로 규칙과 권한 선언 규칙을 지키는지 테스트에서 확인하는 도우미. 권한 선언의 메뉴 키와 동작이 등록된 관리자 메뉴에 있는지도 본다.
 *
 * <p>
 * 코어는 앱이 시작할 때 같은 검사를 하므로 어긴 앱은 뜨지도 않는다. 이 도우미는 사이트의 테스트가 규칙을 문서처럼 드러내고, 검사 결과를 문장으로 볼 수 있게 한다.
 *
 * <pre>
 * assertThat(KaslApiRules.findViolations(applicationContext)).isEmpty();
 * </pre>
 */
public final class KaslApiRules {

    private KaslApiRules() {
    }

    /**
     * 규칙을 어긴 핸들러를 설명하는 문장들. 없으면 빈 목록.
     *
     * @param context
     *            {@code @KaslIntegrationTest}가 띄운 앱 컨텍스트
     */
    public static List<String> findViolations(ApplicationContext context) {
        PublicEndpointRegistry registry = context.getBean(PublicEndpointRegistry.class);
        // 권한 선언의 메뉴 키와 동작도 등록된 관리자 메뉴와 비교한다
        Map<String, Set<PermissionAction>> menus = context.getBean(AdminMenus.class)
                .actionsByKey();
        List<String> violations = new ArrayList<>();
        for (RequestMappingHandlerMapping mapping : context.getBeansOfType(RequestMappingHandlerMapping.class)
                .values()) {
            violations.addAll(AdminApiDeclarations.findViolations(mapping, registry, menus));
        }
        return violations;
    }
}
