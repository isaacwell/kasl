import { useSyncExternalStore } from 'react';
import { ProblemCode, hasProblemCode } from '../api/errors.ts';

/*
 * 로그인한 회원이 바뀐 이용약관에 아직 다시 동의하지 않았는지. 회원에게 불리한 약관 변경이 시행되면 동의할 때까지 서버가 회원 기능을
 * 403 `terms-agreement-required`로 막고, 화면은 이 값으로 띠를 보이고 막힌 버튼과 양식을 그리지 않는다.
 *
 * 회원 모듈이 내 정보를 받을 때마다, 그리고 어느 요청이든 그 403을 받았을 때 맞춘다. 판단은 언제나 서버가 하고 이 값은 화면만 정하므로
 * 저장하지 않는다. 회원 모듈과 댓글 모듈이 함께 쓴다(댓글은 회원 모듈 없이도 돈다).
 */
let unagreed = false;
/** 동의하지 않은 그 회원의 id. 내 정보를 받아 알기 전에는 null이다 */
let unagreedMember: number | null = null;
const listeners = new Set<() => void>();

/**
 * 바뀐 약관에 아직 동의하지 않은 회원인지 적는다.
 *
 * @param memberId 그 회원의 id. 내 정보를 받은 회원 모듈만 준다(누구인지 모르게 되었으면 null). 주지 않으면 알던 것을 그대로 둔다
 */
export function setMemberTermsUnagreed(next: boolean, memberId?: number | null): void {
  const nextMember = next ? (memberId === undefined ? unagreedMember : memberId) : null;
  if (unagreed === next && unagreedMember === nextMember) return;
  unagreed = next;
  unagreedMember = nextMember;
  for (const listener of listeners) listener();
}

function subscribe(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/**
 * 바뀐 약관에 아직 동의하지 않은 회원인지. 참이면 회원만 쓰는 버튼과 양식을 그리지 않고, 내가 쓴 것을 보고 지우는 길만 둔다.
 * 첫 HTML(프리렌더)에서는 언제나 false다
 */
export function useMemberTermsUnagreed(): boolean {
  return useSyncExternalStore(
    subscribe,
    () => unagreed,
    () => false,
  );
}

/**
 * 바뀐 약관에 아직 동의하지 않은 그 회원의 id. 동의하기 전에는 다른 회원 API가 막혀 댓글이 누구인지 알 수 없으므로, 앞서 쓰던 회원과
 * 같은지를 이것으로 본다. 동의했거나 아직 모르면 null이다
 */
export function useUnagreedMemberId(): number | null {
  return useSyncExternalStore(
    subscribe,
    () => unagreedMember,
    () => null,
  );
}

/** 403 `terms-agreement-required`: 바뀐 이용약관에 동의해야 쓸 수 있는 기능이다 */
export function isTermsAgreementRequired(error: unknown): boolean {
  return hasProblemCode(error, ProblemCode.termsAgreementRequired);
}
