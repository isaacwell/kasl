import { useSyncExternalStore } from 'react';

/*
 * 이 브라우저에 회원 세션이 있을 법한지의 표시. 세션 쿠키는 스크립트가 읽지 못하므로(HttpOnly), 회원 모듈이 로그인에 성공하면
 * 표시를 남기고 로그아웃·만료·401에서 지운다. 표시가 없으면 회원 API를 부르지 않는다: 로그인하지 않은 방문자의 모든 화면에서
 * 401이 한 번씩 나지 않게 하려는 것이다. 표시는 값이 아니라 "물어볼 만하다"는 뜻뿐이다.
 * 회원 모듈과 댓글 모듈이 함께 쓴다(댓글은 회원 모듈 없이도 돈다).
 */
const HINT_KEY = 'kasl-member';
/** 표시 자리에 남기는 값: 시계의 시간이 다 되어 끝났다. 로그아웃이나 401로 끝난 것은 값을 지운다 */
const EXPIRED = 'expired';
const listeners = new Set<() => void>();

function readValue(): string | null {
  try {
    return window.localStorage.getItem(HINT_KEY);
  } catch {
    return null;
  }
}

function readHint(): boolean {
  return readValue() === '1';
}

function write(value: string | null): void {
  try {
    if (value === null) window.localStorage.removeItem(HINT_KEY);
    else window.localStorage.setItem(HINT_KEY, value);
  } catch {
    // 저장소를 쓸 수 없으면(차단 등) 표시 없이 지낸다: 내 정보 화면이 직접 묻는다
  }
  for (const listener of listeners) listener();
}

/** 표시를 남기거나 지운다 */
export function setMemberHint(present: boolean): void {
  write(present ? '1' : null);
}

/**
 * 시계의 시간이 다 되어 표시를 지운다. 다른 탭이 로그아웃과 구분한다: 로그아웃이면 그 탭의 시계도 끄지만, 시간이 다 된 것이면 그 탭의
 * 시계가 스스로 끝나 화면을 감추고 세션이 끝났다는 창을 띄우게 둔다
 */
export function expireMemberHint(): void {
  write(EXPIRED);
}

/** 표시가 시간이 다 되어 지워진 것인지 */
export function isMemberHintExpired(): boolean {
  return readValue() === EXPIRED;
}

let sessionEndWindowOpen = false;

/** 회원 세션이 끝났다는 창이 떠 있는지를 적는다. 창을 그리는 부품(`MemberSession`)만 부른다 */
export function setSessionEndWindowOpen(open: boolean): void {
  sessionEndWindowOpen = open;
}

/** 회원 세션이 끝났다는 창이 떠 있는지. 떠 있으면 화면을 떠나기 전에 묻지 않는다 */
export function isSessionEndWindowOpen(): boolean {
  return sessionEndWindowOpen;
}

/** 회원 세션이 있을 법한지(그리기 밖에서 읽을 때). 화면을 그릴 때는 `useMemberHint`를 쓴다 */
export function hasMemberHint(): boolean {
  return readHint();
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  window.addEventListener('storage', listener);
  return () => {
    listeners.delete(listener);
    window.removeEventListener('storage', listener);
  };
}

/** 회원 세션이 있을 법한지. 첫 HTML(프리렌더)에서는 언제나 false다 */
export function useMemberHint(): boolean {
  return useSyncExternalStore(subscribe, readHint, () => false);
}
