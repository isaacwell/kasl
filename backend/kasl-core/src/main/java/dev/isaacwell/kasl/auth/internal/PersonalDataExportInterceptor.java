package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.PersonalDataApis;
import dev.isaacwell.kasl.auth.PersonalDataApis.Rule;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * "개인정보 처리" 메뉴의 내려받기는 사유가 없으면 핸들러에 닿기 전에 거부한다 (안전성 확보조치 기준 제8조 ②·제12조).
 *
 * <p>
 * 사유는 요청 인자 {@code reason}으로 받는다(주소의 쿼리나 폼 값). 권한 검사({@code PermissionInterceptor}) 뒤에 돈다: 권한 없는 계정에는 사유를 묻기 전에 403이다.
 * 받은 사유는 {@link PersonalDataAccessAdvice}가 응답 직전에 감사 로그에 남긴다.
 */
public final class PersonalDataExportInterceptor implements HandlerInterceptor {

    /** 사유의 글자 수 상한. */
    static final int MAX_REASON_LENGTH = 500;

    private final AdminMenus menus;

    /**
     * @param menus
     *            등록된 메뉴
     */
    public PersonalDataExportInterceptor(AdminMenus menus) {
        this.menus = menus;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Optional<Rule> rule = PersonalDataApis.resolve(handlerMethod.getMethod(), handlerMethod.getBeanType());
        if (rule.isEmpty() || rule.get()
                .action() != PermissionAction.EXPORT) {
            return true;
        }
        String menuKey = rule.get()
                .menu(PersonalDataAccessAdvice.pathVariables(request));
        if (!rule.get()
                .personal(menuKey, menus)) {
            return true;
        }
        String reason = request.getParameter(PersonalDataAccessAdvice.REASON_PARAMETER);
        if (reason == null || reason.isBlank()) {
            throw InvalidInputException.of(PersonalDataAccessAdvice.REASON_PARAMETER,
                    "kasl.audit.error.export-reason-required");
        }
        if (reason.strip()
                .length() > MAX_REASON_LENGTH) {
            throw InvalidInputException.of(PersonalDataAccessAdvice.REASON_PARAMETER,
                    "kasl.audit.error.export-reason-too-long", MAX_REASON_LENGTH);
        }
        return true;
    }
}
