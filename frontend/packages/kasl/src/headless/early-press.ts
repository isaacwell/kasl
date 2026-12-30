import { EARLY_PRESS_ATTRIBUTE, EARLY_PRESS_STORE } from '../theme/inline-scripts.ts';

/**
 * 펼침 버튼에 펼쳐 주는 표시. 미리 만든 HTML에서 스크립트가 준비되기 전에 누르면 `<head>`의 인라인 스크립트가 기억하고,
 * 화면이 준비되면 한 번 눌러 준다. 접고 펴기처럼 다시 눌러 되돌릴 수 있는 버튼에만 붙인다(보내기 버튼은 준비될 때까지 `disabled`다)
 */
export const EARLY_PRESS = { [EARLY_PRESS_ATTRIBUTE]: '' };

/** 준비되기 전에 누른 버튼을 꺼내고 더 기억하지 않게 한다. 돌려준 함수를 부르면 아직 화면에 있는 버튼을 한 번씩 누른다 */
export function takeEarlyPresses(): () => void {
  const store = window as unknown as Record<string, HTMLElement[] | undefined>;
  const pressed = store[EARLY_PRESS_STORE] ?? [];
  store[EARLY_PRESS_STORE] = undefined;
  return () => {
    for (const button of pressed) if (button.isConnected) button.click();
  };
}
