package dev.isaacwell.kasl.member;

import java.time.Instant;
import java.util.Optional;

/**
 * 사이트의 기능이 회원 번호로 회원의 정보를 묻는 자리. 회원 모듈이 빈으로 내놓는다. {@code kasl.member} 테이블을 직접 읽는 대신
 * 쓴다({@code docs/recipes/member-mail.md}).
 *
 * <p>
 * <b>지금 쓸 수 있는 계정(활성)만 답한다.</b> 정지된 회원, 가입 승인을 기다리는 회원, 보호자 동의가 필요한 회원, 탈퇴했거나 없는 회원은 모두 비어 있고, 어느 까닭인지는 알리지 않는다. 부른 쪽은
 * 비어 있으면 보내지 않거나 허용하지 않는다.
 *
 * <p>
 * 부를 때마다 DB의 지금 값을 읽는다. 트랜잭션 안에서 불러도 된다.
 */
public interface MemberLookup {

    /**
     * 회원에게 알림 메일을 보낼 주소와 언어.
     *
     * @param memberId
     *            회원의 id
     * @return 활성 회원이 아니면 비어 있다
     */
    Optional<MemberContact> contact(long memberId);

    /**
     * 회원이 가입한 시각. 관리자의 승인을 받아 가입하는 사이트({@code kasl.member.signup-mode: approval})에서는 승인한 시각이 아니라 가입을 신청한 시각이다.
     *
     * @param memberId
     *            회원의 id
     * @return 활성 회원이 아니면 비어 있다
     */
    Optional<Instant> joinedAt(long memberId);
}
