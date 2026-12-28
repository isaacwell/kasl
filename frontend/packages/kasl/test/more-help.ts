import { fireEvent } from '@testing-library/react';
import { expect } from 'vitest';

/** 문서 순서에서 이 요소(와 그 안)가 끝난 뒤 처음 만나는 요소 */
function nextInDocument(element: Element): Element | null {
  for (let node: Element | null = element; node !== null; node = node.parentElement) {
    if (node.nextElementSibling !== null) return node.nextElementSibling;
  }
  return null;
}

/**
 * 버튼을 눌러, 펼친 내용이 문서 순서에서 버튼 바로 다음이고 `controls`(입력란, 선택지, 늘 보이는 도움말)보다 앞인지 본다.
 * 펼친 자리를 돌려준다
 */
export function expectOpensRightAfter(
  button: HTMLElement,
  controls: readonly (Element | null)[],
): HTMLElement {
  const panel = document.getElementById(button.getAttribute('aria-controls') ?? '');
  expect(panel?.hidden).toBe(true);
  fireEvent.click(button);
  expect(button.getAttribute('aria-expanded')).toBe('true');
  expect(panel?.hidden).toBe(false);
  expect(nextInDocument(button)).toBe(panel);
  expect(controls.length).toBeGreaterThan(0);
  for (const control of controls) {
    expect(control).not.toBeNull();
    expect(
      panel!.compareDocumentPosition(control!) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    // 펼친 글은 칸의 설명에 넣지 않는다
    expect(control!.getAttribute('aria-describedby')?.split(' ') ?? []).not.toContain(panel!.id);
  }
  return panel!;
}
