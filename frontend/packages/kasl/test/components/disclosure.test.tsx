// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Disclosure as HeadlessDisclosure } from '../../src/headless/Disclosure.tsx';
import { Disclosure } from '../../src/ui/Disclosure.tsx';

/*
 * APG Disclosure (https://www.w3.org/WAI/ARIA/apg/patterns/disclosure/)의 키보드 표와 역할·속성 표.
 * Enter·Space는 기본 `<button>`이 누름으로 바꾸므로 여기서는 누름으로 보고, 실제 키 입력은 E2E가 본다.
 */

afterEach(() => {
  cleanup();
});

const button = () => screen.getByRole('button', { name: 'Details' });
const panelOf = (element: HTMLElement) =>
  document.getElementById(element.getAttribute('aria-controls') ?? '');

describe.each([
  ['headless', HeadlessDisclosure],
  ['ui', Disclosure],
] as const)('%s Disclosure', (_, Component) => {
  describe('역할·속성', () => {
    it('버튼이 aria-expanded로 상태를 알리고 aria-controls로 내용을 가리킨다. 접힌 내용은 hidden이다', () => {
      render(<Component summary="Details">Body</Component>);
      const panel = panelOf(button());

      expect(button().tagName).toBe('BUTTON');
      expect(button().getAttribute('aria-expanded')).toBe('false');
      expect(panel?.hidden).toBe(true);
      expect(panel?.textContent).toBe('Body');
    });

    it('defaultOpen이면 펼친 채로 시작한다', () => {
      render(
        <Component summary="Details" defaultOpen>
          Body
        </Component>,
      );

      expect(button().getAttribute('aria-expanded')).toBe('true');
      expect(panelOf(button())?.hidden).toBe(false);
    });
  });

  describe('키보드', () => {
    it('Enter·Space(누름)는 펼치고 접으며 초점은 버튼에 남는다', () => {
      render(<Component summary="Details">Body</Component>);
      button().focus();

      fireEvent.click(button());
      expect(button().getAttribute('aria-expanded')).toBe('true');
      expect(panelOf(button())?.hidden).toBe(false);
      fireEvent.click(button());
      expect(button().getAttribute('aria-expanded')).toBe('false');
      expect(document.activeElement).toBe(button());
    });
  });

  describe('상태', () => {
    it('open을 주면 밖에서 상태를 쥐고 onToggle로 바뀔 값을 알린다', () => {
      const onToggle = vi.fn();
      function Controlled() {
        const [open, setOpen] = useState(true);
        return (
          <Component
            summary="Details"
            open={open}
            onToggle={(next) => {
              onToggle(next);
              setOpen(next);
            }}
          >
            Body
          </Component>
        );
      }
      render(<Controlled />);

      expect(button().getAttribute('aria-expanded')).toBe('true');
      fireEvent.click(button());
      expect(onToggle).toHaveBeenLastCalledWith(false);
      expect(button().getAttribute('aria-expanded')).toBe('false');
    });

    it('밖에서 쥔 상태를 바꾸지 않으면 눌러도 그대로다', () => {
      render(
        <Component summary="Details" open={false}>
          Body
        </Component>,
      );

      fireEvent.click(button());
      expect(button().getAttribute('aria-expanded')).toBe('false');
    });
  });
});

describe('ui Disclosure의 모양', () => {
  it('화살표 아이콘은 장식이라 버튼 이름에 들어가지 않는다', () => {
    render(<Disclosure summary="Details">Body</Disclosure>);

    expect(button().querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    expect(button().textContent).toBe('Details');
  });
});
