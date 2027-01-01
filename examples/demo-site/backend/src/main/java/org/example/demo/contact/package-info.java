/**
 * 문의하기({@code /contact}): 공개 폼 {@code contact}의 정의와 그 화면의 첫 HTML. 제출 API, 동의 검사, 접수 기록, 관리자 메뉴({@code form-contact}),
 * 열람 기록, 파기는 코어가 한다({@code docs/recipes/public-screen.md} "공개 폼").
 *
 * <p>
 * 새 공개 폼(상담 신청, 참가 신청 등)은 이 패키지를 복사해 폼 이름과 항목, 문구를 바꾼다. 개인정보를 받는 쓰기 API는 직접 만들지 않는다. 저장하지 않는 계산이나 개인정보가 없는 투표는
 * {@code estimatesheet}·{@code helpfulvote} 패키지가 견본이다.
 */
@NullMarked
package org.example.demo.contact;

import org.jspecify.annotations.NullMarked;
