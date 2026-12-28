// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanNumberText, formatNumberText, isNumberText } from '../src/headless/number.ts';
import { NumberField, type NumberFieldProps } from '../src/ui/NumberField.tsx';

/*
 * 수 입력란: 숫자만 받고 천 단위 쉼표를 넣는다. 값에는 쉼표가 없다. 실제 키 입력(커서, 지우기, 실행 취소)은
 * `e2e/components/number-field.spec.ts`가 본다.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

function Demo({
  initial = '',
  onValue,
  ...rest
}: Partial<NumberFieldProps> & { initial?: string; onValue?: (value: string) => void }) {
  const [value, setValue] = useState(initial);
  return (
    <>
      <NumberField
        label="사람 수"
        {...rest}
        value={value}
        onChange={(next) => {
          setValue(next);
          onValue?.(next);
        }}
      />
      <button
        type="button"
        onClick={() => {
          setValue('');
        }}
      >
        비우기
      </button>
    </>
  );
}

const field = () => screen.getByRole<HTMLInputElement>('textbox', { name: /^사람 수/ });
const enter = (value: string) => fireEvent.change(field(), { target: { value } });

describe('숫자만 남기기', () => {
  it.each([
    ['1,000명', '1000'],
    ['１２３４', '1234'],
    ['약 30 명', '30'],
    // 기호를 빼면 5, 100050, 1020이 되어 다른 수가 된다. 남겨 두고 오류로 알린다
    ['-5', '-5'],
    ['1000.50', '1000.50'],
    ['10-20', '10-20'],
    ['100㎡', '100'],
    ['없음', ''],
  ])('정수: %s → %s', (text, expected) => {
    expect(cleanNumberText(text)).toBe(expected);
  });

  it('소수는 정한 자리까지만 남긴다', () => {
    expect(cleanNumberText('−1,234.567', { negative: true, decimals: 2 })).toBe('-1234.56');
  });

  it.each([
    ['1.5', {}, false],
    ['-3', {}, false],
    ['3', {}, true],
    ['', {}, true],
    ['-3', { negative: true }, true],
    ['-', { negative: true }, true],
    ['3-', { negative: true }, false],
    ['1.5', { negative: true }, false],
    ['1.', { decimals: 2 }, true],
    ['1.2.3', { decimals: 2 }, false],
    ['-1.5', { decimals: 2 }, false],
    ['-1.5', { decimals: 2, negative: true }, true],
  ])('음수와 소수는 옵션으로만 수로 본다: %s %o → %s', (text, options, expected) => {
    expect(isNumberText(text, options)).toBe(expected);
  });

  it('천 단위 쉼표는 정수 부분에만 넣는다', () => {
    expect(formatNumberText('1234567')).toBe('1,234,567');
    expect(formatNumberText('-1234.5678')).toBe('-1,234.5678');
    expect(formatNumberText('2026', false)).toBe('2026');
    expect(formatNumberText('')).toBe('');
  });
});

describe('수 입력란', () => {
  it('쉼표를 넣어 보이고 쉼표 없는 값을 넘긴다. type은 text이고 숫자 자판을 부른다', () => {
    const onValue = vi.fn();
    render(<Demo onValue={onValue} />);
    enter('12345');
    expect(field().value).toBe('12,345');
    expect(onValue).toHaveBeenLastCalledWith('12345');
    expect(field().type).toBe('text');
    expect(field().inputMode).toBe('numeric');
  });

  it('단위를 칸 옆에 보이고 칸의 설명으로 잇는다', () => {
    render(<Demo unit="명" help="모두 더합니다." />);
    const ids = field().getAttribute('aria-describedby')!.split(' ');
    expect(ids.map((id) => document.getElementById(id)?.textContent)).toEqual([
      '명',
      '모두 더합니다.',
    ]);
  });

  it('문자만 넣으면 앞의 값을 그대로 두고 이유를 글로 보이며, 다음에 숫자를 넣으면 거둔다', () => {
    const onValue = vi.fn();
    render(<Demo initial="1200" onValue={onValue} />);
    enter('스무 명');
    expect(field().value).toBe('1,200');
    expect(onValue).not.toHaveBeenCalled();
    const notice = screen.getByText('숫자만 입력할 수 있습니다.', { selector: 'p' });
    expect(field().getAttribute('aria-describedby')).toContain(notice.id);
    enter('7');
    expect(screen.queryByText('숫자만 입력할 수 있습니다.', { selector: 'p' })).toBeNull();
  });

  it.each([
    ['1.5', '1.5'],
    ['-3', '-3'],
    ['1,000.50', '1000.50'],
    ['.', '.'],
  ])(
    '정수 칸의 %s는 다른 수로 바꾸지 않고 그대로 두고 오류로 알리며, 고치면 거둔다',
    (text, value) => {
      const onValue = vi.fn();
      render(<Demo onValue={onValue} />);
      enter(text);
      expect(field().value).toBe(text);
      // 화면의 검사가 막도록 정수가 아닌 글을 그대로 넘긴다(빈 글이면 선택 항목이 말없이 비워진다)
      expect(onValue).toHaveBeenLastCalledWith(value);
      expect(field().getAttribute('aria-invalid')).toBe('true');
      expect(
        screen.getByText('소수점(.)이나 빼기 기호(-)가 없는 숫자로 입력해 주세요.', {
          selector: 'p',
        }),
      ).toBeDefined();
      enter('2');
      expect(field().getAttribute('aria-invalid')).toBeNull();
      expect(screen.queryByText(/^소수점/, { selector: 'p' })).toBeNull();
    },
  );

  it('화면이 정한 오류가 있으면 그것만 보인다', () => {
    render(<Demo initial="1.5" error="1부터 365까지 입력해 주세요." />);
    expect(screen.getByText('1부터 365까지 입력해 주세요.')).toBeDefined();
    expect(screen.queryByText(/^소수점/)).toBeNull();
  });

  it('단위째 붙여 넣은 글은 알리지 않고, 다른 글자가 섞였으면 알린다', () => {
    render(<Demo unit="명" />);
    enter('1,000명');
    expect(field().value).toBe('1,000');
    expect(screen.queryByText('숫자만 입력할 수 있습니다.', { selector: 'p' })).toBeNull();
    enter('1만');
    expect(field().value).toBe('1');
    expect(screen.getByText('숫자만 입력할 수 있습니다.', { selector: 'p' })).toBeDefined();
  });

  it('자리 수를 넘기면 자르지 않고 받지 않는다', () => {
    render(<Demo initial="1234" maxDigits={4} />);
    enter('12345');
    expect(field().value).toBe('1,234');
    expect(
      screen.getByText('숫자는 4자리까지 입력할 수 있습니다.', { selector: 'p' }),
    ).toBeDefined();
  });

  it('조합하는 동안에는 칸의 글을 건드리지 않고, 문자로 끝나면 앞의 값으로 돌린다', () => {
    const onValue = vi.fn();
    render(<Demo initial="1200" onValue={onValue} />);
    fireEvent.compositionStart(field());
    enter('1,200ㅁ');
    expect(field().value).toBe('1,200ㅁ');
    fireEvent.compositionEnd(field(), { data: '명' });
    expect(field().value).toBe('1,200');
    expect(onValue).not.toHaveBeenCalled();
    expect(screen.getByText('숫자만 입력할 수 있습니다.', { selector: 'p' })).toBeDefined();
  });

  it('입력기가 넣은 전각 숫자는 조합이 끝날 때 반각으로 바뀐다', () => {
    const onValue = vi.fn();
    render(<Demo onValue={onValue} />);
    fireEvent.compositionStart(field());
    enter('１２３４');
    fireEvent.compositionEnd(field(), { data: '１２３４' });
    expect(field().value).toBe('1,234');
    expect(onValue).toHaveBeenLastCalledWith('1234');
  });

  it('앞의 0은 넘기는 값에 없고, 초점이 떠나면 칸에서도 없어진다', () => {
    const onValue = vi.fn();
    render(<Demo initial="1000" onValue={onValue} />);
    enter('000');
    expect(field().value).toBe('000');
    expect(onValue).toHaveBeenLastCalledWith('0');
    fireEvent.blur(field());
    expect(field().value).toBe('0');
  });

  it('화면이 값을 비우면 칸도 비고, 되돌리기가 앞의 값을 살리지 않는다', () => {
    render(<Demo />);
    enter('30');
    fireEvent.click(screen.getByRole('button', { name: '비우기' }));
    expect(field().value).toBe('');
    fireEvent.keyDown(field(), { key: 'z', ctrlKey: true });
    expect(field().value).toBe('');
  });

  it('연도처럼 쉼표를 끌 수 있다', () => {
    render(<Demo grouping={false} />);
    enter('2026');
    expect(field().value).toBe('2026');
  });
});
