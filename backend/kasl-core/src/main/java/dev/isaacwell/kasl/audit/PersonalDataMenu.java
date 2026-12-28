package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.security.PermissionAction;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 메뉴가 주소로 정해지는 관리자 API가 "개인정보 처리" 메뉴의 조회·내려받기임을 알린다.
 *
 * <p>
 * 보통의 API는 {@code @RequiresPermission(menu = …, action = VIEW)}의 메뉴로 코어가 알아서 판단하므로 이 애너테이션이 필요 없다. 공개 폼처럼 메뉴 키가 경로 변수로
 * 정해져 애너테이션에 고정된 메뉴를 적을 수 없는 API(권한 선언이 {@code @AuthenticatedOnly}이고 서비스가 권한을 직접 보는 API)와, 메뉴가 없는 최고관리자 기능의 개인정보
 * 화면({@link #superAdminScreen()}, 예: 계정 관리)에만 붙인다.
 *
 * <pre>
 * &#64;GetMapping("/api/admin/forms/{key}/submissions")
 * &#64;AuthenticatedOnly
 * &#64;PersonalDataMenu("form-{key}")
 * PageResponse&lt;FormSubmissionSummary&gt; list(…)
 * </pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ModuleApi
public @interface PersonalDataMenu {

    /**
     * 메뉴 키. <code>{이름}</code>은 같은 이름의 경로 변수 값으로 바뀐다. 그렇게 정해진 메뉴가 개인정보 처리 메뉴가 아니면 기록하지 않는다.
     */
    String value();

    /**
     * 수행 업무: 조회({@code VIEW}) 또는 내려받기({@code EXPORT}).
     */
    PermissionAction action() default PermissionAction.VIEW;

    /**
     * 메뉴가 아닌 최고관리자 기능(계정 관리 등)의 화면이면 {@code true}. 메뉴 등록을 보지 않고 늘 개인정보 처리 화면으로 기록한다. 이때 {@link #value()}는 감사 기록의 대상 종류가
     * 된다(예: {@code accounts}). 관리자의 이름·이메일도 개인정보이기 때문이다.
     */
    boolean superAdminScreen() default false;

    /**
     * 감사 기록의 대상 종류. 한 메뉴에 화면이 여럿이면 어느 화면을 열었는지 기록에서 구분되게 적는다(예: "신고 처리" 메뉴의 기관 요청). 비우면 메뉴 키를 남긴다. 권한과 기록 여부는
     * {@link #value()}의 메뉴로 정한다.
     */
    String auditTarget() default "";
}
