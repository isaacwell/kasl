/*
 * 관리자 코드가 패스키 호출(WebAuthn)을 쓰게 다시 내보낸다. 회원 공개 화면의 선택 패스키도 같은 코드를 쓰는데 공개 번들은 `admin/` 아래의 모듈을 담을 수 없어, 구현은
 * `site/webauthn.ts`에 있다.
 */
export * from '../../site/webauthn.ts';
