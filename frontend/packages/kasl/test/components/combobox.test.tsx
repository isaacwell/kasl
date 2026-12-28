// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  COMBOBOX_ANNOUNCE_DELAY,
  Combobox as HeadlessCombobox,
} from '../../src/headless/Combobox.tsx';
import { LIVE_REGION_ATTRIBUTE } from '../../src/headless/a11y/live-region.tsx';
import { Combobox } from '../../src/ui/Combobox.tsx';

/*
 * APG Combobox (https://www.w3.org/WAI/ARIA/apg/patterns/combobox/)의 "list autocomplete" 두 가지
 * (자동 선택 없음 manual, 자동 선택 있음 automatic)의 키보드 표와 역할·상태·속성 표를 그대로 옮긴 테스트다.
 * 실제 키 입력(한글 입력 포함)은 E2E(`e2e/components/combobox.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  document.body.replaceChildren();
});

const cities = [
  { value: 'seoul', label: '서울특별시' },
  { value: 'busan', label: '부산광역시' },
  { value: 'daegu', label: '대구광역시' },
  { value: 'sejong', label: '세종특별자치시' },
  { value: 'jeju', label: '제주특별자치도', disabled: true },
];

const input = () => screen.getByRole('combobox', { name: /^지역/ });
const listbox = () => document.getElementById(input().getAttribute('aria-controls') ?? '');
const shown = () =>
  [...(listbox()?.querySelectorAll('[role="option"]') ?? [])].map((element) => element.textContent);
const activeName = () => {
  const id = input().getAttribute('aria-activedescendant');
  return id === null ? null : document.getElementById(id)?.textContent;
};
const type = (text: string) => {
  fireEvent.change(input(), { target: { value: text } });
};
const key = (name: string, init: Partial<KeyboardEventInit> = {}) =>
  fireEvent.keyDown(input(), { key: name, ...init });

describe.each([
  ['headless', HeadlessCombobox],
  ['ui', Combobox],
] as const)('%s Combobox', (_, Component) => {
  describe('역할·속성', () => {
    it('입력란은 combobox이고 aria-autocomplete="list", 닫혀 있을 때 aria-expanded="false"다', () => {
      render(<Component label="지역" options={cities} />);

      expect(input().tagName).toBe('INPUT');
      expect(input().getAttribute('aria-autocomplete')).toBe('list');
      expect(input().getAttribute('aria-expanded')).toBe('false');
      expect(input().getAttribute('autocomplete')).toBe('off');
      expect(listbox()?.hidden).toBe(true);
    });

    it('aria-controls가 가리키는 listbox는 레이블과 같은 이름이고, 열리면 aria-expanded="true"다', () => {
      render(<Component label="지역" options={cities} />);

      type('시');
      expect(input().getAttribute('aria-expanded')).toBe('true');
      expect(screen.getByRole('listbox', { name: '지역' })).toBe(listbox());
      expect(listbox()?.hidden).toBe(false);
    });

    it('활성 선택지는 aria-activedescendant로 가리키고 초점은 입력란에 남는다', () => {
      render(<Component label="지역" options={cities} />);
      input().focus();

      key('ArrowDown');
      expect(activeName()).toBe('서울특별시');
      expect(document.activeElement).toBe(input());
      expect(screen.getByRole('option', { name: '서울특별시' }).hasAttribute('data-active')).toBe(
        true,
      );
    });

    it('고른 선택지는 aria-selected="true"다', () => {
      render(<Component label="지역" options={cities} defaultValue="busan" />);

      expect(input()).toHaveProperty('value', '부산광역시');
      key('ArrowDown');
      expect(screen.getByRole('option', { name: '부산광역시' }).getAttribute('aria-selected')).toBe(
        'true',
      );
    });
  });

  describe('키보드 (입력란)', () => {
    it('글자를 치면 맞는 선택지만 보인다. 한글 첫소리로도 맞춘다. 맞는 것이 없으면 목록을 닫는다', () => {
      render(<Component label="지역" options={cities} />);

      type('광역');
      expect(shown()).toEqual(['부산광역시', '대구광역시']);
      type('ㅅ');
      expect(shown()).toEqual(['서울특별시', '세종특별자치시']);
      type('없는 곳');
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });

    it('자동 선택 없음: 글자를 쳐도 활성 선택지가 없고 Enter는 기본 동작(폼 제출)에 맡긴다', () => {
      render(<Component label="지역" options={cities} />);

      type('광역');
      expect(input().hasAttribute('aria-activedescendant')).toBe(false);
      expect(key('Enter')).toBe(true);
      expect(input().getAttribute('aria-expanded')).toBe('true');
    });

    it('자동 선택 있음: 목록이 뜨면 첫 선택지가 활성이고 Enter로 고른다', () => {
      const onChange = vi.fn();
      render(<Component label="지역" options={cities} autoSelect onChange={onChange} />);

      type('광역');
      expect(activeName()).toBe('부산광역시');
      expect(key('Enter')).toBe(false);
      expect(input()).toHaveProperty('value', '부산광역시');
      expect(onChange).toHaveBeenLastCalledWith('busan');
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });

    it('아래 화살표: 닫혀 있으면 열고 첫 선택지로, 열려 있으면 다음으로 가고 끝에서 처음으로 이어진다', () => {
      render(<Component label="지역" options={cities} />);

      key('ArrowDown');
      expect(input().getAttribute('aria-expanded')).toBe('true');
      expect(activeName()).toBe('서울특별시');
      key('ArrowDown');
      expect(activeName()).toBe('부산광역시');
      key('ArrowUp');
      key('ArrowUp');
      expect(activeName()).toBe('제주특별자치도');
      key('ArrowDown');
      expect(activeName()).toBe('서울특별시');
    });

    it('위 화살표: 닫혀 있으면 열고 마지막 선택지로 간다', () => {
      render(<Component label="지역" options={cities} />);

      key('ArrowUp');
      expect(activeName()).toBe('제주특별자치도');
    });

    it('Alt+아래는 활성 선택지 없이 열고, Alt+위는 활성 선택지를 고르고 닫는다', () => {
      render(<Component label="지역" options={cities} />);

      key('ArrowDown', { altKey: true });
      expect(input().getAttribute('aria-expanded')).toBe('true');
      expect(input().hasAttribute('aria-activedescendant')).toBe(false);
      key('ArrowDown');
      key('ArrowUp', { altKey: true });
      expect(input()).toHaveProperty('value', '서울특별시');
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });

    it('Enter는 활성 선택지를 입력란에 넣고 목록을 닫는다. 쓸 수 없는 선택지는 고르지 않는다', () => {
      const onChange = vi.fn();
      render(<Component label="지역" options={cities} onChange={onChange} />);

      key('ArrowUp');
      key('Enter');
      expect(onChange).not.toHaveBeenCalled();
      key('ArrowDown');
      key('ArrowDown');
      key('Enter');
      expect(input()).toHaveProperty('value', '부산광역시');
      expect(onChange).toHaveBeenLastCalledWith('busan');
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });

    it('Esc: 열려 있으면 목록만 닫고 글은 남긴다. 닫혀 있으면 입력란을 비운다', () => {
      render(<Component label="지역" options={cities} />);

      type('부산');
      fireEvent.keyDown(input(), { key: 'Escape' });
      expect(input().getAttribute('aria-expanded')).toBe('false');
      expect(input()).toHaveProperty('value', '부산');
      fireEvent.keyDown(input(), { key: 'Escape' });
      expect(input()).toHaveProperty('value', '');
    });

    it('목록이 열린 채 Esc를 누르면 감싼 요소(대화상자)로 퍼지지 않는다', () => {
      const outer = vi.fn();
      render(
        // eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 대화상자처럼 감싼 요소에 Esc가 퍼지는지 본다
        <div
          onKeyDown={(event) => {
            outer(event.key);
          }}
        >
          <Component label="지역" options={cities} />
        </div>,
      );

      key('ArrowDown');
      fireEvent.keyDown(input(), { key: 'Escape' });
      expect(outer).not.toHaveBeenCalledWith('Escape');
    });

    it('좌·우 화살표와 Home·End는 가상 초점을 입력란으로 돌린다(목록은 열린 채)', () => {
      render(<Component label="지역" options={cities} />);

      for (const name of ['ArrowLeft', 'ArrowRight', 'Home', 'End']) {
        key('ArrowDown');
        expect(activeName()).not.toBeNull();
        expect(key(name)).toBe(true);
        expect(input().hasAttribute('aria-activedescendant')).toBe(false);
        expect(input().getAttribute('aria-expanded')).toBe('true');
      }
    });

    it('한글 입력기가 조합 중인 키는 가로채지 않는다 (조합을 마치는 Enter로 고르지 않는다)', () => {
      const onChange = vi.fn();
      render(<Component label="지역" options={cities} autoSelect onChange={onChange} />);

      type('부');
      key('Enter', { isComposing: true });
      key('ArrowDown', { isComposing: true });
      expect(onChange).not.toHaveBeenCalled();
      expect(activeName()).toBe('부산광역시');
    });

    it('글을 고치면 고른 값이 풀린다', () => {
      const onChange = vi.fn();
      render(<Component label="지역" options={cities} defaultValue="busan" onChange={onChange} />);

      type('부산');
      expect(onChange).toHaveBeenLastCalledWith(null);
    });
  });

  describe('누름과 닫기', () => {
    it('선택지를 누르면 고르고 초점은 입력란에 남는다', () => {
      render(<Component label="지역" options={cities} />);
      input().focus();

      type('세');
      fireEvent.click(screen.getByRole('option', { name: '세종특별자치시' }));
      expect(input()).toHaveProperty('value', '세종특별자치시');
      expect(document.activeElement).toBe(input());
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });

    it('선택지 위에서 포인터를 움직이면 그 선택지가 활성 항목이 되고, Enter로 고른다', () => {
      render(<Component label="지역" options={cities} />);
      input().focus();

      key('ArrowDown');
      expect(activeName()).toBe('서울특별시');
      fireEvent.pointerMove(screen.getByRole('option', { name: '대구광역시' }), {
        pointerType: 'mouse',
      });
      expect(activeName()).toBe('대구광역시');
      expect(listbox()?.querySelectorAll('[data-active]')).toHaveLength(1);
      expect(document.activeElement).toBe(input());

      key('Enter');
      expect(input()).toHaveProperty('value', '대구광역시');
    });

    it('바깥을 누르면 고르지 않고 닫는다', () => {
      render(
        <>
          <Component label="지역" options={cities} />
          <p>바깥</p>
        </>,
      );

      type('부');
      fireEvent.pointerDown(screen.getByText('바깥'));
      expect(input().getAttribute('aria-expanded')).toBe('false');
      expect(input()).toHaveProperty('value', '부');
    });

    it('초점이 떠나면(Tab) 닫는다', () => {
      render(<Component label="지역" options={cities} />);

      type('부');
      fireEvent.blur(input());
      expect(input().getAttribute('aria-expanded')).toBe('false');
    });
  });

  describe('결과 수 알림', () => {
    it('입력이 멈춘 뒤 한 번 알리고, 같은 수면 다시 알리지 않는다', () => {
      vi.useFakeTimers();
      render(<Component label="지역" options={cities} />);
      const status = () =>
        document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="status"]`)?.textContent ?? '';

      type('광');
      act(() => {
        vi.advanceTimersByTime(300);
      });
      type('광역');
      act(() => {
        vi.advanceTimersByTime(COMBOBOX_ANNOUNCE_DELAY - 100);
      });
      expect(status()).toBe('');
      act(() => {
        vi.advanceTimersByTime(300);
      });
      expect(status()).toBe('검색 결과 2개');

      type('광역시');
      act(() => {
        vi.advanceTimersByTime(COMBOBOX_ANNOUNCE_DELAY + 200);
      });
      expect(status()).toBe('검색 결과 2개');
      type('없는 곳');
      act(() => {
        vi.advanceTimersByTime(COMBOBOX_ANNOUNCE_DELAY + 200);
      });
      expect(status()).toBe('검색 결과가 없습니다');
    });
  });

  describe('상태', () => {
    it('value·inputValue를 주면 밖에서 쥐고, filter=false면 받은 선택지를 그대로 보인다(서버에서 찾기)', () => {
      const onInputChange = vi.fn();
      function Controlled() {
        const [text, setText] = useState('');
        const [value, setValue] = useState<string | null>(null);
        const found = cities.filter((city) => city.value.startsWith(text));
        return (
          <>
            <Component
              label="지역"
              options={found}
              filter={false}
              value={value}
              onChange={setValue}
              inputValue={text}
              onInputChange={(next) => {
                onInputChange(next);
                setText(next);
              }}
            />
            <output>{value ?? '없음'}</output>
          </>
        );
      }
      render(<Controlled />);

      type('se');
      expect(onInputChange).toHaveBeenLastCalledWith('se');
      expect(shown()).toEqual(['서울특별시', '세종특별자치시']);
      key('ArrowDown');
      key('Enter');
      expect(screen.getByRole('status').textContent).toBe('seoul');
      expect(input()).toHaveProperty('value', '서울특별시');
    });
  });
});

describe('ui Combobox의 모양', () => {
  it('필수·도움말·오류를 다른 입력 칸처럼 연결한다', () => {
    render(
      <Combobox
        label="지역"
        options={cities}
        required
        help="시·도 이름을 치세요"
        error="지역을 고르세요"
      />,
    );

    expect((input() as HTMLInputElement).required).toBe(true);
    expect(input().getAttribute('aria-invalid')).toBe('true');
    const described = (input().getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent);
    expect(described).toEqual(['지역을 고르세요', '시·도 이름을 치세요']);
  });

  it('열기 버튼은 Tab이 멈추지 않고, 누르면 목록을 열며 초점은 입력란으로 간다', () => {
    render(<Combobox label="지역" options={cities} />);
    const button = screen.getByRole('button', { name: '선택지 보기' });

    expect(button.tabIndex).toBe(-1);
    expect(button.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(button);
    expect(input().getAttribute('aria-expanded')).toBe('true');
    expect(document.activeElement).toBe(input());
  });
  it('옆에 붙인 버튼(aside)은 입력란 다음 칸에 서고 초점 순서도 입력란 다음이다', () => {
    render(
      <Combobox
        label="지역"
        options={cities}
        help="시·도 이름을 치세요"
        error="지역을 고르세요"
        aside={<button type="button">더하기</button>}
      />,
    );
    const button = screen.getByRole('button', { name: '더하기' });

    // 입력란 칸(1열)과 버튼 칸(2열)이 한 줄이고, 도움말·오류는 입력란 칸 아래에 온다
    expect(input().parentElement?.className).toContain('col-start-1');
    expect(button.parentElement?.className).toContain('col-start-2');
    expect(input().compareDocumentPosition(button) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    const described = (input().getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent);
    expect(described).toEqual(['지역을 고르세요', '시·도 이름을 치세요']);
  });
});
