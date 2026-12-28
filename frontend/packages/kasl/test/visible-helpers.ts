import { screen } from '@testing-library/react';
import { expect } from 'vitest';
import { LIVE_REGION_ATTRIBUTE } from '../src/headless/a11y/live-region.tsx';

/** 눈으로 볼 수 없는 곳: 알림 영역, 숨긴 요소, 화면 낭독기 전용 글(VisuallyHidden의 clip-path) */
function hiddenFromEyes(element: Element): boolean {
  if (element.closest(`[${LIVE_REGION_ATTRIBUTE}]`) !== null) return true;
  for (let node: Element | null = element; node !== null; node = node.parentElement) {
    if (node.hasAttribute('hidden')) return true;
    if (node instanceof HTMLElement) {
      const style = getComputedStyle(node);
      if (style.display === 'none' || style.visibility === 'hidden') return true;
      if (node.style.clipPath === 'inset(50%)') return true;
    }
  }
  return false;
}

/**
 * 결과 문구가 화면 낭독기의 알림 영역만이 아니라 눈에 보이는 글로도 있는지 본다.
 * jest-dom의 `toBeVisible`과 같은 것을 보고, 알림 영역과 화면 낭독기 전용 글은 보이지 않는 것으로 친다.
 */
export function expectVisibleText(text: string): HTMLElement {
  const shown = screen.queryAllByText(text).filter((element) => !hiddenFromEyes(element));
  expect(shown, `화면에 보이는 "${text}"`).not.toHaveLength(0);
  return shown[0] as HTMLElement;
}

/** 요소에 이어진 설명(`aria-describedby`)을 화면 낭독기가 읽는 차례대로 이은 글 */
export function descriptionOf(element: Element): string {
  return (element.getAttribute('aria-describedby') ?? '')
    .split(' ')
    .map((id) => document.getElementById(id)?.textContent ?? '')
    .join(' ');
}
