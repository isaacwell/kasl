// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToggleButton } from '../../src/ui/ToggleButton.tsx';

/*
 * APG Button (https://www.w3.org/WAI/ARIA/apg/patterns/button/)의 토글 버튼(toggle button) 줄.
 * 기본 `<button>`이라 Enter·Space는 브라우저가 누름으로 바꾼다(여기서는 누름, 실제 키는 E2E). headless가 없다.
 */

afterEach(() => {
  cleanup();
});

const mute = () => screen.getByRole('button', { name: 'Mute' });

describe('ToggleButton', () => {
  describe('역할·속성', () => {
    it('기본 button이고 aria-pressed로 상태를 알린다. type의 기본값은 button이다', () => {
      render(<ToggleButton>Mute</ToggleButton>);

      expect(mute().tagName).toBe('BUTTON');
      expect(mute().getAttribute('type')).toBe('button');
      expect(mute().getAttribute('aria-pressed')).toBe('false');
    });

    it('이름은 상태에 따라 바뀌지 않는다. 눌린 표시(체크)는 장식이다', () => {
      render(<ToggleButton defaultPressed>Mute</ToggleButton>);

      expect(mute().getAttribute('aria-pressed')).toBe('true');
      expect(mute().textContent).toBe('Mute');
      expect(mute().querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    });
  });

  describe('키보드 (Enter·Space = 누름)', () => {
    it('누를 때마다 눌림 ↔안 눌림이 바뀌고 초점은 버튼에 남는다', () => {
      render(<ToggleButton>Mute</ToggleButton>);
      mute().focus();

      fireEvent.click(mute());
      expect(mute().getAttribute('aria-pressed')).toBe('true');
      fireEvent.click(mute());
      expect(mute().getAttribute('aria-pressed')).toBe('false');
      expect(document.activeElement).toBe(mute());
    });
  });

  describe('상태', () => {
    it('pressed를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [pressed, setPressed] = useState(true);
        return (
          <ToggleButton
            pressed={pressed}
            onChange={(next) => {
              onChange(next);
              setPressed(next);
            }}
          >
            Mute
          </ToggleButton>
        );
      }
      render(<Controlled />);

      fireEvent.click(mute());
      expect(onChange).toHaveBeenLastCalledWith(false);
      expect(mute().getAttribute('aria-pressed')).toBe('false');
    });

    it('onClick에서 기본 동작을 막으면 상태를 바꾸지 않는다', () => {
      render(
        <ToggleButton
          onClick={(event) => {
            event.preventDefault();
          }}
        >
          Mute
        </ToggleButton>,
      );

      fireEvent.click(mute());
      expect(mute().getAttribute('aria-pressed')).toBe('false');
    });

    it('쓸 수 없으면 눌러도 바뀌지 않는다', () => {
      render(<ToggleButton disabled>Mute</ToggleButton>);

      fireEvent.click(mute());
      expect(mute().getAttribute('aria-pressed')).toBe('false');
    });
  });
});
