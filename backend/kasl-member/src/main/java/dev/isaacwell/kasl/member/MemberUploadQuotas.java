package dev.isaacwell.kasl.member;

import java.util.Optional;

/**
 * 회원이 올린 파일의 용량을 단체 같은 범위로 집계하는 사이트의 확장 지점. 빈으로 등록한다. 등록하지 않은 사이트에서는 회원 본인의 범위만 사용할 수 있고 다른 범위의 요청은 403이다.
 *
 * <pre>
 * &#64;Bean
 * MemberUploadQuotas clubUploadQuotas(ClubMembers clubMembers) {
 *     return (member, scope) -&gt; scope.type()
 *             .equals("club") &amp;&amp; clubMembers.isManager(scope.id(), member.id())
 *                     ? Optional.of(new MemberUploadAllowance(scope, DataSize.ofGigabytes(1)))
 *                     : Optional.empty();
 * }
 * </pre>
 *
 * <p>
 * <b>범위의 번호는 회원이 보낸 값이다.</b> 그 회원이 그 단체의 파일을 올려도 되는 사람인지 반드시 확인한다. 확인하지 않으면 아무 회원이나 남의 단체의 용량을 채울 수 있다.
 */
@FunctionalInterface
public interface MemberUploadQuotas {

    /**
     * 이 회원이 이 범위에 올릴 수 있으면 집계 대상과 한도. 올릴 때와 사용량을 조회할 때 호출된다. 회원 본인의 범위는 묻지 않는다({@code kasl.member.upload.quota}를 적용한다).
     *
     * @param member
     *            올리는 회원
     * @param scope
     *            요청한 범위. 회원 본인이 아니다
     * @return 올릴 수 없으면 빈 값. 없는 단체와 권한이 없는 단체를 구분하지 않고 403으로 답한다
     */
    Optional<MemberUploadAllowance> allowance(MemberPrincipal member, MemberUploadScope scope);
}
