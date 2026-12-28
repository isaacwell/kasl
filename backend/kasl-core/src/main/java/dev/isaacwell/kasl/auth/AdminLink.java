package dev.isaacwell.kasl.auth;

import java.time.Instant;

/**
 * 발급한 링크(초대, 재설정). 토큰 원문은 여기에만 있고 DB에는 해시만 남는다.
 *
 * <p>
 * 받은 쪽이 바로 전달하고 버린다: 메일로 보내거나(초대) 터미널에 출력한다(서버 명령). 로그, 감사 로그, 발송 대기 테이블에 넣지 않는다.
 *
 * @param adminUserId
 *            계정 id
 * @param username
 *            아이디
 * @param kind
 *            링크의 종류
 * @param token
 *            토큰 원문
 * @param url
 *            링크({@code <사이트 주소><관리자 주소>/setup#<토큰>})
 * @param expiresAt
 *            기한
 */
public record AdminLink(long adminUserId, String username, AdminTokenKind kind, String token, String url,
        Instant expiresAt) {

    /**
     * 토큰과 링크가 로그에 찍히지 않게 가린다.
     */
    @Override
    public String toString() {
        return "AdminLink[adminUserId=" + adminUserId + ", kind=" + kind + ", token=****, expiresAt=" + expiresAt
                + "]";
    }
}
