// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { type ComponentProps, useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Spinbutton as HeadlessSpinbutton } from '../../src/headless/Spinbutton.tsx';
import { Spinbutton } from '../../src/ui/Spinbutton.tsx';

/*
 * APG Spinbutton (https://www.w3.org/WAI/ARIA/apg/patterns/spinbutton/)의 키보드 표와 역할·속성 표.
 * headless는 `<label htmlFor>`를 쓰는 쪽이 붙이고, ui는 `FieldShell`이 붙인다. 두 부품을 같은 모양으로 그려 함께 돈다.
 */

afterEach(() => {
  cleanup();
});

/** 두 부품이 함께 받는 값 속성 */
type Props = Pick<
  ComponentProps<typeof HeadlessSpinbutton>,
  'value' | 'defaultValue' | 'onChange' | 'min' | 'max' | 'step' | 'pageStep' | 'valueText'
>;

function HeadlessField(props: Props) {
  return (
    <>
      <label htmlFor="guests">Guests</label>
      <HeadlessSpinbutton {...props} id="guests" label="Guests" />
    </>
  );
}

function UiField(props: Props) {
  return <Spinbutton {...props} label="Guests" />;
}

const spin = () => screen.getByRole('spinbutton', { name: 'Guests' });
const key = (name: string, init: Record<string, unknown> = {}) => {
  fireEvent.keyDown(spin(), { key: name, ...init });
};

