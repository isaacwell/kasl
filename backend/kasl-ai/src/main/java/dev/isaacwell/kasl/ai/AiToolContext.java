package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 도구가 실행될 때의 상황.
 *
 * @param admin
 *            도구를 부른 관리자. 방문자 AI의 도구면 {@code null}. 서비스를 부를 때 이 관리자로 부른다(AI는 사용자보다 큰 권한을 갖지 않는다)
 * @param locale
 *            대화의 언어(방문자 AI는 사이트 언어, 관리자 챗봇은 한국어)
 * @param conversationId
 *            대화 식별자(임의 값). 감사 기록에 같이 남는다
 */
public record AiToolContext(@Nullable AdminPrincipal admin, Locale locale, String conversationId) {

    /** 관리자 도구가 쓰는 관리자. 방문자 대화에서 부르면 예외다. */
    public AdminPrincipal requireAdmin() {
        if (admin == null) {
            throw new IllegalStateException("관리자 도구를 방문자 대화에서 호출했습니다. 방문자 대화에는 관리자 정보가 없습니다");
        }
        return admin;
    }
}
