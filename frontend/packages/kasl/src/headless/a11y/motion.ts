import { useSyncExternalStore } from 'react';

const QUERY = '(prefers-reduced-motion: reduce)';

/** 기기 설정이 "움직임 줄이기"인지. 브라우저 밖(프리렌더)에서는 false */
export function prefersReducedMotion(): boolean {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(QUERY).matches
    : false;
}

function subscribe(onChange: () => void): () => void {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return () => undefined;
  }
  const media = window.matchMedia(QUERY);
  media.addEventListener('change', onChange);
  return () => {
    media.removeEventListener('change', onChange);
  };
}

/**
 * "움직임 줄이기" 설정을 따라가는 훅. 설정을 바꾸면 바로 반영된다.
 * 켜져 있으면 자동 넘김과 애니메이션을 끄거나 줄인다 (`docs/accessibility-design-rules.md` "움직임과 공지").
 */
export function usePrefersReducedMotion(): boolean {
  return useSyncExternalStore(subscribe, prefersReducedMotion, () => false);
}

/**
 * 움직임을 줄여야 하면 줄인 값을, 아니면 원래 값을 고른다.
 * 예: `motionSafe(reduced, 300, 0)` → 전환 시간.
 */
export function motionSafe<Value>(reduced: boolean, full: Value, less: Value): Value {
  return reduced ? less : full;
}
