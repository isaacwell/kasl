// @vitest-environment jsdom
import { afterEach, describe, expect, it } from 'vitest';
import { revealInDialog } from '../src/headless/a11y/focus.tsx';

/*
 * 대화상자 안에서 초점을 받은 요소를 보이는 자리로 옮기는 계산. 배치는 jsdom이 하지 않으므로 자리를 직접 준다.
 * 실제 브라우저의 확인은 `e2e/dialog-focus.spec.ts`가 한다.
 */

const PANEL = { top: 0, height: 300 };
const ACTIONS_HEIGHT = 80;

/** 높이 300의 대화상자. `at`(내용의 처음부터 잰 자리)에 요소가 있고, 아래에 버튼 줄이 붙는다 */
function dialog(at: number, height: number, pinned: boolean) {
  const panel = document.createElement('div');
  const target = document.createElement('input');
  const actions = document.createElement('div');
  if (pinned) actions.style.position = 'sticky';
  const button = document.createElement('button');
  actions.append(button);
  panel.append(target, actions);
  document.body.append(panel);
  const place = (element: Element, top: () => number, size: number) => {
    element.getBoundingClientRect = () => new DOMRect(0, top(), 100, size);
  };
  const actionsTop = () => PANEL.height - ACTIONS_HEIGHT;
  place(panel, () => PANEL.top, PANEL.height);
  place(target, () => at - panel.scrollTop, height);
  place(actions, actionsTop, ACTIONS_HEIGHT);
  place(button, () => actionsTop() + 10, 40);
  return { panel, target, button };
}

afterEach(() => {
  document.body.replaceChildren();
});

describe('revealInDialog', () => {
  it('아래에 붙은 버튼 줄에 가린 요소는 줄의 위로 올린다', () => {
    const { panel, target } = dialog(200, 40, true);
    revealInDialog(target, panel);
    expect(target.getBoundingClientRect().bottom).toBeLessThan(PANEL.height - ACTIONS_HEIGHT);
  });

  it('다 보이는 요소와 버튼 줄 안의 버튼은 옮기지 않고, 붙지 않은 버튼 줄은 가리는 것으로 보지 않는다', () => {
    const seen = dialog(100, 40, true);
    revealInDialog(seen.target, seen.panel);
    revealInDialog(seen.button, seen.panel);
    expect(seen.panel.scrollTop).toBe(0);
    const loose = dialog(230, 40, false);
    revealInDialog(loose.target, loose.panel);
    expect(loose.panel.scrollTop).toBe(0);
  });

  it('보이는 자리보다 큰 요소는 위쪽부터 보인다', () => {
    const { panel, target } = dialog(150, 400, true);
    revealInDialog(target, panel);
    expect(target.getBoundingClientRect().top).toBe(0);
  });

  it('대화상자 밖의 요소는 두고 본다', () => {
    const { panel } = dialog(100, 40, true);
    revealInDialog(document.body, panel);
    expect(panel.scrollTop).toBe(0);
  });
});
