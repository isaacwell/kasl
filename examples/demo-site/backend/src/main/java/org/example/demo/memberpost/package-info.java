/**
 * 회원 글 견본(회원 공개 콘텐츠의 견본): 로그인한 회원만 읽고 쓰는 글. 회원 모듈의 연결 지점을 한곳에서 보여 준다 ({@code docs/recipes/modules.md} "회원만 보는 콘텐츠").
 *
 * <ul>
 * <li>작성자 연결: 글의 {@code member_id}가 {@code kasl.member (id)}를 참조한다.
 * <li>탈퇴 처리: {@code MemberContentHandler}(남기기는 작성자만 비우고, 삭제는 바로 빼고 야간에 내용과 파일을 지운다).
 * <li>"보호자 동의 필요" 회원의 글 가리기:
 * {@code MemberContentHandler.hideAuthorContent}·{@code showAuthorContent}({@code author_hidden} 표시. 목록·상세에서 빼고 보관만
 * 한다).
 * <li>회원 공개: API는 {@code /api/member/**}(로그인 필수, 캐시 없음), 첫 HTML과 sitemap에는 내용이 없다({@code MemberOnlyPages}), 이미지는 서명된 임시
 * 주소.
 * <li>바뀐 이용약관에 아직 동의하지 않은 회원: 내 글만 보고({@code /mine}) 지울 수 있다({@code whileTermsUnagreed}).
 * <li>회원 업로드: 회원이 올린 이미지만 붙일 수 있다({@code MemberUploads.requireLinkable}).
 * <li>신고: {@code ReportTarget}. 조치한 글은 목록에 자리를 남기고 조치한 사실({@code measure})만 알린다(정보통신망법 제44조의2 ②의 공시 견본).
 * </ul>
 */
@NullMarked
package org.example.demo.memberpost;

import org.jspecify.annotations.NullMarked;
