package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * "개인정보 처리" 메뉴의 조회·내려받기 API를 가려내고, 그 응답에서 정보주체 참조를 읽을 수 있는지 검사한다.
 *
 * <p>
 * 열람 기록의 대상은 다음 API다.
 *
 * <ul>
 * <li>{@code @RequiresPermission}의 동작이 {@code VIEW}나 {@code EXPORT}이고 그 메뉴가 개인정보 처리 메뉴인 API
 * <li>{@link PersonalDataMenu}를 붙인 API(메뉴가 경로 변수로 정해지는 경우, 메뉴가 없는 최고관리자 기능의 개인정보 화면)
 * </ul>
 *
 * <p>
 * 대상 API의 응답은 {@link PersonalDataView}(목록은 {@code PageResponse}·{@code Collection}의 항목), 내려받기는
 * {@link PersonalDataExport}여야 한다. 아니면 코어가 정보주체를 읽을 수 없어 열람 기록이 남지 않는다. 코어는 시작할 때 이 검사를 돌려 어긋난 API가 있으면 시작하지 않고,
 * {@code kasl-test}의 {@code PersonalDataAccessRecordTest}가 같은 검사를 테스트에서 부른다. 개인정보가 없는 응답은 {@link NotPersonalData}로 뺀다.
 */
@ModuleApi
public final class PersonalDataApis {

    private static final String ADMIN_API = "/api/admin";

    private static final Pattern VARIABLE = Pattern.compile("\\{([^}]+)\\}");

    private PersonalDataApis() {
    }

    /**
     * 핸들러가 열람 기록의 후보인지. 메뉴가 실제로 개인정보 처리 메뉴인지는 {@link Rule#menu(Map)}로 메뉴 키를 정한 뒤 {@link AdminMenus}에서 확인한다.
     *
     * @return 후보가 아니면 빈 값
     */
    public static Optional<Rule> resolve(Method method, Class<?> beanType) {
        if (AnnotatedElementUtils.hasAnnotation(method, NotPersonalData.class)) {
            return Optional.empty();
        }
        PersonalDataMenu marked = AnnotatedElementUtils.findMergedAnnotation(method, PersonalDataMenu.class);
        if (marked != null) {
            return Optional.of(new Rule(marked.value(), marked.action(), marked.superAdminScreen(),
                    marked.auditTarget()));
        }
        RequiresPermission permission = AnnotatedElementUtils.findMergedAnnotation(method, RequiresPermission.class);
        if (permission == null) {
            permission = AnnotatedElementUtils.findMergedAnnotation(beanType, RequiresPermission.class);
        }
        if (permission == null) {
            return Optional.empty();
        }
        if (permission.action() != PermissionAction.VIEW && permission.action() != PermissionAction.EXPORT) {
            return Optional.empty();
        }
        return Optional.of(new Rule(permission.menu(), permission.action(), false, ""));
    }

    /**
     * 열람 기록의 대상인데 응답 타입이 맞지 않는 핸들러를 찾는다.
     *
     * @param mapping
     *            앱의 핸들러 목록
     * @param menus
     *            등록된 메뉴
     * @return 위반을 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> findViolations(RequestMappingHandlerMapping mapping, AdminMenus menus) {
        List<String> violations = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mapping.getHandlerMethods()
                .entrySet()) {
            HandlerMethod handler = entry.getValue();
            boolean admin = entry.getKey()
                    .getPatternValues()
                    .stream()
                    .anyMatch(pattern -> pattern.equals(ADMIN_API) || pattern.startsWith(ADMIN_API + "/"));
            if (!admin) {
                continue;
            }
            Optional<Rule> rule = resolve(handler.getMethod(), handler.getBeanType());
            if (rule.isEmpty() || !mayBePersonal(rule.get(), menus)) {
                continue;
            }
            String problem = checkReturnType(handler, rule.get());
            if (problem != null) {
                violations.add(entry.getKey()
                        .getPatternValues() + " "
                        + handler.getBeanType()
                                .getSimpleName()
                        + "#" + handler.getMethod()
                                .getName()
                        + ": " + problem);
            }
        }
        return violations.stream()
                .sorted()
                .toList();
    }

    /** 메뉴 키가 고정돼 있으면 등록 정보로 판단한다. 경로 변수가 든 메뉴는 시작할 때 키를 알 수 없으므로 개인정보 처리 메뉴일 수 있다고 본다. */
    private static boolean mayBePersonal(Rule rule, AdminMenus menus) {
        if (rule.superAdminScreen()) {
            return true;
        }
        if (rule.template()
                .contains("{")) {
            return true;
        }
        return menus.find(rule.template())
                .map(AdminMenu::personalData)
                .orElse(false);
    }

