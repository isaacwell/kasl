package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TermsAgreementRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 바뀐 이용약관에 아직 동의하지 않은 회원의 {@code /api/member/**} 요청을 컨트롤러에 닿기 전에 막는다(403 {@code terms-agreement-required}).
 *
 * <p>
 * {@link CurrentMember#whileTermsUnagreed()}를 붙인 인자가 있는 메소드만 연다. 회원 인자를 받지 않는 메소드도 막힌다: 회원 전용 글의 목록처럼 누구인지 쓰지 않는 주소를
 * 만들고 표시를 빠뜨려도 열리지 않게 인자를 채울 때가 아니라 여기서 본다. 본문 검증과 파일 받기보다 먼저 막는 효과도 있다.
 */
public final class MemberTermsInterceptor implements HandlerInterceptor {

    /** 이 검사를 거는 주소. */
    public static final String PATTERN = "/api/member/**";

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (MemberSessions.unagreed(request) != null && !open(handler)) {
            throw new TermsAgreementRequiredException();
        }
        return true;
    }

    private static boolean open(Object handler) {
        return handler instanceof HandlerMethod method && Arrays.stream(method.getMethodParameters())
                .anyMatch(CurrentMemberArgumentResolver::openWhileUnagreed);
    }
}
