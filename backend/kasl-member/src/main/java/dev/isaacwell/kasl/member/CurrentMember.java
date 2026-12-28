package dev.isaacwell.kasl.member;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 메소드의 인자로 지금 로그인한 회원({@link MemberPrincipal})을 받는다.
 *
 * <p>
 * {@code /api/member/**}는 회원 로그인이 필요하므로 인자가 비는 일이 없다. 그 밖의 주소(공개 API)에서 인자의 타입을 {@code @Nullable MemberPrincipal}로 두면
 * 로그인하지 않은 방문자에게는 {@code null}이 온다.
 *
 * <p>
 * 회원에게 불리하게 바뀐 이용약관에 아직 동의하지 않은 회원은 내 정보({@code /api/member/me/**})와 로그인 주소 밖에서는 로그인하지 않은 것으로 본다.
 * {@code /api/member/**}는 403 {@code terms-agreement-required}이고, 그 밖의 주소에서는 {@code null}이 온다. 그 회원에게도 열 주소에만
 * {@link #whileTermsUnagreed()}를 붙인다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentMember {

    /**
     * 바뀐 약관에 아직 동의하지 않은 회원도 부를 수 있는 주소. 자기 게시물을 보고 지우는 일과 내 정보의 설정을 보고 바꾸는 일에만 붙인다. 쓰기·고치기에는 붙이지 않는다. 다른 사람이 쓴 회원 전용
     * 내용을 돌려주는 주소에도 붙이지 않는다.
     */
    boolean whileTermsUnagreed() default false;
}