    private static @Nullable String checkReturnType(HandlerMethod handler, Rule rule) {
        ResolvableType type = ResolvableType.forMethodReturnType(handler.getMethod());
        if (ResponseEntity.class.isAssignableFrom(type.toClass())) {
            type = type.as(ResponseEntity.class)
                    .getGeneric(0);
        }
        Class<?> raw = type.toClass();
        if (rule.action() == PermissionAction.EXPORT) {
            return PersonalDataExport.class.isAssignableFrom(raw)
                    ? null
                    : "개인정보 처리 메뉴의 내려받기 API는 PersonalDataExport를 반환해야 합니다(사유와 정보주체가 감사 로그에 남습니다)";
        }
        if (raw == void.class || raw == Void.class) {
            return null;
        }
        if (PageResponse.class.isAssignableFrom(raw)) {
            raw = type.as(PageResponse.class)
                    .getGeneric(0)
                    .toClass();
        } else if (Collection.class.isAssignableFrom(raw)) {
            raw = type.as(Collection.class)
                    .getGeneric(0)
                    .toClass();
        }
        return PersonalDataView.class.isAssignableFrom(raw)
                ? null
                : "개인정보 처리 메뉴의 조회 API는 응답(목록이면 항목)이 PersonalDataView를 구현해야 합니다. "
                        + "개인정보가 없는 응답이면 @NotPersonalData를 붙이세요: " + raw.getSimpleName();
    }

    /**
     * 열람 기록 후보 하나.
     *
     * @param template
     *            메뉴 키. 경로 변수 자리(<code>{이름}</code>)가 있을 수 있다
     * @param action
     *            {@code VIEW} 또는 {@code EXPORT}
     * @param superAdminScreen
     *            메뉴가 아닌 최고관리자 기능의 개인정보 화면(메뉴 등록을 보지 않고 늘 기록한다)
     * @param auditTarget
     *            감사 기록의 대상 종류. 메뉴 키를 그대로 남기면 빈 글자
     */
    public record Rule(String template, PermissionAction action, boolean superAdminScreen, String auditTarget) {

        /** 감사 기록에 남길 대상의 종류: 따로 정하지 않았으면 메뉴 키다. */
        public String targetType(String menuKey) {
            return auditTarget.isEmpty() ? menuKey : auditTarget;
        }

        /**
         * 정해진 메뉴 키가 개인정보 처리 화면인지: 최고관리자 기능의 화면이면 늘, 아니면 등록된 메뉴의 표시로 판단한다.
         */
        public boolean personal(String menuKey, AdminMenus menus) {
            return superAdminScreen || menus.find(menuKey)
                    .map(AdminMenu::personalData)
                    .orElse(false);
        }

        /**
         * 경로 변수 값을 채운 메뉴 키.
         *
         * @throws IllegalStateException
         *             자리에 맞는 경로 변수가 없을 때
         */
        public String menu(Map<String, String> pathVariables) {
            Matcher matcher = VARIABLE.matcher(template);
            StringBuilder menu = new StringBuilder();
            while (matcher.find()) {
                String value = pathVariables.get(matcher.group(1));
                if (value == null) {
                    throw new IllegalStateException("@PersonalDataMenu의 자리에 맞는 경로 변수가 없습니다: " + template);
                }
                matcher.appendReplacement(menu, Matcher.quoteReplacement(value));
            }
            matcher.appendTail(menu);
            return menu.toString();
        }
    }
}
