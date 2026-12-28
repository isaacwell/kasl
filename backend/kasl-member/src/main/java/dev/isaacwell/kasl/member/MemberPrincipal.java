package dev.isaacwell.kasl.member;

import java.time.Instant;
import java.util.Locale;

/**
 * 지금 로그인한 회원. 컨트롤러가 {@link CurrentMember}로 받는다.
 *
 * <p>
 * 이메일 같은 개인정보는 담지 않는다. 필요한 기능이 회원 서비스에 따로 묻는다.
 *
 * @param id
 *            회원 id
 * @param nickname
 *            화면에 보이는 이름
 * @param locale
 *            회원이 고른 언어(메일의 언어)
 * @param sessionId
 *            이 요청의 회원 세션 id
 * @param idleExpiresAt
 *            더 활동이 없으면 세션이 끝나는 시각. 최대 유지 시간을 넘지 않는다
 * @param maxExpiresAt
 *            활동과 관계없이 세션이 끝나는 시각(세션을 연 때부터 최대 유지 시간)
 * @param keepLogin
 *            이 세션이 "로그인 유지"를 켠 기기의 것인지. 참이면 세션이 끝나도 다음 요청에서 새 세션이 열린다
 */
public record MemberPrincipal(long id, String nickname, Locale locale, long sessionId, Instant idleExpiresAt,
        Instant maxExpiresAt, boolean keepLogin) {
}