describe.each([
  ['headless', HeadlessField],
  ['ui', UiField],
] as const)('%s Spinbutton', (_, Field) => {
  describe('역할·속성', () => {
    it('글 입력 칸(type="text")에 role="spinbutton"이고, type="number"를 쓰지 않는다', () => {
      render(<Field min={1} max={10} defaultValue={2} />);

      expect(spin().tagName).toBe('INPUT');
      expect(spin().getAttribute('type')).toBe('text');
      expect(spin().getAttribute('inputmode')).toBe('numeric');
    });

    it('aria-valuenow·aria-valuemin·aria-valuemax가 값과 범위를 알리고, valueText는 aria-valuetext가 된다', () => {
      render(
        <Field
          min={1}
          max={10}
          defaultValue={2}
          valueText={(value) => `${String(value)} people`}
        />,
      );

      expect(spin().getAttribute('aria-valuenow')).toBe('2');
      expect(spin().getAttribute('aria-valuemin')).toBe('1');
      expect(spin().getAttribute('aria-valuemax')).toBe('10');
      expect(spin().getAttribute('aria-valuetext')).toBe('2 people');
    });

    it('늘리기·줄이기 버튼은 이름이 있고 칸을 가리키며 Tab 순서에 들지 않는다', () => {
      render(<Field min={1} max={10} defaultValue={2} />);

      for (const name of ['Guests 늘리기', 'Guests 줄이기']) {
        const button = screen.getByRole('button', { name });
        expect(button.tabIndex).toBe(-1);
        expect(button.getAttribute('aria-controls')).toBe(spin().id);
      }
    });
  });

  describe('키보드', () => {
    it('위·아래 화살표는 한 칸 올리고 내린다. 범위 밖으로 나가지 않는다', () => {
      render(<Field min={1} max={3} defaultValue={2} />);

      key('ArrowUp');
      expect(spin().getAttribute('aria-valuenow')).toBe('3');
      key('ArrowUp');
      expect(spin().getAttribute('aria-valuenow')).toBe('3');
      key('ArrowDown');
      key('ArrowDown');
      key('ArrowDown');
      expect(spin().getAttribute('aria-valuenow')).toBe('1');
      expect((spin() as HTMLInputElement).value).toBe('1');
    });

    it('PageUp·PageDown은 큰 칸, Home·End는 최솟값·최댓값이다', () => {
      render(<Field min={0} max={100} defaultValue={50} pageStep={20} />);

      key('PageUp');
      expect(spin().getAttribute('aria-valuenow')).toBe('70');
      key('PageDown');
      key('PageDown');
      expect(spin().getAttribute('aria-valuenow')).toBe('30');
      key('Home');
      expect(spin().getAttribute('aria-valuenow')).toBe('0');
      key('End');
      expect(spin().getAttribute('aria-valuenow')).toBe('100');
    });

    it('좌·우 화살표는 값을 바꾸지 않는다 (글 안의 커서를 옮긴다)', () => {
      render(<Field min={0} max={10} defaultValue={5} />);

      key('ArrowRight');
      key('ArrowLeft');
      expect(spin().getAttribute('aria-valuenow')).toBe('5');
    });

    it('한글 입력기가 조합 중인 키는 가로채지 않는다', () => {
      render(<Field min={0} max={10} defaultValue={5} />);

      key('ArrowUp', { isComposing: true });
      expect(spin().getAttribute('aria-valuenow')).toBe('5');
    });

    it('숫자를 쳐서 넣으면 Enter나 초점이 떠날 때 범위 안으로 맞춰 정한다. 숫자가 아니면 앞의 값으로 돌린다', () => {
      render(<Field min={1} max={10} defaultValue={2} />);

      fireEvent.change(spin(), { target: { value: '7' } });
      expect(spin().getAttribute('aria-valuenow')).toBe('2');
      key('Enter');
      expect(spin().getAttribute('aria-valuenow')).toBe('7');

      fireEvent.change(spin(), { target: { value: '99' } });
      fireEvent.blur(spin());
      expect(spin().getAttribute('aria-valuenow')).toBe('10');
      expect((spin() as HTMLInputElement).value).toBe('10');

      fireEvent.change(spin(), { target: { value: 'abc' } });
      fireEvent.blur(spin());
      expect((spin() as HTMLInputElement).value).toBe('10');
    });
  });

  describe('상태', () => {
    it('버튼을 누르면 한 칸 바뀌고, 끝값에서는 그쪽 버튼을 쓸 수 없다', () => {
      render(<Field min={1} max={2} defaultValue={1} />);
      const increase = screen.getByRole<HTMLButtonElement>('button', { name: 'Guests 늘리기' });
      const decrease = screen.getByRole<HTMLButtonElement>('button', { name: 'Guests 줄이기' });

      expect(decrease.disabled).toBe(true);
      fireEvent.click(increase);
      expect(spin().getAttribute('aria-valuenow')).toBe('2');
      expect(increase.disabled).toBe(true);
    });

    it('소수 칸은 오차 없이 바뀌고 inputmode가 decimal이다', () => {
      render(<Field min={0} max={1} step={0.1} defaultValue={0.2} />);

      key('ArrowUp');
      expect(spin().getAttribute('aria-valuenow')).toBe('0.3');
      expect(spin().getAttribute('inputmode')).toBe('decimal');
    });

    it('value를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 알린다', () => {
      const onChange = vi.fn();
      function Controlled() {
        const [value, setValue] = useState(4);
        return (
          <Field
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

      key('ArrowDown');
      expect(onChange).toHaveBeenLastCalledWith(3);
      expect(spin().getAttribute('aria-valuenow')).toBe('3');
    });
  });
});

describe('ui Spinbutton의 레이블·오류 연결', () => {
  it('보이는 레이블, 필수, 도움말과 오류가 칸에 연결된다', () => {
    render(
      <Spinbutton
        label="Children"
        min={0}
        max={5}
        required
        help="Up to five."
        error="Enter 0 to 5."
      />,
    );

    const field = screen.getByRole('spinbutton', { name: /^Children/ });
    expect(document.querySelector(`label[for="${field.id}"]`)?.textContent).toBe('Children (필수)');
    expect(field.getAttribute('aria-required')).toBe('true');
    expect(field.getAttribute('aria-invalid')).toBe('true');
    const described = field
      .getAttribute('aria-describedby')!
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent);
    expect(described).toEqual(['Enter 0 to 5.', 'Up to five.']);
  });
});
