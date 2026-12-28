package dev.isaacwell.kasl.auth.internal;

import java.time.Instant;

/**
 * 보낼 이메일 확인 메일의 값. 링크에 토큰 원문이 있으므로 받은 쪽이 바로 메일로 보내고 버린다.
 *
 * @param username
 *            아이디
 * @param address
 *            확인할 주소(메일을 받을 곳)
 * @param token
 *            토큰 원문. 메일을 보내지 못하면 이 토큰만 버린다
 * @param url
 *            확인 링크
 * @param expiresAt
 *            링크의 기한
 */
public record EmailVerification(String username, String address, String token, String url, Instant expiresAt) {

    /**
     * 토큰과 링크, 주소가 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "EmailVerification[token=****, url=****, expiresAt=" + expiresAt + "]";
    }
}
