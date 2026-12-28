package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.AdminApiDeclarations;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 보안 구성이 코어의 규칙에서 벗어나지 않았는지 시작할 때 확인한다. 어긋나면 앱이 시작하지 않는다.
 *
 * <ul>
 * <li>{@code SecurityFilterChain}은 코어가 만든 하나뿐이어야 한다. 사이트가 자기 체인이나 {@code WebSecurityCustomizer}(검사 제외 경로)를 두면 기본 차단이
 * 뚫린다.
 * <li>모든 관리자 API에 권한 선언이 있어야 하고, API 핸들러가 경로 규칙을 지켜야 한다({@link AdminApiDeclarations}). 권한 선언의 메뉴 키와 동작은 등록된 관리자 메뉴에 있어야
 * 한다.
 * </ul>
 */
public final class SecurityStartupValidator implements SmartInitializingSingleton {

    private final ObjectProvider<SecurityFilterChain> filterChains;

    private final ObjectProvider<WebSecurityCustomizer> webSecurityCustomizers;

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    private final PublicEndpointRegistry registry;

    private final Supplier<@Nullable Map<String, Set<PermissionAction>>> menus;

    /**
     * @param filterChains
     *            등록된 필터 체인
     * @param webSecurityCustomizers
     *            등록된 웹 보안 설정
     * @param handlerMappings
     *            앱의 핸들러 목록
     * @param registry
     *            예외 목록
     * @param menus
     *            등록된 관리자 메뉴의 키와 동작. 관리자 인증이 없는 구성이면 {@code null}을 준다(메뉴 키를 비교하지 않는다)
     */
    public SecurityStartupValidator(ObjectProvider<SecurityFilterChain> filterChains,
            ObjectProvider<WebSecurityCustomizer> webSecurityCustomizers,
            ObjectProvider<RequestMappingHandlerMapping> handlerMappings, PublicEndpointRegistry registry,
            Supplier<@Nullable Map<String, Set<PermissionAction>>> menus) {
        this.filterChains = filterChains;
        this.webSecurityCustomizers = webSecurityCustomizers;
        this.handlerMappings = handlerMappings;
        this.registry = registry;
        this.menus = menus;
    }

    @Override
    public void afterSingletonsInstantiated() {
        long chains = filterChains.stream()
                .count();
        if (chains != 1) {
            throw new IllegalStateException("SecurityFilterChain은 코어가 만든 하나만 있어야 하는데 " + chains
                    + "개입니다. 사이트에는 보안 설정 클래스를 두지 않습니다");
        }
        if (webSecurityCustomizers.stream()
                .findAny()
                .isPresent()) {
            throw new IllegalStateException(
                    "WebSecurityCustomizer 빈이 있습니다. 보안 검사에서 경로를 빼는 설정은 둘 수 없습니다");
        }
        Map<String, Set<PermissionAction>> registeredMenus = menus.get();
        List<String> violations = handlerMappings.stream()
                .flatMap(mapping -> AdminApiDeclarations.findViolations(mapping, registry, registeredMenus)
                        .stream())
                .toList();
        if (!violations.isEmpty()) {
            throw new IllegalStateException("API 핸들러가 경로 규칙이나 권한 선언 규칙을 어겼습니다:\n  " + String.join("\n  ", violations));
        }
    }
}
