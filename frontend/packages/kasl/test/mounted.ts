import { act } from 'react';

/**
 * 테스트가 띄운 앱(`createAdminApp`·`createPublicApp`의 `mount()`)을 내리는 함수들.
 * `@testing-library/react`의 `cleanup()`은 `render()`로 그린 것만 내린다. `mount()`로 띄운 앱은 여기에 맡기고,
 * 각 테스트 파일의 `afterEach`가 DOM을 비우기 전에 `unmountAll()`로 내린다.
 * 내리지 않으면 늦게 온 화면·조회·타이머의 렌더가 jsdom이 끝난 뒤에 돌아 `window is not defined`로 실패한다.
 */
const unmounts: (() => void)[] = [];

/** 띄운 앱을 맡긴다. `mount()`가 돌려준 함수를 그대로 넘긴다 */
export function track(unmount: () => void): void {
  unmounts.push(unmount);
}

/** 맡은 앱을 모두 내린다 */
export function unmountAll(): void {
  if (unmounts.length === 0) return;
  act(() => {
    for (const unmount of unmounts.splice(0)) unmount();
  });
}
