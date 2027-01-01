package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.inbound.internal.InboundCallAdvice;
import dev.isaacwell.kasl.inbound.internal.InboundCallRules;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints;
import dev.isaacwell.kasl.security.AdminApiDeclarations;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints.Declared;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.aopalliance.aop.Advice;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 보안 구성이 코어의 규칙에서 벗어나지 않았는지 시작할 때 확인한다. 어긋나면 앱이 시작하지 않는다.
 *
 * <ul>
 * <li>{@code SecurityFilterChain}은 코어가 만든 하나뿐이어야 한다. 사이트가 자기 체인이나 {@code WebSecurityCustomizer}(검사 제외 경로)를 두면 기본 차단이
 * 뚫린다.
 * <li>모든 관리자 API에 권한 선언이 있어야 하고, API 핸들러가 경로 규칙을 지켜야 한다({@link AdminApiDeclarations}). 권한 선언의 메뉴 키와 동작은 등록된 관리자 메뉴에 있어야
 * 한다.
 * <li>사이트의 비회원 쓰기 API({@link PublicWrite})는 규칙을 모두 지켰을 때만 열린다. 이 검사가 처리기 목록에서 모아 예외 목록에 넣으므로, 검사를 지나지 않고 열리는 길이 없다.
 * <li>외부 서버가 호출하는 주소({@code @InboundCall})도 같은 방식으로, 검증 구현과 비밀 값까지 확인한 뒤에 열린다.
 * </ul>
 */
public final class SecurityStartupValidator implements SmartInitializingSingleton {

    private final ObjectProvider<SecurityFilterChain> filterChains;

    private final ObjectProvider<WebSecurityCustomizer> webSecurityCustomizers;

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    private final PublicEndpointRegistry registry;

    private final PublicWriteEndpoints publicWrites;

    private final InboundEndpoints inboundCalls;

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
     * @param publicWrites
     *            사이트의 비회원 쓰기 API를 여는 곳
     * @param inboundCalls
     *            외부 서버가 호출하는 주소를 여는 곳
     * @param menus
     *            등록된 관리자 메뉴의 키와 동작. 관리자 인증이 없는 구성이면 {@code null}을 준다(메뉴 키를 비교하지 않는다)
     */
    public SecurityStartupValidator(ObjectProvider<SecurityFilterChain> filterChains,
            ObjectProvider<WebSecurityCustomizer> webSecurityCustomizers,
            ObjectProvider<RequestMappingHandlerMapping> handlerMappings, PublicEndpointRegistry registry,
            PublicWriteEndpoints publicWrites, InboundEndpoints inboundCalls,
            Supplier<@Nullable Map<String, Set<PermissionAction>>> menus) {
        this.filterChains = filterChains;
        this.webSecurityCustomizers = webSecurityCustomizers;
        this.handlerMappings = handlerMappings;
        this.registry = registry;
        this.publicWrites = publicWrites;
        this.inboundCalls = inboundCalls;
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
                    "WebSecurityCustomizer 빈이 있습니다. 보안 검사에서 경로를 제외하는 설정은 둘 수 없습니다");
        }
        Map<String, Set<PermissionAction>> registeredMenus = menus.get();
        List<String> violations = handlerMappings.stream()
                .flatMap(mapping -> AdminApiDeclarations.findViolations(mapping, registry, registeredMenus)
                        .stream())
                .toList();
        if (!violations.isEmpty()) {
            throw new IllegalStateException("API 핸들러가 경로 규칙이나 권한 선언 규칙을 어겼습니다:\n  " + String.join("\n  ", violations));
        }
        List<Declared> declared = new ArrayList<>();
        Map<String, HandlerMethod> inbound = new HashMap<>();
        handlerMappings.forEach(mapping -> {
            Map<RequestMappingInfo, HandlerMethod> handlers = mapping.getHandlerMethods();
            handlers.values()
                    .stream()
                    .filter(handler -> PublicWriteRules.declarationOf(handler) != null)
                    .forEach(handler -> requireAdvice(handler, PublicWriteAdvice.class));
            declared.addAll(PublicWriteRules.declarations(handlers));
            handlers.forEach((info, handler) -> {
                if (InboundCallRules.declarationOf(handler) != null) {
                    requireAdvice(handler, InboundCallAdvice.class);
                    info.getPatternValues()
                            .forEach(path -> inbound.put(path, handler));
                }
            });
        });
        publicWrites.open(declared);
        inboundCalls.open(inbound);
    }

    /** 감싸지 않은 처리기가 열리면 DB 쓰기를 막지 못하거나, 확인하지 않은 외부 서버의 요청을 처리한다. */
    private static void requireAdvice(HandlerMethod handler, Class<? extends Advice> advice) {
        Object bean = handler.createWithResolvedBean()
                .getBean();
        if (!(bean instanceof Advised advised) || Arrays.stream(advised.getAdvisors())
                .noneMatch(advisor -> advice.isInstance(advisor.getAdvice()))) {
            throw new IllegalStateException("로그인 없이 호출하는 처리기를 코어가 감싸지 못했습니다: " + handler.getBeanType()
                    .getName() + ". 컴포넌트 스캔으로 등록되는 보통의 @RestController 클래스로 두세요");
        }
    }
}
