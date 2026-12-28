/**
 * 데모 사이트의 회원 모듈 설정: 선택 동의 항목 하나와 개발 환경 전용 테스트용 본인인증 업체 연동 ({@code docs/recipes/modules.md} "본인인증 업체 연동과 만 14세 미만 가입").
 *
 * <p>
 * 실제 사이트는 업체 연동을 {@code integration/…} 같은 독립 패키지에 두고 {@code IdentityVerifier}를 구현한다. 이 패키지의 테스트용 연동은 업체와 통신하지 않고 결과를
 * 지어내므로 개발 환경({@code kasl.environment=development})에서만 등록하고, 운영 환경에 등록되면 회원 모듈이 앱 시작을 거부한다({@code testOnly()}).
 */
@NullMarked
package org.example.demo.member;

import org.jspecify.annotations.NullMarked;
