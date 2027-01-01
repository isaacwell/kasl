package dev.isaacwell.kasl.member;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * 사이트의 기능이 회원 번호로 회원의 정보를 묻는 자리. 회원 모듈이 빈으로 내놓는다. {@code kasl.member} 테이블을 직접 읽는 대신
 * 쓴다({@code docs/recipes/member-mail.md}).
 *
 * <p>
 * <b>{@link #contact}와 {@link #joinedAt}은 지금 쓸 수 있는 계정(활성)만 답한다.</b> 정지된 회원, 가입 승인을 기다리는 회원, 보호자 동의가 필요한 회원, 탈퇴했거나 없는
 * 회원은 모두 비어 있고, 어느 까닭인지는 알리지 않는다. 부른 쪽은 비어 있으면 보내지 않거나 허용하지 않는다. 화면에 작성자를 보이는 {@link #nicknames}만 탈퇴하지 않은 회원을 모두 답한다.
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

    /**
     * 여러 회원의 지금 닉네임. 회원의 글과 댓글에 작성자의 이름을 보일 때 쓴다.
     *
     * <p>
     * 사이트의 테이블에는 닉네임을 저장하지 않고 회원 번호만 저장한 뒤, 목록을 그릴 때마다 그 목록의 회원 번호를 모아 한 번에 묻는다. 닉네임을 저장해 두면 회원이 닉네임을 바꾼 뒤에도 옛 닉네임(실명일
     * 수 있다)이 옛 글에 계속 보이고, 다른 회원이 그 닉네임을 쓰면 그 사람의 글처럼 보인다.
     *
     * <p>
     * 정지된 회원도 결과에 있다: 정지해도 이미 공개한 글의 작성자는 바뀌지 않는다. 보호자 동의가 필요한 회원의 글을 가리는 것은 닉네임이 아니라 {@link MemberContentHandler}의
     * {@code hideAuthorContent}가 한다.
     *
     * @param memberIds
     *            회원의 id. 겹치는 것이 있어도 된다. 한 화면에 보이는 만큼만 묻는다
     * @return 회원의 id와 지금 닉네임. 탈퇴했거나 없는 회원은 들어 있지 않다("탈퇴한 회원"처럼 보인다). 고칠 수 없는 {@code Map}이다
     */
    Map<Long, String> nicknames(Collection<Long> memberIds);
}
