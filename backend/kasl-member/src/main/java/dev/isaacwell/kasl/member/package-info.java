/**
 * KASL 회원(선택 모듈). 가입, 로그인, 재설정, 내 정보, 동의 기록, 탈퇴와 파기, 회원 관리, 유출 통지 발송 ({@code docs/recipes/modules.md} "회원").
 *
 * <p>
 * 의존성에 넣으면 {@link dev.isaacwell.kasl.member.KaslMemberAutoConfiguration}이 켜지고 {@code /api/member/**}가 열린다. 스키마
 * 변경({@code db/kasl-member})은 {@code migrate} 모드가 코어 다음에 적용한다. 관리자와 회원은 계정도 세션도 따로다.
 */
@NullMarked
package dev.isaacwell.kasl.member;

import org.jspecify.annotations.NullMarked;
