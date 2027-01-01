package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 로그인하지 않은 방문자가 부르는 사이트의 쓰기 API. {@code /api/public/site/} 아래의 {@code @PostMapping} 하나에 붙인다.
 *
 * <pre>
 * &#64;PublicWrite(kind = "estimate", limit = 5, windowMinutes = 10, dailyLimit = 30, data = PublicWriteData.NOT_STORED)
 * &#64;PostMapping("/api/public/site/estimates")
 * ResponseEntity&lt;byte[]&gt; estimate(@Valid @RequestBody EstimateRequest request) { … }
 * </pre>
 *
 * <p>
 * 코어가 요청마다 거는 것이고 끄는 방법은 없다.
 * <ul>
 * <li>CSRF 토큰. 화면은 {@code usePublicWrite}({@code @isaacwell/kasl/site})로 부른다.
 * <li>방문자 IP별(IPv6는 /64 대역) 횟수 제한 둘: 짧은 구간과 하루. 넘으면 429와 {@code Retry-After}.
 * <li>본문은 {@code application/json}만(415), {@code Content-Length}가 있어야 하고(411) {@link #maxBodyKb}를 넘으면 413.
 * <li>응답의 {@code Cache-Control: no-store}.
 * <li>회원만 보는 글의 테이블을 읽지 못한다(공개 API의 읽기와 같다).
 * </ul>
 *
 * <p>
 * 받는 값의 형식은 시작할 때 검사하고 어긋나면 앱이 시작하지 않는다: 본문은 {@code @Valid}가 붙은 record 하나이고, 글자 칸마다 {@code @Size(max)}가 있어야 하며, 요청 객체나
 * 방문자 IP, 로그인한 회원, 첨부 파일은 인자로 받지 않는다. {@link PublicWriteData#NO_PERSONAL_DATA}는 받을 수 있는 형식이 더 좁다.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicWrite {

    /**
     * 종류의 이름. 횟수를 이 이름으로 세므로 처리마다 다르게 적는다. 소문자, 숫자, {@code -}로 40자까지.
     */
    String kind();

    /**
     * {@link #windowMinutes} 동안 방문자 IP 하나에 허용하는 횟수. 한 사무실이나 학교의 여러 사람이 IP 하나를 함께 쓰므로 한 사람의 정상 사용보다 넉넉하게 정한다. 분당으로 고쳐
     * {@value SecurityBaseline#PUBLIC_WRITE_MAX_PER_MINUTE}회까지.
     */
    int limit();

    /**
     * 짧은 구간의 길이(분). 1부터 {@value SecurityBaseline#PUBLIC_WRITE_MAX_WINDOW_MINUTES}까지.
     */
    int windowMinutes();

    /**
     * 하루 동안 방문자 IP 하나에 허용하는 횟수. {@link #limit} 이상 {@value SecurityBaseline#PUBLIC_WRITE_MAX_DAILY} 이하.
     */
    int dailyLimit();

    /**
     * 받은 값을 어떻게 다루는지.
     */
    PublicWriteData data();

    /**
     * 본문의 최대 크기(KB). 1부터 {@value SecurityBaseline#PUBLIC_WRITE_MAX_BODY_KB}까지.
     */
    int maxBodyKb() default 16;
}
