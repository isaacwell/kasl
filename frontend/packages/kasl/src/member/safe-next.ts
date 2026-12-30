/** 주소를 풀어 볼 때 쓰는 출처. 브라우저 밖(첫 HTML을 만들 때)에서는 어느 사이트도 아닌 이름을 쓴다 */
const NEXT_BASE = 'https://kasl.invalid';

/**
 * 로그인한 뒤 돌아갈 주소(`/member/login?next=…`). 회원 전용 화면이 401을 받으면 이 주소로 보낸다.
 * 이 사이트 안의 경로만 받는다: 다른 사이트로 보내는 주소(`//host`, `https:`, 역슬래시)는 버린다.
 * 제어 문자와 공백이 든 값도 버린다: 브라우저는 주소를 풀 때 탭·개행을 지우므로 `/\t/evil`이 `//evil`이 된다.
 * 마지막으로 주소를 실제로 풀어 출처가 그대로인지 본다. 버린 값이면 `null`이고 부른 쪽은 기본 주소로 간다.
 */
export function safeNext(next: string | null): string | null {
  if (next === null || !/^\/(?![/\\])[^\\]*$/.test(next)) return null;
  for (const char of next) {
    const code = char.charCodeAt(0);
    if (code <= 0x20 || code === 0x7f) return null;
  }
  const origin =
    typeof location !== 'undefined' && location.origin.startsWith('http')
      ? location.origin
      : NEXT_BASE;
  try {
    if (new URL(next, origin).origin !== origin) return null;
  } catch {
    return null;
  }
  return next;
}
