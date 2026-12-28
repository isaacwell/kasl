import { useSyncExternalStore } from 'react';

const subscribe = () => () => undefined;

/** 프리렌더와 hydration의 첫 렌더에서는 false, 그 뒤에는 true. */
export function useHydrated(): boolean {
  return useSyncExternalStore(
    subscribe,
    () => true,
    () => false,
  );
}

/** Firefox는 새로 고칠 때 앞 화면에서 풀린 `disabled`를 되살려 준비되기 전의 버튼을 연다. 이 속성이 있으면 되살리지 않는다 */
const BEFORE_READY = { disabled: true, autoComplete: 'off' };
const READY = {};

/**
 * 폼의 보내기 버튼에 펼쳐 주는 속성. 미리 만든 HTML에서 스크립트가 준비될 때까지 버튼을 `disabled`로 둔다:
 * 폼의 기본 버튼이 `disabled`면 브라우저가 Enter로도 폼을 직접 보내지 않는다.
 */
export function useSubmitWhenReady(): { disabled?: boolean } {
  return useHydrated() ? READY : BEFORE_READY;
}
