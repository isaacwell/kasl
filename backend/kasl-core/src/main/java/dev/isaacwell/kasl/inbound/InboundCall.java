package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 외부 서버가 호출하는 주소. {@code /api/inbound/} 아래의 {@code @PostMapping} 하나에 붙인다. 사이트와 선택 모듈이 같은 방식으로 선언한다.
 *
 * <pre>
 * &#64;InboundCall(caller = "partner", verifier = PartnerVerifier.class, limit = 600)
 * &#64;PostMapping("/api/inbound/partner-visits")
 * void receive(InboundMessage message) { … }
 * </pre>
 *
 * <p>
 * 처리 메소드는 {@link InboundVerifier}가 확인한 {@link InboundMessage}만 받고, 코어가 시작한 트랜잭션 안에서 실행된다. 같은 이벤트를 다시 받으면 실행하지 않고 성공으로
 * 답한다. 처리 중에 예외가 발생하면 이벤트의 기록과 DB 변경을 함께 취소하고 500으로 답해, 보낸 쪽이 다시 보내면 처음부터 처리한다. 메일 발송과 다른 서버의 호출은 취소할 수 없으므로 처리 메소드에서
 * 바로 하지 않고 발송 대기({@code MailOutbox})나 자기 테이블에 기록한 뒤 커밋된 다음에 실행한다.
 *
 * <p>
 * 코어가 언제나 적용하는 것은 아래와 같고 비활성화할 수 없다.
 * <ul>
 * <li>{@code Content-Length}가 있어야 하고(411), {@link #maxBodyKb}를 넘으면 413, 압축한 본문과 multipart는 415.
 * <li>확인에 실패한 요청은 IP마다 1분 {@value SecurityBaseline#INBOUND_FAILURES_PER_MINUTE}회까지, 확인한 요청은 호출자마다 {@link #limit}까지. 넘으면
 * 429와 {@code Retry-After}.
 * <li>쿠키와 세션을 읽거나 만들지 않는다. 언제나 로그인하지 않은 상태로 실행한다.
 * <li>회원만 보는 글의 테이블을 읽지 못한다.
 * <li>본문, 서명, 비밀 값을 로그에 남기지 않는다.
 * </ul>
 *
 * <p>
 * 규칙에 어긋난 선언이 있으면 앱이 시작하지 않는다: 주소는 소문자, 숫자, {@code -}로만 이루어지고(경로 변수와 쿼리는 접속 기록에 남으므로 받지 않는다), 처리 메소드는 {@code void}이며
 * {@link InboundMessage} 하나만 받고, 트랜잭션을 따로 선언하지 않는다.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface InboundCall {

    /**
     * 호출자의 이름. 소문자와 숫자 30자 이하이고 주소마다 달라야 한다. 비밀 값의 설정 이름({@code kasl.inbound.callers.<이름>.secret}), 횟수의 집계, 중복의 확인에
     * 사용한다. 한 업체가 통지를 여러 종류 보내면 주소 하나로 받아 본문으로 구분한다.
     */
    String caller();

    /**
     * 보낸 쪽을 확인하는 구현. 이 형식의 빈이 하나 있어야 한다. 인터페이스를 지정하면 그것을 구현한 빈으로 업체를 교체할 수 있다.
     */
    Class<? extends InboundVerifier> verifier();

    /**
     * {@link #windowMinutes} 동안 이 호출자에게 허용하는 횟수. 1부터 {@value SecurityBaseline#INBOUND_MAX_LIMIT}까지. 업체의 조회 API로 확인하는
     * 방식({@link InboundScheme#lookup})에서는 조회 횟수의 상한이기도 하므로 업체의 호출 한도보다 작게 정한다.
     */
    int limit();

    /**
     * 횟수를 집계하는 시간(분). 1부터 {@value SecurityBaseline#INBOUND_MAX_WINDOW_MINUTES}까지.
     */
    int windowMinutes() default 1;

    /**
     * 본문의 최대 크기(KB). 1부터 {@value SecurityBaseline#INBOUND_MAX_BODY_KB}까지.
     */
    int maxBodyKb() default 64;
}
