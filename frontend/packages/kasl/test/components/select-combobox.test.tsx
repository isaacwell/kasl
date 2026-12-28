// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SelectCombobox } from '../../src/headless/SelectCombobox.tsx';
import { SelectField } from '../../src/ui/form.tsx';

/*
 * APG Select-Only Combobox (https://www.w3.org/WAI/ARIA/apg/patterns/combobox/examples/combobox-select-only/)의
 * 키보드 표와 역할·상태·속성 표를 옮긴 테스트다. 실제 브라우저의 키 입력과 모양은 E2E(`e2e/components/select.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

const cities = [
  { value: 'seoul', label: '서울' },
  { value: 'busan', label: '부산' },
  { value: 'daegu', label: '대구' },
  { value: 'daejeon', label: '대전' },
  { value: 'jeju', label: '제주 (준비 중)', disabled: true },
  { value: 'sejong', label: '세종' },
];

const many = Array.from({ length: 30 }, (_, index) => ({
  value: String(index),
  label: `항목 ${String(index)}`,
}));

const box = () => screen.getByRole('combobox', { name: /^지역/ });
const listbox = () => document.getElementById(box().getAttribute('aria-controls') ?? '');
const activeName = () => {
  const id = box().getAttribute('aria-activedescendant');
  return id === null ? null : document.getElementById(id)?.textContent;
};
const key = (name: string, init: Partial<KeyboardEventInit> = {}) =>
  fireEvent.keyDown(box(), { key: name, ...init });
const option = (name: string) => screen.getByRole('option', { name });
const expanded = () => box().getAttribute('aria-expanded') === 'true';

function Controlled({
  initial = null,
  onChange,
  options = cities,
}: {
  initial?: string | null;
  onChange?: (value: string) => void;
  options?: typeof cities;
}) {
  const [value, setValue] = useState<string | null>(initial);
  return (
    <div>
      <SelectCombobox
        label="지역"
        options={options}
        value={value}
        emptyText="고르세요"
        name="region"
        onChange={(next) => {
          setValue(next);
          onChange?.(next);
        }}
      />
      <button type="button">다음 칸</button>
      <p>바깥</p>
    </div>
  );
}

describe('SelectCombobox: 역할·속성', () => {
  it('칸은 combobox이고 listbox를 띄운다. 이름은 보이는 레이블이고 값은 칸 안의 글이다', () => {
    render(<Controlled initial="busan" />);

    expect(box().tagName).toBe('DIV');
    expect(box().tabIndex).toBe(0);
    expect(box().getAttribute('aria-haspopup')).toBe('listbox');
    expect(box().getAttribute('aria-expanded')).toBe('false');
    expect(box().hasAttribute('aria-activedescendant')).toBe(false);
    expect(box().textContent).toBe('부산');
    expect(listbox()?.getAttribute('role')).toBe('listbox');
    expect(listbox()?.hidden).toBe(true);
    // 레이블은 칸의 이름이고, 닫힌 목록은 이름을 잇지 않아 레이블로 칸 하나만 찾힌다
    expect(screen.getByLabelText('지역')).toBe(box());
  });

  it('선택하면 화면 위쪽으로 올라가는 입력 이벤트를 낸다: 폼이 다른 칸과 같은 길로 입력을 안다', () => {
    const edited = vi.fn();
    render(
      <div onInput={edited}>
        <Controlled />
      </div>,
    );
    box().focus();
    key('Enter');
    expect(edited).not.toHaveBeenCalled();
    fireEvent.click(option('부산'));
    expect(edited).toHaveBeenCalledTimes(1);
  });

  it('열면 aria-expanded="true", 목록은 레이블과 같은 이름이고 고른 선택지가 aria-selected다', () => {
    render(<Controlled initial="busan" />);
    box().focus();
    key('ArrowDown');

    expect(expanded()).toBe(true);
    expect(screen.getByRole('listbox', { name: '지역' })).toBe(listbox());
    expect(option('부산').getAttribute('aria-selected')).toBe('true');
    expect(option('서울').hasAttribute('aria-selected')).toBe(false);
    expect(option('제주 (준비 중)').getAttribute('aria-disabled')).toBe('true');
    expect(document.activeElement).toBe(box());
  });

  it('값이 없으면 안내 글자를 보이고 data-empty가 붙는다. 숨은 입력이 값을 폼에 싣는다', () => {
    render(<Controlled />);

    expect(box().textContent).toBe('고르세요');
    expect(box().hasAttribute('data-empty')).toBe(true);
    const hidden = document.querySelector<HTMLInputElement>('input[type="hidden"][name="region"]');
    expect(hidden?.value).toBe('');

    box().focus();
    key('Enter');
    key('Enter');
    expect(box().textContent).toBe('서울');
    expect(box().hasAttribute('data-empty')).toBe(false);
    expect(hidden?.value).toBe('seoul');
  });

  it('레이블을 누르면 칸으로 초점이 간다', () => {
    render(<Controlled />);
    fireEvent.click(screen.getByText('지역'));
    expect(document.activeElement).toBe(box());
  });

  it('쓸 수 없는 칸은 aria-disabled이고 초점은 받지만 열리지 않는다', () => {
    render(<SelectCombobox label="지역" options={cities} disabled />);
    box().focus();
    key('ArrowDown');
    fireEvent.click(box());

    expect(box().getAttribute('aria-disabled')).toBe('true');
    expect(document.activeElement).toBe(box());
    expect(expanded()).toBe(false);
  });
});

describe('SelectCombobox: 닫힌 상태의 키', () => {
  it.each([
    ['ArrowDown', {}],
    ['ArrowUp', {}],
    ['ArrowDown', { altKey: true }],
    ['Enter', {}],
    [' ', {}],
  ] as const)('%s %o: 열고 고른 선택지가 활성이다. 값은 바뀌지 않는다', (name, init) => {
    const onChange = vi.fn();
    render(<Controlled initial="daegu" onChange={onChange} />);
    box().focus();
    key(name, init);

    expect(expanded()).toBe(true);
    expect(activeName()).toBe('대구');
    expect(onChange).not.toHaveBeenCalled();
  });

  it('고른 것이 없으면 첫 선택지가 활성이다', () => {
    render(<Controlled />);
    box().focus();
    key('ArrowDown');
    expect(activeName()).toBe('서울');
  });

  it('Home은 열고 첫 선택지로, End는 열고 마지막 선택지로', () => {
    render(<Controlled initial="daegu" />);
    box().focus();
    key('Home');
    expect(expanded()).toBe(true);
    expect(activeName()).toBe('서울');

    key('Escape');
    expect(expanded()).toBe(false);
    key('End');
    expect(activeName()).toBe('세종');
  });

  it('글자를 치면 열고 그 글자로 시작하는 선택지로 간다(한글 첫소리·음절). 같은 글자를 거듭 치면 다음 선택지', () => {
    vi.useFakeTimers();
    try {
      render(<Controlled />);
      box().focus();
      key('ㄷ');
      expect(expanded()).toBe(true);
      expect(activeName()).toBe('대구');
      key('ㄷ');
      expect(activeName()).toBe('대전');

      key('Escape');
      vi.advanceTimersByTime(600);
      key('세');
      expect(activeName()).toBe('세종');
    } finally {
      vi.useRealTimers();
    }
  });

  it('좌·우 화살표는 처리하지 않는다(도구 모음 안에서 도구를 옮기는 키)', () => {
    render(<Controlled />);
    box().focus();
    const event = new KeyboardEvent('keydown', {
      key: 'ArrowRight',
      bubbles: true,
      cancelable: true,
    });
    act(() => {
      box().dispatchEvent(event);
    });

    expect(event.defaultPrevented).toBe(false);
    expect(expanded()).toBe(false);
  });

  it('한글 입력기가 조합하는 동안의 키는 가로채지 않는다', () => {
    render(<Controlled />);
    box().focus();
    key('ArrowDown', { isComposing: true });
    expect(expanded()).toBe(false);
  });
});

describe('SelectCombobox: 열린 상태의 키', () => {
  it('↑↓로 옮기고 끝에서 이어지지 않는다. 쓸 수 없는 선택지도 활성이 된다', () => {
    render(<Controlled initial="daejeon" />);
    box().focus();
    key('ArrowDown');
    expect(activeName()).toBe('대전');
    key('ArrowDown');
    expect(activeName()).toBe('제주 (준비 중)');
    key('ArrowDown');
    key('ArrowDown');
    expect(activeName()).toBe('세종');
    key('Home');
    expect(activeName()).toBe('서울');
    key('ArrowUp');
    expect(activeName()).toBe('서울');
    key('End');
    expect(activeName()).toBe('세종');
  });

  it('PageDown·PageUp은 10칸씩 옮긴다', () => {
    render(<Controlled options={many} />);
    box().focus();
    key('ArrowDown');
    key('PageDown');
    expect(activeName()).toBe('항목 10');
    key('PageDown');
    key('PageDown');
    expect(activeName()).toBe('항목 29');
    key('PageUp');
    expect(activeName()).toBe('항목 19');
  });

  it.each([
    ['Enter', {}],
    [' ', {}],
    ['ArrowUp', { altKey: true }],
  ] as const)('%s %o: 활성 선택지를 고르고 닫는다. 초점은 칸에 남는다', (name, init) => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    box().focus();
    key('ArrowDown');
    key('ArrowDown');
    key(name, init);

    expect(onChange).toHaveBeenCalledWith('busan');
    expect(expanded()).toBe(false);
    expect(box().textContent).toBe('부산');
    expect(document.activeElement).toBe(box());
  });

  it('쓸 수 없는 선택지는 Enter·Space·누름으로 고를 수 없고 목록은 열린 채다', () => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    box().focus();
    key('End');
    key('ArrowUp');
    expect(activeName()).toBe('제주 (준비 중)');
    key('Enter');
    key(' ');
    fireEvent.click(option('제주 (준비 중)'));

    expect(onChange).not.toHaveBeenCalled();
    expect(expanded()).toBe(true);
  });

  it('Esc는 고르지 않고 닫는다. 바깥(대화상자 등)으로 퍼지지 않는다', () => {
    const onChange = vi.fn();
    const outer = vi.fn();
    render(
      // eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 테스트용: Esc가 퍼지는지 본다
      <div
        onKeyDown={(event) => {
          if (event.key === 'Escape') outer();
        }}
      >
        <Controlled initial="seoul" onChange={onChange} />
      </div>,
    );
    box().focus();
    key('ArrowDown');
    key('ArrowDown');
    key('Escape');

    expect(expanded()).toBe(false);
    expect(onChange).not.toHaveBeenCalled();
    expect(box().textContent).toBe('서울');
    expect(outer).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(box());
  });

  it('Tab은 활성 선택지를 고르고 닫는다(기본 동작은 막지 않아 다음 칸으로 간다)', () => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    box().focus();
    key('ArrowDown');
    key('ArrowDown');
    const tab = new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true });
    act(() => {
      box().dispatchEvent(tab);
    });

    expect(tab.defaultPrevented).toBe(false);
    expect(onChange).toHaveBeenCalledWith('busan');
    expect(expanded()).toBe(false);
  });

  it('열린 동안 글자를 치면 그 글자로 시작하는 선택지로 간다', () => {
    render(<Controlled />);
    box().focus();
    key('ArrowDown');
    key('ㅂ');
    expect(activeName()).toBe('부산');
    expect(expanded()).toBe(true);
  });
});

describe('SelectCombobox: 포인터', () => {
  it('칸을 누르면 열고 다시 누르면 닫는다. 선택지를 누르면 고르고 닫는다', () => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    fireEvent.click(box());
    expect(expanded()).toBe(true);
    fireEvent.click(box());
    expect(expanded()).toBe(false);

    fireEvent.click(box());
    fireEvent.click(option('대전'));
    expect(onChange).toHaveBeenCalledWith('daejeon');
    expect(expanded()).toBe(false);
    expect(document.activeElement).toBe(box());
  });

  it('마우스를 올린 선택지가 활성이 되고(고르지는 않는다) Enter는 그 선택지를 고른다. 터치는 옮기지 않는다', () => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    box().focus();
    key('ArrowDown');

    fireEvent.pointerMove(option('대구'), { pointerType: 'mouse' });
    expect(activeName()).toBe('대구');
    expect(option('대구').hasAttribute('data-active')).toBe(true);
    expect(onChange).not.toHaveBeenCalled();

    fireEvent.pointerMove(option('세종'), { pointerType: 'touch' });
    expect(activeName()).toBe('대구');

    key('Enter');
    expect(onChange).toHaveBeenCalledWith('daegu');
  });

  it('바깥을 누르면 고르지 않고 닫는다', () => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    box().focus();
    key('ArrowDown');
    key('ArrowDown');
    fireEvent.pointerDown(screen.getByText('바깥'));

    expect(expanded()).toBe(false);
    expect(onChange).not.toHaveBeenCalled();
  });

  it('초점이 칸 밖으로 나가면 고르지 않고 닫는다', () => {
    const onChange = vi.fn();
    render(<Controlled onChange={onChange} />);
    box().focus();
    key('ArrowDown');
    act(() => {
      screen.getByRole('button', { name: '다음 칸' }).focus();
    });

    expect(expanded()).toBe(false);
    expect(onChange).not.toHaveBeenCalled();
  });
});

describe('SelectField: 레이블·필수·오류·도움말 연결', () => {
  it('필수는 레이블 글자와 aria-required, 오류는 aria-invalid와 설명, 도움말도 설명으로 잇는다', () => {
    render(
      <SelectField
        label="지역"
        required
        help="사는 곳을 고르세요."
        error="지역을 고르세요."
        value=""
        onChange={() => undefined}
        options={cities}
      />,
    );

    const field = screen.getByRole('combobox', { name: /^지역/ });
    expect(field.textContent).toBe('');
    expect(screen.getByText('지역', { selector: 'div' }).textContent).toMatch(/^지역 \(.+\)$/);
    expect(field.getAttribute('aria-required')).toBe('true');
    expect(field.getAttribute('aria-invalid')).toBe('true');
    const described = (field.getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent);
    expect(described).toEqual(['지역을 고르세요.', '사는 곳을 고르세요.']);
  });

  it('inputRef는 칸 요소를 가리켜 오류가 나면 그 칸으로 초점을 옮길 수 있다. 바뀐 값을 돌려준다', () => {
    const ref = { current: null as HTMLElement | null };
    const onChange = vi.fn();
    render(
      <SelectField
        label="지역"
        value="seoul"
        onChange={onChange}
        options={cities}
        inputRef={ref}
      />,
    );

    expect(ref.current).toBe(box());
    ref.current?.focus();
    key('ArrowDown');
    key('ArrowDown');
    key('Enter');
    expect(onChange).toHaveBeenCalledWith('busan');
  });

  it('같은 선택지를 다시 고르면 onChange를 부르지 않는다', () => {
    const onChange = vi.fn();
    render(<SelectField label="지역" value="seoul" onChange={onChange} options={cities} />);
    box().focus();
    key('Enter');
    key('Enter');
    expect(onChange).not.toHaveBeenCalled();
  });
});
