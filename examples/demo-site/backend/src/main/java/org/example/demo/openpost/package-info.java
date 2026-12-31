/**
 * 회원 이야기 견본: 회원이 작성하고 <b>로그인하지 않은 방문자도 열람하는</b> 글({@code docs/recipes/member-writing.md} "비회원에게 공개하는 회원 글"). 회원만 열람하는
 * 글의 견본은 {@code memberpost}다.
 *
 * <ul>
 * <li>공개 범위: {@code ContentVisibility.publicContent()}. 읽기는 {@code /api/public/**}, 작성과 내 글은 {@code /api/member/**}다.
 * <li>파일의 공개 상태: 글을 숨기거나 다시 공개하는 모든 경로가 {@code StoredFiles.setOwnerVisibility}를
 * 호출한다({@code OpenPostService.syncFiles}). 빠뜨리면 글은 숨겨져도 이미지 주소는 계속 열린다. {@code MemberPublicContentContractTest}가 확인한다.
 * <li>숨긴 글: 목록과 상세에 자리만 남기고, RSS와 sitemap에서 제외하고, 첫 HTML은 색인하지 않게 한다.
 * <li>작성자의 화면: 조치 내역({@code ReportLookup.authorMeasures})과 의견 제출, 확인하지 않은 조치의 표시({@code ReportMeasureContext}).
 * <li>대표 이미지: {@code MemberImages}.
 * <li>탈퇴 안내: 남긴 글을 탈퇴한 뒤에도 누구나 열람할 수 있다는 것({@code MemberContentHandler.withdrawalNotices}).
 * </ul>
 */
@NullMarked
package org.example.demo.openpost;

import org.jspecify.annotations.NullMarked;
