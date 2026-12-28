// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Slider } from '../../src/ui/Slider.tsx';

/*
 * APG Slider (https://www.w3.org/WAI/ARIA/apg/patterns/slider/)의 역할·속성 표. 기본 요소 `<input type="range">`라
 * 키보드(화살표, PageUp·PageDown, Home·End)는 브라우저가 처리한다. jsdom에는 그 동작이 없어 실제 키 입력은
 * E2E(`e2e/components/slider.spec.ts`)가 본다. 기본 요소로 만든 부품이라 headless가 없다.
 */

afterEach(() => {
  cleanup();
});

const slider = () => screen.getByRole<HTMLInputElement>('slider', { name: 'Volume' });

describe('Slider', () => {
  describe('역할·속성', () => {
    it('보이는 레이블이 이름인 기본 range 입력이고 min·max·step을 갖는다', () => {
      render(<Slider label="Volume" min={0} max={10} step={2} defaultValue={4} />);

      expect(slider().type).toBe('range');
      expect(slider().min).toBe('0');
      expect(slider().max).toBe('10');
      expect(slider().step).toBe('2');
      expect(slider().value).toBe('4');
    });

    it('지금 값을 글자로 보인다. valueText를 주면 같은 글이 aria-valuetext가 된다', () => {
      const { container, unmount } = render(
        <Slider
          label="Volume"
          min={0}
          max={100}
          defaultValue={70}
          valueText={(v) => `${String(v)}%`}
        />,
      );
      expect(slider().getAttribute('aria-valuetext')).toBe('70%');
      const output = container.querySelector('output')!;
      expect(output.textContent).toBe('70%');
      // 보이는 값은 칸이 스스로 읽으므로 두 번 읽히지 않게 숨긴다
      expect(output.getAttribute('aria-hidden')).toBe('true');
      unmount();

      render(<Slider label="Volume" min={0} max={10} defaultValue={3} />);
      expect(slider().hasAttribute('aria-valuetext')).toBe(false);
      expect(document.querySelector('output')?.textContent).toBe('3');
    });

    it('도움말과 오류가 칸에 연결된다', () => {
      render(<Slider label="Volume" min={0} max={10} help="0 is silent." error="Too loud." />);

      expect(slider().getAttribute('aria-invalid')).toBe('true');
      const described = slider()
        .getAttribute('aria-describedby')!
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent);
      expect(described).toEqual(['Too loud.', '0 is silent.']);
    });
  });

  describe('상태', () => {
    it('값이 바뀌면 보이는 값도 바뀐다', () => {
      render(<Slider label="Volume" min={0} max={10} defaultValue={3} />);

      fireEvent.change(slider(), { target: { value: '8' } });
      expect(slider().value).toBe('8');
      expect(document.querySelector('output')?.textContent).toBe('8');
    });

    it('value를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 숫자로 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [value, setValue] = useState(5);
        return (
          <Slider
            label="Volume"
            min={0}
            max={10}
            value={value}
            onChange={(next) => {
              onChange(next);
              setValue(next);
            }}
          />
        );
      }
      render(<Controlled />);

      fireEvent.change(slider(), { target: { value: '6' } });
      expect(onChange).toHaveBeenLastCalledWith(6);
      expect(slider().value).toBe('6');
    });
  });
});
