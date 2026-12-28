// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { Listbox as HeadlessListbox } from '../../src/headless/Listbox.tsx';
import { Listbox } from '../../src/ui/Listbox.tsx';

/*
 * APG Listbox (https://www.w3.org/WAI/ARIA/apg/patterns/listbox/)의 키보드 표(단일 선택, 다중 선택의 권장 모델)와
 * 역할·상태·속성 표를 그대로 옮긴 테스트다. 실제 키 입력과 모양은 E2E(`e2e/components/listbox.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
  vi.useRealTimers();
});

const options = [
  { value: 'apple', label: '사과' },
  { value: 'pear', label: '배' },
  { value: 'banana', label: '바나나' },
  { value: 'grape', label: '포도', disabled: true },
  { value: 'tangerine', label: '귤' },
];

const listbox = () => screen.getByRole('listbox', { name: '과일' });
const option = (name: string) => screen.getByRole('option', { name });
const activeName = () => {
  const id = listbox().getAttribute('aria-activedescendant');
  return id === null ? null : document.getElementById(id)?.textContent;
};
const selectedNames = () =>
  screen
    .getAllByRole('option')
    .filter((element) => element.getAttribute('aria-selected') === 'true')
    .map((element) => element.textContent);
const key = (name: string, init: Partial<KeyboardEventInit> = {}) => {
  fireEvent.keyDown(listbox(), { key: name, ...init });
};

describe.each([
  ['headless', HeadlessListbox],
  ['ui', Listbox],
] as const)('%s Listbox', (_, Component) => {
  describe('역할·속성', () => {
    it('listbox는 이름을 갖고 Tab으로 한 번 멈추며, 선택지는 option이다', () => {
      render(<Component label="과일" options={options} />);

      expect(listbox().tabIndex).toBe(0);
      expect(screen.getAllByRole('option')).toHaveLength(5);
      expect(listbox().hasAttribute('aria-multiselectable')).toBe(false);
    });

    it('단일 선택: 고른 선택지만 aria-selected="true"다', () => {
      render(<Component label="과일" options={options} defaultValue="pear" />);

      expect(option('배').getAttribute('aria-selected')).toBe('true');
      expect(option('사과').hasAttribute('aria-selected')).toBe(false);
    });

    it('다중 선택: aria-multiselectable이고 모든 선택지가 aria-selected를 true/false로 갖는다', () => {
      render(<Component label="과일" options={options} multiple defaultValue={['pear']} />);

      expect(listbox().getAttribute('aria-multiselectable')).toBe('true');
      expect(option('배').getAttribute('aria-selected')).toBe('true');
      expect(option('사과').getAttribute('aria-selected')).toBe('false');
    });

    it('초점을 받으면 aria-activedescendant가 활성 선택지를 가리키고, 초점이 떠나면 지운다', () => {
      render(<Component label="과일" options={options} />);

      expect(listbox().hasAttribute('aria-activedescendant')).toBe(false);
      fireEvent.focus(listbox());
      expect(activeName()).toBe('사과');
      expect(option('사과').hasAttribute('data-active')).toBe(true);
      fireEvent.blur(listbox());
      expect(listbox().hasAttribute('aria-activedescendant')).toBe(false);
    });

    it('쓸 수 없는 선택지는 aria-disabled이고 활성 항목은 되지만 골라지지 않는다', () => {
      render(<Component label="과일" options={options} multiple />);

      expect(option('포도').getAttribute('aria-disabled')).toBe('true');
      fireEvent.focus(listbox());
      key('End');
      key('ArrowUp');
      expect(activeName()).toBe('포도');
      key(' ');
      expect(selectedNames()).toEqual([]);
    });
  });

  describe('키보드 (단일 선택)', () => {
    it('처음 초점을 받으면 고른 선택지가 활성 항목이 되고, 초점만으로 고르지는 않는다', () => {
      const onChange = vi.fn();
      const { unmount } = render(
        <Component label="과일" options={options} defaultValue="banana" onChange={onChange} />,
      );
      fireEvent.focus(listbox());
      expect(activeName()).toBe('바나나');
      unmount();

      render(<Component label="과일" options={options} onChange={onChange} />);
      fireEvent.focus(listbox());
      expect(activeName()).toBe('사과');
      expect(onChange).not.toHaveBeenCalled();
    });

    it('아래·위 화살표는 한 칸 옮기며 고르고 끝에서 멈춘다. Home·End는 처음과 끝으로 간다', () => {
      render(<Component label="과일" options={options} />);
      fireEvent.focus(listbox());

      key('ArrowDown');
      expect(activeName()).toBe('배');
      expect(selectedNames()).toEqual(['배']);
      key('ArrowUp');
      key('ArrowUp');
      expect(activeName()).toBe('사과');
      key('End');
      expect(activeName()).toBe('귤');
      expect(selectedNames()).toEqual(['귤']);
      key('ArrowDown');
      expect(activeName()).toBe('귤');
      key('Home');
      expect(activeName()).toBe('사과');
    });

    it('selectionFollowsFocus=false면 화살표는 옮기기만 하고 Space로 고른다', () => {
      render(<Component label="과일" options={options} selectionFollowsFocus={false} />);
      fireEvent.focus(listbox());

      key('ArrowDown');
      expect(selectedNames()).toEqual([]);
      key(' ');
      expect(selectedNames()).toEqual(['배']);
    });

    it('글자를 치면 그 글자로 시작하는 선택지로 간다. 한글 첫소리와 같은 글자 반복도 된다', () => {
      render(<Component label="과일" options={options} />);
      fireEvent.focus(listbox());

      vi.useFakeTimers();
      key('ㄱ');
      expect(activeName()).toBe('귤');
      // 0.5초가 지나면 새 글자로 찾는다
      vi.advanceTimersByTime(600);
      key('ㅂ');
      key('ㅂ');
      expect(activeName()).toBe('바나나');
    });

    it('한글 입력기가 조합 중인 키는 가로채지 않는다', () => {
      render(<Component label="과일" options={options} />);
      fireEvent.focus(listbox());

      key('ArrowDown', { isComposing: true });
      expect(activeName()).toBe('사과');
    });

    it('선택지를 누르면 고르고 목록 상자가 초점을 받는다', () => {
      render(<Component label="과일" options={options} />);

      fireEvent.click(option('바나나'));
      expect(selectedNames()).toEqual(['바나나']);
      expect(document.activeElement).toBe(listbox());
      expect(activeName()).toBe('바나나');
    });
  });

  describe('키보드 (다중 선택)', () => {
    it('화살표는 옮기기만 하고 Space가 활성 선택지를 고르거나 푼다', () => {
      render(<Component label="과일" options={options} multiple />);
      fireEvent.focus(listbox());

      key('ArrowDown');
      expect(selectedNames()).toEqual([]);
      key(' ');
      key('ArrowDown');
      key(' ');
      expect(selectedNames()).toEqual(['배', '바나나']);
      key(' ');
      expect(selectedNames()).toEqual(['배']);
    });

    it('Shift+아래·위는 옮기면서 옮겨 간 선택지를 고르거나 푼다', () => {
      render(<Component label="과일" options={options} multiple />);
      fireEvent.focus(listbox());

      key('ArrowDown', { shiftKey: true });
      key('ArrowDown', { shiftKey: true });
      expect(activeName()).toBe('바나나');
      expect(selectedNames()).toEqual(['배', '바나나']);
      key('ArrowUp', { shiftKey: true });
      expect(selectedNames()).toEqual(['바나나']);
    });

    it('Shift+Space는 마지막으로 고른 선택지부터 활성 선택지까지 고른다(쓸 수 없는 것은 빼고)', () => {
      render(<Component label="과일" options={options} multiple />);
      fireEvent.focus(listbox());

      key(' ');
      key('End');
      key(' ', { shiftKey: true });
      expect(selectedNames()).toEqual(['사과', '배', '바나나', '귤']);
    });

    it('Ctrl+Shift+Home·End는 활성 선택지부터 처음·끝까지 고르고 그리로 옮긴다', () => {
      render(<Component label="과일" options={options} multiple />);
      fireEvent.focus(listbox());

      key('ArrowDown');
      key('ArrowDown');
      key('End', { ctrlKey: true, shiftKey: true });
      expect(activeName()).toBe('귤');
      expect(selectedNames()).toEqual(['바나나', '귤']);
      key('Home', { ctrlKey: true, shiftKey: true });
      expect(activeName()).toBe('사과');
      expect(selectedNames()).toEqual(['사과', '배', '바나나', '귤']);
    });

    it('Ctrl+A는 모두 고르고, 모두 골랐으면 모두 푼다', () => {
      render(<Component label="과일" options={options} multiple />);
      fireEvent.focus(listbox());

      key('a', { ctrlKey: true });
      expect(selectedNames()).toEqual(['사과', '배', '바나나', '귤']);
      key('a', { ctrlKey: true });
      expect(selectedNames()).toEqual([]);
    });

    it('Shift를 누른 채 선택지를 누르면 마지막으로 고른 것부터 거기까지 고른다', () => {
      render(<Component label="과일" options={options} multiple />);

      fireEvent.click(option('사과'));
      fireEvent.click(option('바나나'), { shiftKey: true });
      expect(selectedNames()).toEqual(['사과', '배', '바나나']);
    });
  });

  describe('상태', () => {
    it('value를 주면 밖에서 상태를 쥐고 onChange로 바뀔 값을 알린다 (단일·다중)', () => {
      const onSingle = vi.fn();
      const onMultiple = vi.fn();
      function Controlled() {
        const [one, setOne] = useState<string | null>('pear');
        const [many, setMany] = useState<readonly string[]>(['apple']);
        return (
          <>
            <Component
              label="과일"
              options={options}
              value={one}
              onChange={(next) => {
                onSingle(next);
                setOne(next);
              }}
            />
            <Component
              label="여러 과일"
              options={options}
              multiple
              value={many}
              onChange={(next) => {
                onMultiple(next);
                setMany(next);
              }}
            />
          </>
        );
      }
      render(<Controlled />);

      const one = within(listbox());
      fireEvent.click(one.getByRole('option', { name: '바나나' }));
      expect(onSingle).toHaveBeenLastCalledWith('banana');
      expect(one.getByRole('option', { name: '바나나' }).getAttribute('aria-selected')).toBe(
        'true',
      );

      const many = screen.getByRole('listbox', { name: '여러 과일' });
      fireEvent.click(many.querySelectorAll('[role="option"]')[4] as HTMLElement);
      expect(onMultiple).toHaveBeenLastCalledWith(['apple', 'tangerine']);
    });
  });
});

describe.each([
  ['headless', HeadlessListbox],
  ['ui', Listbox],
] as const)('%s Listbox: 포인터', (_, Component) => {
  const activeOptions = () =>
    screen.getAllByRole('option').filter((element) => element.hasAttribute('data-active'));
  const hoveredOptions = () =>
    screen
      .getAllByRole('option')
      .filter((element) => element.hasAttribute('data-hover'))
      .map((element) => element.textContent);

  it('마우스를 움직이면 그 선택지에 마우스 표시(data-hover)만 그리고, 활성 항목은 옮기지 않으며 고르지도 않는다', () => {
    render(<Component label="과일" options={options} defaultValue="pear" />);
    act(() => {
      listbox().focus();
    });
    expect(activeName()).toBe('배');

    fireEvent.pointerMove(option('바나나'), { pointerType: 'mouse' });
    expect(activeName()).toBe('배');
    expect(selectedNames()).toEqual(['배']);
    expect(listbox().hasAttribute('data-pointer')).toBe(true);
    // 표시는 하나: 마우스로 쓰는 동안 활성 표시는 숨긴다
    expect(hoveredOptions()).toEqual(['바나나']);
    expect(activeOptions()).toEqual([]);
  });

  it('쓸 수 없는 선택지는 마우스에 반응하지 않고 활성 표시가 그대로 보인다', () => {
    render(<Component label="과일" options={options} />);
    act(() => {
      listbox().focus();
    });

    fireEvent.pointerMove(option('포도'), { pointerType: 'mouse' });
    expect(hoveredOptions()).toEqual([]);
    expect(activeOptions().map((element) => element.textContent)).toEqual(['사과']);
  });

  it('마우스가 활성 선택지 위에 있거나 목록을 떠나면 활성 표시가 보인다. 다른 선택지 위에서만 숨는다', () => {
    render(<Component label="과일" options={options} defaultValue="pear" />);
    act(() => {
      listbox().focus();
    });

    fireEvent.pointerMove(option('배'), { pointerType: 'mouse' });
    expect(hoveredOptions()).toEqual(['배']);
    expect(activeOptions().map((element) => element.textContent)).toEqual(['배']);

    fireEvent.pointerMove(option('귤'), { pointerType: 'mouse' });
    expect(activeOptions()).toEqual([]);

    fireEvent.pointerLeave(listbox());
    expect(hoveredOptions()).toEqual([]);
    expect(activeOptions().map((element) => element.textContent)).toEqual(['배']);
  });

  it('초점이 밖에 있어도 마우스는 표시만 옮기고, Tab으로 들어오면 원래 활성 자리에서 시작하며 마우스 모드가 꺼진다', () => {
    render(
      <>
        <button type="button">앞</button>
        <Component label="과일" options={options} defaultValue="pear" />
      </>,
    );

    fireEvent.pointerMove(option('귤'), { pointerType: 'mouse' });
    expect(hoveredOptions()).toEqual(['귤']);
    expect(activeOptions()).toEqual([]);
    expect(listbox().hasAttribute('aria-activedescendant')).toBe(false);

    // 마우스가 떠나면 마우스 표시만 지운다. 마우스 모드(data-pointer)는 남는다
    fireEvent.pointerLeave(listbox());
    expect(hoveredOptions()).toEqual([]);
    expect(listbox().hasAttribute('data-pointer')).toBe(true);

    // 밖에서 키보드로 들어오면(:focus-visible) 마우스 모드를 끈다
    act(() => {
      screen.getByRole('button', { name: '앞' }).focus();
    });
    act(() => {
      listbox().focus();
    });
    expect(listbox().matches(':focus-visible')).toBe(true);
    expect(activeName()).toBe('배');
    expect(listbox().hasAttribute('data-pointer')).toBe(false);
    expect(activeOptions().map((element) => element.textContent)).toEqual(['배']);
  });

  it('누른 선택지가 활성 항목이 되고 그 표시가 보인다(마우스 모드를 끈다). 키를 누르면 마우스 표시가 꺼지고 그 자리에서 이어 간다', () => {
    render(<Component label="과일" options={options} />);
    fireEvent.pointerMove(option('배'), { pointerType: 'mouse' });
    fireEvent.click(option('배'));
    expect(listbox()).toBe(document.activeElement);
    expect(activeName()).toBe('배');
    expect(selectedNames()).toEqual(['배']);
    expect(listbox().hasAttribute('data-pointer')).toBe(false);
    expect(hoveredOptions()).toEqual([]);
    expect(activeOptions().map((element) => element.textContent)).toEqual(['배']);

    // 다른 선택지 위로 옮기면 그 선택지만 그린다(활성은 그대로)
    fireEvent.pointerMove(option('귤'), { pointerType: 'mouse' });
    expect(activeName()).toBe('배');
    expect(hoveredOptions()).toEqual(['귤']);
    expect(activeOptions()).toEqual([]);

    key('ArrowDown');
    expect(listbox().hasAttribute('data-pointer')).toBe(false);
    expect(activeName()).toBe('바나나');
    expect(hoveredOptions()).toEqual([]);
    expect(activeOptions().map((element) => element.textContent)).toEqual(['바나나']);

    // 마우스를 다시 움직이면 그 자리에 마우스 표시를 다시 그린다
    fireEvent.pointerMove(option('귤'), { pointerType: 'mouse' });
    expect(listbox().hasAttribute('data-pointer')).toBe(true);
    expect(hoveredOptions()).toEqual(['귤']);
    expect(activeOptions()).toEqual([]);
  });

  it('터치로 끌 때는 마우스 표시도 활성 항목도 옮기지 않는다(스크롤)', () => {
    render(<Component label="과일" options={options} />);
    act(() => {
      listbox().focus();
    });

    fireEvent.pointerMove(option('귤'), { pointerType: 'touch' });
    expect(activeName()).toBe('사과');
    expect(listbox().hasAttribute('data-pointer')).toBe(false);
    expect(hoveredOptions()).toEqual([]);
  });
});

describe('ui Listbox의 모양', () => {
  it('보이는 제목이 목록 상자의 이름이고, 도움말이 설명으로 연결된다', () => {
    render(<Listbox label="과일" options={options} help="여러 개를 고를 수 있습니다" multiple />);

    const description = document.getElementById(listbox().getAttribute('aria-describedby') ?? '');
    expect(description?.textContent).toBe('여러 개를 고를 수 있습니다');
    expect(screen.getByText('과일').tagName).toBe('DIV');
  });

  it('고른 선택지에는 체크 표시가 있다(장식이라 이름에 들어가지 않는다)', () => {
    render(<Listbox label="과일" options={options} defaultValue="pear" />);

    const icon = option('배').querySelector('svg');
    expect(icon?.closest('[aria-hidden="true"]')).not.toBeNull();
    expect(option('배').hasAttribute('data-selected')).toBe(true);
  });
});
