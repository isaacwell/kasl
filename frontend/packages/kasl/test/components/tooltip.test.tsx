// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  TOOLTIP_HIDE_DELAY,
  TOOLTIP_SHOW_DELAY,
  Tooltip as HeadlessTooltip,
} from '../../src/headless/Tooltip.tsx';
import { Tooltip } from '../../src/ui/Tooltip.tsx';

/*
 * APG Tooltip (https://www.w3.org/WAI/ARIA/apg/patterns/tooltip/)의 키보드 표·역할·속성 표에
 * WCAG 1.4.13(닫을 수 있음, 옮겨도 남음, 저절로 사라지지 않음)을 더한 테스트다.
 * 실제 포인터·키 입력은 E2E(`e2e/components/tooltip.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

const trigger = () => screen.getByRole('button', { name: '저장' });
const tooltip = () => screen.getByText('저장하지 않은 내용은 사라집니다');
const wait = (ms: number) => {
  act(() => {
    vi.advanceTimersByTime(ms);
  });
};

describe.each([
  ['headless', HeadlessTooltip],
  ['ui', Tooltip],
] as const)('%s Tooltip', (_, Component) => {
  const setup = () =>
    render(
      <Component content="저장하지 않은 내용은 사라집니다">
        {(props) => (
          <button type="button" {...props}>
            저장
          </button>
        )}
      </Component>,
    );

  describe('역할·속성', () => {
    it('툴팁은 role="tooltip"이고 기준 요소가 aria-describedby로 가리킨다. 닫혀 있어도 설명으로 남는다', () => {
      setup();

      expect(tooltip().getAttribute('role')).toBe('tooltip');
      expect(trigger().getAttribute('aria-describedby')).toBe(tooltip().id);
      expect(tooltip().hidden).toBe(true);
    });

    it('툴팁 안에는 조작 요소가 없다(글만 받는다)', () => {
      setup();

      expect(tooltip().children).toHaveLength(0);
    });
  });

  describe('키보드', () => {
    it('기준 요소가 초점을 받으면 뜨고 초점이 떠나면 닫힌다', () => {
      setup();

      fireEvent.focus(trigger());
      expect(tooltip().hidden).toBe(false);
      fireEvent.blur(trigger());
      expect(tooltip().hidden).toBe(true);
    });

    it('Esc로 닫히고 초점은 그대로다. 감싼 요소(대화상자)로 퍼지지 않는다', () => {
      const outer = vi.fn();
      render(
        // eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 대화상자처럼 감싼 요소에 Esc가 퍼지는지 본다
        <div
          onKeyDown={(event) => {
            outer(event.key);
          }}
        >
          <Component content="저장하지 않은 내용은 사라집니다">
            {(props) => (
              <button type="button" {...props}>
                저장
              </button>
            )}
          </Component>
        </div>,
      );
      act(() => {
        trigger().focus();
      });
      expect(tooltip().hidden).toBe(false);

      fireEvent.keyDown(trigger(), { key: 'Escape' });
      expect(tooltip().hidden).toBe(true);
      expect(document.activeElement).toBe(trigger());
      expect(outer).not.toHaveBeenCalled();
    });

    it('Esc로 닫은 뒤 초점이 떠났다 돌아오면 다시 뜬다', () => {
      setup();
      fireEvent.focus(trigger());
      fireEvent.keyDown(trigger(), { key: 'Escape' });

      fireEvent.blur(trigger());
      fireEvent.focus(trigger());
      expect(tooltip().hidden).toBe(false);
    });
  });

  describe('포인터 (WCAG 1.4.13)', () => {
    it('포인터를 올리면 잠깐 뒤 뜨고, 터치로는 뜨지 않는다', () => {
      vi.useFakeTimers();
      setup();

      fireEvent.pointerEnter(trigger(), { pointerType: 'touch' });
      wait(TOOLTIP_SHOW_DELAY + 50);
      expect(tooltip().hidden).toBe(true);
      fireEvent.pointerLeave(trigger(), { pointerType: 'touch' });
      wait(TOOLTIP_HIDE_DELAY + 50);

      fireEvent.pointerEnter(trigger(), { pointerType: 'mouse' });
      wait(TOOLTIP_SHOW_DELAY - 50);
      expect(tooltip().hidden).toBe(true);
      wait(100);
      expect(tooltip().hidden).toBe(false);
    });

    it('포인터를 툴팁 위로 옮겨도 남고, 둘 다 떠나면 닫힌다', () => {
      vi.useFakeTimers();
      setup();
      fireEvent.pointerEnter(trigger(), { pointerType: 'mouse' });
      wait(TOOLTIP_SHOW_DELAY + 50);

      fireEvent.pointerLeave(trigger(), { pointerType: 'mouse' });
      fireEvent.pointerEnter(tooltip(), { pointerType: 'mouse' });
      wait(TOOLTIP_HIDE_DELAY + 500);
      expect(tooltip().hidden).toBe(false);

      fireEvent.pointerLeave(tooltip(), { pointerType: 'mouse' });
      wait(TOOLTIP_HIDE_DELAY + 50);
      expect(tooltip().hidden).toBe(true);
    });

    it('시간이 지나도 저절로 사라지지 않는다', () => {
      vi.useFakeTimers();
      setup();
      fireEvent.pointerEnter(trigger(), { pointerType: 'mouse' });
      fireEvent.focus(trigger());

      wait(10 * 60 * 1000);
      expect(tooltip().hidden).toBe(false);
    });

    it('포인터만 올려 둔 채 Esc를 누르면 닫히고, 떠났다 다시 올리면 뜬다', () => {
      vi.useFakeTimers();
      setup();
      fireEvent.pointerEnter(trigger(), { pointerType: 'mouse' });
      wait(TOOLTIP_SHOW_DELAY + 50);

      fireEvent.keyDown(document.body, { key: 'Escape' });
      expect(tooltip().hidden).toBe(true);
      fireEvent.pointerLeave(trigger(), { pointerType: 'mouse' });
      wait(TOOLTIP_HIDE_DELAY + 50);
      fireEvent.pointerEnter(trigger(), { pointerType: 'mouse' });
      wait(TOOLTIP_SHOW_DELAY + 50);
      expect(tooltip().hidden).toBe(false);
    });
  });
});
