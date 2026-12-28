/**
 * 링크의 토큰(`<관리자 주소>/setup#<토큰>`, `/device#`, `/verify-email#`, `/recovery#`, 회원의 `/member/reset-password#<토큰>` 등)을
 * 읽는 곳. 관리자 화면과 회원의 공개 화면이 함께 쓴다.
 *
 * 토큰은 fragment에 있어 서버·프록시 로그와 Referer에 남지 않는다. 화면은 읽자마자 **주소에서 지우고**
 * (주소 표시줄, 방문 기록, 복사한 주소에 남지 않게) 이 모듈의 변수(메모리)에만 둔다. 저장소에 넣지 않는다.
 * 토큰은 읽은 주소(경로)의 화면에만 내준다. 다른 화면으로 옮겨 가면 버린다.
 *
 * 그래서 화면을 새로 고치면 토큰이 없다. 링크는 여전히 쓸 수 있으므로 "쓸 수 없는 링크"가 아니라 "이메일의 링크를 다시 눌러 주세요"
 * (`kasl.link.reopen`)로 안내하려고, 링크로 연 **경로만** 탭의 저장소(`sessionStorage`)에 적어 둔다(`wasLinkOpened`).
 */
import { useSyncExternalStore } from 'react';

/** 링크로 연 화면의 경로를 적어 두는 탭 저장소의 키. 값은 경로뿐이고 토큰은 넣지 않는다 */
const LINK_OPENED_KEY = 'kasl.link-opened';

let captured: { token: string; pathname: string } | null = null;

/** 주소에서 토큰을 새로 읽은 횟수. 같은 화면에 다른 링크가 들어온 것을 화면이 알아채는 데 쓴다(토큰 자체는 키로 쓰지 않는다) */
let generation = 0;

function rememberLinkOpened(pathname: string): void {
  try {
    window.sessionStorage.setItem(LINK_OPENED_KEY, pathname);
  } catch {
    // 저장소를 쓸 수 없으면 새로 고친 뒤 링크 없이 연 화면으로 보인다
  }
}

/**
 * 지금 문서를 처음 받은 주소의 경로. 새로 고침이면 그 화면의 경로이고, 다른 화면을 연 뒤 사이트 안의 링크로 왔으면 그 다른 화면의
 * 경로다. 브라우저가 알려 주지 않으면 null
 */
function documentPathname(): string | null {
  try {
    const url = window.performance.getEntriesByType('navigation')[0]?.name;
    return url === undefined ? null : new URL(url).pathname;
  } catch {
    return null;
  }
}

/**
 * 이 탭에서 이 경로의 화면을 링크로 열었고, 지금 그 화면을 새로 고친 것인지. 토큰이 없는 까닭을 알리는 데 쓴다.
 * 앞서 링크를 연 탭이라도 사이트의 다른 화면을 연 뒤 메뉴나 링크로 왔으면(링크를 새로 받으러 온 사람) 새로 고친 것이 아니다.
 */
export function wasLinkOpened(pathname: string): boolean {
  try {
    if (window.sessionStorage.getItem(LINK_OPENED_KEY) !== pathname) return false;
    const opened = documentPathname();
    return opened === null || opened === pathname;
  } catch {
    return false;
  }
}

/** 링크로 열었다는 표시를 지운다. 링크로 하던 일을 마쳤거나 그 링크를 쓸 수 없어 다시 열라고 안내할 까닭이 없을 때 부른다 */
export function forgetLinkOpened(): void {
  try {
    window.sessionStorage.removeItem(LINK_OPENED_KEY);
  } catch {
    // 적지 못했으므로 지울 것도 없다
  }
}

/**
 * 토큰 없이 연 화면이 다시 열라는 안내를 거둘 때 부른다: 다른 화면에 다녀와 같은 화면을 링크 없이 열면 안내하지 않는다.
 * 그사이 새 링크가 열렸으면(토큰이 있다) 표시를 남긴다
 */
export function leaveReopenNotice(): void {
  if (captured === null) forgetLinkOpened();
}

/**
 * 주소의 fragment에 토큰이 있으면 꺼내 기억하고 주소에서 지운다. 지금 화면의 토큰을 돌려준다.
 * 여러 번 불러도 된다(두 번째부터는 기억한 값을 돌려준다).
 */
export function captureLinkToken(): string | null {
  if (typeof window === 'undefined') return null;
  const { hash, pathname, search } = window.location;
  if (hash.length > 1) {
    const raw = hash.slice(1);
    let token = raw;
    try {
      token = decodeURIComponent(raw);
    } catch {
      // 풀 수 없는 글자가 있으면 받은 그대로 보낸다(서버가 쓸 수 없는 링크로 답한다)
    }
    captured = { token, pathname };
    generation += 1;
    rememberLinkOpened(pathname);
    window.history.replaceState(window.history.state, '', `${pathname}${search}`);
  }
  if (captured !== null && captured.pathname !== pathname) captured = null;
  return captured?.token ?? null;
}

/**
 * 주소의 `#` 뒤가 바뀌는 것을 듣는다. 같은 화면이 열린 탭에 메일의 링크를 붙여 넣으면(같은 경로, `#` 뒤만 다르다)
 * 브라우저가 화면을 새로 받지 않고 `hashchange`만 낸다. 그때도 토큰을 읽게 한다.
 */
export function subscribeLinkToken(onChange: () => void): () => void {
  window.addEventListener('hashchange', onChange);
  return () => {
    window.removeEventListener('hashchange', onChange);
  };
}

/** 주소에 새 토큰이 있으면 읽고(주소에서 지우고) 지금까지 읽은 횟수를 돌려준다. */
function linkTokenGeneration(): number {
  captureLinkToken();
  return generation;
}

/**
 * 토큰을 새로 읽을 때마다 바뀌는 값. 링크로 여는 화면이 이 값을 `key`로 써서, 열려 있는 화면에 새 링크가 들어오면
 * 처음부터 다시 그린다(앞 링크로 하던 단계와 조회를 버린다). 토큰은 `captureLinkToken()`으로 읽는다.
 */
export function useLinkTokenGeneration(): number {
  return useSyncExternalStore(subscribeLinkToken, linkTokenGeneration, () => 0);
}

/** 기억한 토큰을 버린다. 등록을 마쳤거나 링크를 쓸 수 없을 때 부른다. */
export function clearLinkToken(): void {
  captured = null;
  forgetLinkOpened();
}
