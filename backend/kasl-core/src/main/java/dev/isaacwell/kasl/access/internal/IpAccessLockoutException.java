package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.access.IpAccessVerdict;
import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 저장하면 지금 접속한 IP가 관리자 영역에서 막히는 변경이라 거부한다(409 {@code ip-self-lockout}).
 *
 * <p>
 * 입력값의 모양이 틀린 것이 아니라 "지금 접속한 곳"이라는 상태와 부딪히는 것이므로 400이 아니라 409다. 화면은 이 {@code code}를 보고 "지금 IP를 해당 허용 목록에 먼저 넣으세요"를
 * 안내한다.
 */
public class IpAccessLockoutException extends ApiException {

    /** 응답의 {@code code}. */
    public static final String CODE = "ip-self-lockout";

    private static final long serialVersionUID = 1L;

    private final IpAccessVerdict verdict;

    /**
     * @param verdict
     *            변경을 적용했을 때 지금 IP가 받을 판정
     * @param ip
     *            지금 접속한 IP
     */
    public IpAccessLockoutException(IpAccessVerdict verdict, String ip) {
        super(HttpStatus.CONFLICT, CODE, "kasl.access.error.self-lockout." + verdict.name(), ip);
        this.verdict = verdict;
    }

    /**
     * 변경을 적용했을 때 지금 IP가 받을 판정.
     */
    public IpAccessVerdict verdict() {
        return verdict;
    }
}
