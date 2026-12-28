package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 답변하는 폼(1:1 문의)이 회원을 아는 자리. 회원 모듈({@code kasl-member})이 빈으로 등록한다. 빈이 없으면(회원 모듈이 없는 사이트) 모든 문의가 비회원의 문의다.
 */
@ModuleApi
public interface FormMembers {

    /**
     * 이 요청을 보낸 브라우저에 로그인한 회원의 id. 로그인하지 않았으면 {@code null}.
     */
    @Nullable
    Long currentMemberId(HttpServletRequest request);

    /**
     * 답변 알림을 보낼 회원의 주소와 언어. 지금 쓰는 계정(활성)이 아니면 비어 있다: 그때는 비회원처럼 문의에 적은 주소로 링크를 보낸다.
     */
    Optional<Contact> contact(long memberId);

    /**
     * 회원의 연락처.
     *
     * @param email
     *            계정의 이메일 주소
     * @param locale
     *            회원이 고른 언어
     */
    record Contact(String email, Locale locale) {
    }
}
