// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { type ComponentProps, useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  MultiThumbSlider as HeadlessMultiThumbSlider,
  type ThumbValues,
} from '../../src/headless/MultiThumbSlider.tsx';
import { MultiThumbSlider } from '../../src/ui/MultiThumbSlider.tsx';

/*
 * APG Slider (Multi-Thumb) (https://www.w3.org/WAI/ARIA/apg/patterns/slider-multithumb/)의 키보드 표와 역할·속성 표.
 * headless는 묶음의 이름이 있는 요소를 쓰는 쪽이 둔다(`labelledBy`). ui는 `label`로 그린다.
 */

afterEach(() => {
  cleanup();
});

type Props = Omit<
  ComponentProps<typeof HeadlessMultiThumbSlider>,
  'labelledBy' | 'thumbLabels' | 'min' | 'max'
>;

function HeadlessField(props: Props) {
  return (
    <>
      <div id="price-label">Price</div>
      <HeadlessMultiThumbSlider
        {...props}
        min={0}
        max={100}
        labelledBy="price-label"
        thumbLabels={['Minimum', 'Maximum']}
      />
    </>
  );
}

function UiField(props: Props) {
  return (
    <MultiThumbSlider
      {...props}
      label="Price"
      min={0}
      max={100}
      thumbLabels={['Minimum', 'Maximum']}
    />
  );
}

const low = () => screen.getByRole('slider', { name: 'Minimum' });
const high = () => screen.getByRole('slider', { name: 'Maximum' });
const now = (element: HTMLElement) => element.getAttribute('aria-valuenow');
const key = (element: HTMLElement, name: string) => {
  fireEvent.keyDown(element, { key: name });
};

describe.each([
  ['headless', HeadlessField],
  ['ui', UiField],
] as const)('%s MultiThumbSlider', (_, Field) => {
  describe('역할·속성', () => {
    it('두 손잡이는 각자 이름이 있는 slider이고 Tab 순서에 든다. 묶음은 보이는 제목을 이름으로 한 group이다', () => {
      render(<Field defaultValue={[20, 80]} />);

      expect(screen.getByRole('group', { name: 'Price' })).toBeDefined();
      expect([low().tabIndex, high().tabIndex]).toEqual([0, 0]);
      expect(low().getAttribute('aria-orientation')).toBe('horizontal');
    });

    it('낮은 손잡이의 aria-valuemax는 높은 손잡이의 값, 높은 손잡이의 aria-valuemin은 낮은 손잡이의 값이다', () => {
      render(<Field defaultValue={[20, 80]} />);

      expect([
        now(low()),
        low().getAttribute('aria-valuemin'),
        low().getAttribute('aria-valuemax'),
      ]).toEqual(['20', '0', '80']);
      expect([
        now(high()),
        high().getAttribute('aria-valuemin'),
        high().getAttribute('aria-valuemax'),
      ]).toEqual(['80', '20', '100']);
      key(low(), 'ArrowRight');
      expect(high().getAttribute('aria-valuemin')).toBe('21');
    });

    it('valueText는 손잡이마다 aria-valuetext가 된다', () => {
      render(<Field defaultValue={[20, 80]} valueText={(value) => `$${String(value)}`} />);

      expect(low().getAttribute('aria-valuetext')).toBe('$20');
      expect(high().getAttribute('aria-valuetext')).toBe('$80');
    });
  });

  describe('키보드', () => {
    it('오른쪽·위 화살표는 한 칸 올리고, 왼쪽·아래는 내린다', () => {
      render(<Field defaultValue={[20, 80]} />);

      key(low(), 'ArrowRight');
      key(low(), 'ArrowUp');
      expect(now(low())).toBe('22');
      key(high(), 'ArrowLeft');
      key(high(), 'ArrowDown');
      expect(now(high())).toBe('78');
    });

    it('PageUp·PageDown은 큰 칸이다', () => {
      render(<Field defaultValue={[20, 80]} pageStep={15} />);

      key(low(), 'PageUp');
      expect(now(low())).toBe('35');
      key(high(), 'PageDown');
      expect(now(high())).toBe('65');
    });

    it('Home·End는 그 손잡이가 갈 수 있는 끝이다 (다른 손잡이를 넘지 않는다)', () => {
      render(<Field defaultValue={[20, 80]} />);

      key(low(), 'End');
      expect(now(low())).toBe('80');
      key(low(), 'Home');
      expect(now(low())).toBe('0');
      key(high(), 'Home');
      expect(now(high())).toBe('0');
      key(high(), 'End');
      expect(now(high())).toBe('100');
    });

    it('한글 입력기가 조합 중인 키는 가로채지 않는다', () => {
      render(<Field defaultValue={[20, 80]} />);

      fireEvent.keyDown(low(), { key: 'ArrowRight', isComposing: true });
      expect(now(low())).toBe('20');
    });
  });

  describe('상태', () => {
    it('쓸 수 없으면 손잡이가 Tab 순서에서 빠지고 aria-disabled이며 키로 바뀌지 않는다', () => {
      render(<Field defaultValue={[20, 80]} disabled />);

      expect(low().tabIndex).toBe(-1);
      expect(low().getAttribute('aria-disabled')).toBe('true');
      key(low(), 'ArrowRight');
      expect(now(low())).toBe('20');
    });

    it('value를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [value, setValue] = useState<ThumbValues>([10, 90]);
        return (
          <Field
            value={value}
            onChange={(next) => {
              onChange(next);
              setValue(next);
            }}
          />
        );
      }
      render(<Controlled />);

      key(high(), 'ArrowLeft');
      expect(onChange).toHaveBeenLastCalledWith([10, 89]);
      expect(now(high())).toBe('89');
    });
  });
});

describe('ui MultiThumbSlider', () => {
  it('지금 범위를 글자로 보이고, 도움말과 오류가 손잡이에 연결된다', () => {
    const { container } = render(
      <MultiThumbSlider
        label="Price"
        min={0}
        max={100}
        defaultValue={[20, 80]}
        thumbLabels={['Minimum', 'Maximum']}
        help="Pick a range."
        error="Too wide."
      />,
    );

    expect(container.querySelector('span[aria-hidden="true"]')?.textContent).toBe('20 ~ 80');
    const described = low()
      .getAttribute('aria-describedby')!
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent);
    expect(described).toEqual(['Too wide.', 'Pick a range.']);
  });
});
