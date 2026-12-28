// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { TreeView as HeadlessTreeView, type TreeViewNode } from '../../src/headless/TreeView.tsx';
import { TreeView } from '../../src/ui/TreeView.tsx';

/*
 * APG Tree View (https://www.w3.org/WAI/ARIA/apg/patterns/treeview/)의 키보드 표(단일·다중 선택)와 역할·속성 표를 옮긴 테스트다.
 * 초점은 트리(`tree`)에 있고 활성 노드는 `aria-activedescendant`가 가리킨다. 실제 키 입력은 E2E(`e2e/components/tree-view.spec.ts`).
 */

afterEach(() => {
  cleanup();
});

const nodes: readonly TreeViewNode[] = [
  {
    id: 'fruits',
    label: 'Fruits',
    children: [
      { id: 'apple', label: 'Apple' },
      { id: 'banana', label: 'Banana' },
      { id: 'cherry', label: 'Cherry', disabled: true },
    ],
  },
  {
    id: 'veg',
    label: 'Vegetables',
    children: [{ id: 'carrot', label: 'Carrot' }],
  },
  { id: 'nuts', label: '호두' },
];

const tree = () => screen.getByRole('tree');
/*
 * 노드의 이름은 내용에서 짓고 브라우저(와 Playwright)는 자식 묶음(group)의 글을 넣지 않는다. jsdom의 이름 계산은 자식 글까지
 * 넣으므로 여기서는 노드 줄(첫 자식 요소)의 글로 찾는다. 브라우저에서의 이름은 E2E의 구조 스냅샷이 본다.
 */
const rowText = (element: Element | null | undefined) =>
  element?.firstElementChild?.textContent ?? null;
const findItem = (name: string) =>
  screen.queryAllByRole('treeitem').find((element) => rowText(element) === name) ?? null;
const item = (name: string) => {
  const found = findItem(name);
  if (found === null) throw new Error(`treeitem ${name} not found`);
  return found;
};
const activeName = () =>
  rowText(document.getElementById(tree().getAttribute('aria-activedescendant') ?? ''));
const press = (key: string, init: Record<string, unknown> = {}) => {
  fireEvent.keyDown(tree(), { key, ...init });
};

describe.each([
  ['headless', HeadlessTreeView],
  ['ui', TreeView],
] as const)('%s TreeView', (_, Component) => {
  describe('역할·속성', () => {
    it('묶음은 이름이 있는 tree, 노드는 treeitem, 자식 묶음은 group이고 부모 노드가 품는다', () => {
      render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);

      expect(screen.getByRole('tree', { name: 'Food' })).toBeTruthy();
      const group = screen.getByRole('group');
      expect(item('Fruits').contains(group)).toBe(true);
      expect(item('Apple').parentElement).toBe(group);
      expect(screen.getAllByRole('treeitem').map((element) => element.id)).toHaveLength(6);
    });

    it('aria-level, aria-setsize, aria-posinset을 둔다', () => {
      render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);

      expect(item('Fruits').getAttribute('aria-level')).toBe('1');
      expect(item('Fruits').getAttribute('aria-setsize')).toBe('3');
      expect(item('Fruits').getAttribute('aria-posinset')).toBe('1');
      expect(item('Banana').getAttribute('aria-level')).toBe('2');
      expect(item('Banana').getAttribute('aria-posinset')).toBe('2');
      expect(item('Banana').getAttribute('aria-setsize')).toBe('3');
    });

    it('부모 노드만 aria-expanded를 갖는다. 접힌 자식은 DOM에 없다', () => {
      render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);

      expect(item('Fruits').getAttribute('aria-expanded')).toBe('true');
      expect(item('Vegetables').getAttribute('aria-expanded')).toBe('false');
      expect(item('Apple').hasAttribute('aria-expanded')).toBe(false);
      expect(findItem('Carrot')).toBeNull();
    });

    it('고를 수 있으면 모든 노드에 aria-selected를 두고, 다중이면 tree에 aria-multiselectable', () => {
      const { unmount } = render(<Component label="Food" nodes={nodes} defaultValue={['nuts']} />);
      expect(item('호두').getAttribute('aria-selected')).toBe('true');
      expect(item('Fruits').getAttribute('aria-selected')).toBe('false');
      expect(tree().hasAttribute('aria-multiselectable')).toBe(false);
      unmount();

      render(<Component label="Food" nodes={nodes} selectionMode="multiple" />);
      expect(tree().getAttribute('aria-multiselectable')).toBe('true');
    });

    it('selectionMode="none"이면 aria-selected를 두지 않는다', () => {
      render(<Component label="Food" nodes={nodes} selectionMode="none" />);
      expect(item('Fruits').hasAttribute('aria-selected')).toBe(false);
    });

    it('쓸 수 없는 노드는 aria-disabled이고 고를 수 없다', () => {
      render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);
      expect(item('Cherry').getAttribute('aria-disabled')).toBe('true');
      fireEvent.click(item('Cherry'));
      expect(item('Cherry').getAttribute('aria-selected')).toBe('false');
    });

    it('보이는 제목이 있으면 aria-labelledby로 이름을 짓는다', () => {
      render(
        <>
          <h3 id="heading">Pantry</h3>
          <Component labelledBy="heading" nodes={nodes} />
        </>,
      );
      expect(screen.getByRole('tree', { name: 'Pantry' })).toBeTruthy();
    });
  });

  describe('키보드', () => {
    it('트리는 Tab이 한 번 멈추는 요소이고, 들어오면 고른 노드(없으면 첫 노드)가 활성이다', () => {
      const { unmount } = render(<Component label="Food" nodes={nodes} />);
      expect(tree().tabIndex).toBe(0);
      fireEvent.focus(tree());
      expect(activeName()).toBe('Fruits');
      unmount();

      render(<Component label="Food" nodes={nodes} defaultValue={['nuts']} />);
      fireEvent.focus(tree());
      expect(activeName()).toBe('호두');
    });

    it('아래·위 화살표는 펼치거나 접지 않고 보이는 노드 사이를 옮긴다. 끝에서 멈춘다', () => {
      render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);
      fireEvent.focus(tree());
      press('ArrowDown');
      expect(activeName()).toBe('Apple');
      press('ArrowUp');
      press('ArrowUp');
      expect(activeName()).toBe('Fruits');
      press('End');
      expect(activeName()).toBe('호두');
      press('ArrowDown');
      expect(activeName()).toBe('호두');
      press('Home');
      expect(activeName()).toBe('Fruits');
      expect(item('Fruits').getAttribute('aria-expanded')).toBe('true');
    });

    it('오른쪽 화살표: 닫힌 부모는 펼치고(초점 그대로), 열린 부모는 첫 자식으로, 끝 노드는 아무 일 없음', () => {
      render(<Component label="Food" nodes={nodes} />);
      fireEvent.focus(tree());
      press('ArrowRight');
      expect(item('Fruits').getAttribute('aria-expanded')).toBe('true');
      expect(activeName()).toBe('Fruits');
      press('ArrowRight');
      expect(activeName()).toBe('Apple');
      press('ArrowRight');
      expect(activeName()).toBe('Apple');
    });

    it('왼쪽 화살표: 열린 부모는 접고, 자식은 부모로, 맨 위의 닫힌 노드는 아무 일 없음', () => {
      render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);
      fireEvent.focus(tree());
      press('ArrowDown');
      press('ArrowLeft');
      expect(activeName()).toBe('Fruits');
      press('ArrowLeft');
      expect(item('Fruits').getAttribute('aria-expanded')).toBe('false');
      press('ArrowLeft');
      expect(activeName()).toBe('Fruits');
    });

    it('*는 같은 단계의 형제를 모두 펼친다', () => {
      render(<Component label="Food" nodes={nodes} />);
      fireEvent.focus(tree());
      press('*');
      expect(item('Fruits').getAttribute('aria-expanded')).toBe('true');
      expect(item('Vegetables').getAttribute('aria-expanded')).toBe('true');
    });

    it('글자를 치면 그 글자로 시작하는 다음 노드로 간다. 한글은 첫소리로도 찾는다', () => {
      render(<Component label="Food" nodes={nodes} />);
      fireEvent.focus(tree());
      vi.useFakeTimers();
      try {
        press('v');
        expect(activeName()).toBe('Vegetables');
        // 이어 친 글자로 보지 않게 시간을 넘긴다
        vi.advanceTimersByTime(600);
        press('ㅎ');
        expect(activeName()).toBe('호두');
      } finally {
        vi.useRealTimers();
      }
    });

    it('입력기 조합 중인 키는 쓰지 않는다', () => {
      render(<Component label="Food" nodes={nodes} />);
      fireEvent.focus(tree());
      press('ArrowDown', { isComposing: true });
      expect(activeName()).toBe('Fruits');
    });

    it('단일 선택: 화살표는 고르지 않고 Space·Enter가 고른다. Enter는 부모 노드를 펼치고 접기도 한다', () => {
      const onActivate = vi.fn();
      render(<Component label="Food" nodes={nodes} onActivate={onActivate} />);
      fireEvent.focus(tree());
      press('ArrowDown');
      expect(item('Vegetables').getAttribute('aria-selected')).toBe('false');
      press(' ');
      expect(item('Vegetables').getAttribute('aria-selected')).toBe('true');
      press('ArrowUp');
      press('Enter');
      expect(item('Fruits').getAttribute('aria-selected')).toBe('true');
      expect(item('Vegetables').getAttribute('aria-selected')).toBe('false');
      expect(item('Fruits').getAttribute('aria-expanded')).toBe('true');
      expect(onActivate).toHaveBeenLastCalledWith('fruits');
    });

    it('다중 선택: Space는 고름을 바꾸고, Shift+아래·위는 옮기며 바꾼다', () => {
      render(
        <Component
          label="Food"
          nodes={nodes}
          selectionMode="multiple"
          defaultExpanded={['fruits']}
        />,
      );
      fireEvent.focus(tree());
      press(' ');
      expect(item('Fruits').getAttribute('aria-selected')).toBe('true');
      press(' ');
      expect(item('Fruits').getAttribute('aria-selected')).toBe('false');
      press('ArrowDown', { shiftKey: true });
      expect(activeName()).toBe('Apple');
      expect(item('Apple').getAttribute('aria-selected')).toBe('true');
      press('ArrowDown', { shiftKey: true });
      expect(item('Banana').getAttribute('aria-selected')).toBe('true');
      expect(item('Apple').getAttribute('aria-selected')).toBe('true');
    });

    it('다중 선택: Shift+Space는 마지막으로 고른 노드부터 이어서 고른다', () => {
      render(<Component label="Food" nodes={nodes} selectionMode="multiple" />);
      fireEvent.focus(tree());
      press(' ');
      press('End');
      press(' ', { shiftKey: true });
      expect(item('Fruits').getAttribute('aria-selected')).toBe('true');
      expect(item('Vegetables').getAttribute('aria-selected')).toBe('true');
      expect(item('호두').getAttribute('aria-selected')).toBe('true');
    });

    it('다중 선택: Ctrl+Shift+End·Home은 지금 노드부터 끝·처음까지 고르고 옮긴다', () => {
      render(<Component label="Food" nodes={nodes} selectionMode="multiple" />);
      fireEvent.focus(tree());
      press('ArrowDown');
      press('End', { ctrlKey: true, shiftKey: true });
      expect(activeName()).toBe('호두');
      expect(item('Fruits').getAttribute('aria-selected')).toBe('false');
      expect(item('Vegetables').getAttribute('aria-selected')).toBe('true');
      expect(item('호두').getAttribute('aria-selected')).toBe('true');
      press('Home', { ctrlKey: true, shiftKey: true });
      expect(item('Fruits').getAttribute('aria-selected')).toBe('true');
    });

    it('다중 선택: Ctrl+A는 쓸 수 없는 노드를 빼고 모두 고른다(접힌 노드 포함)', () => {
      const onChange = vi.fn();
      render(<Component label="Food" nodes={nodes} selectionMode="multiple" onChange={onChange} />);
      fireEvent.focus(tree());
      press('a', { ctrlKey: true });
      expect(onChange).toHaveBeenLastCalledWith([
        'fruits',
        'apple',
        'banana',
        'veg',
        'carrot',
        'nuts',
      ]);
    });
  });

  describe('상태', () => {
    it('노드를 누르면 활성이 되고 고르며, 부모 노드는 펼치고 접는다', () => {
      render(<Component label="Food" nodes={nodes} />);
      fireEvent.click(item('Vegetables'));
      expect(activeName()).toBe('Vegetables');
      expect(item('Vegetables').getAttribute('aria-selected')).toBe('true');
      expect(item('Vegetables').getAttribute('aria-expanded')).toBe('true');
      fireEvent.click(item('Carrot'));
      expect(item('Vegetables').getAttribute('aria-expanded')).toBe('true');
      expect(item('Carrot').getAttribute('aria-selected')).toBe('true');
    });

    it('value·expanded를 주면 밖에서 상태를 쥐고 onChange·onExpandedChange로 알린다', () => {
      const onChange = vi.fn();
      const onExpandedChange = vi.fn();
      function Controlled() {
        const [value, setValue] = useState<readonly string[]>(['nuts']);
        const [expanded, setExpanded] = useState<readonly string[]>([]);
        return (
          <Component
            label="Food"
            nodes={nodes}
            value={value}
            onChange={(next) => {
              onChange(next);
              setValue(next);
            }}
            expanded={expanded}
            onExpandedChange={(next) => {
              onExpandedChange(next);
              setExpanded(next);
            }}
          />
        );
      }
      render(<Controlled />);
      expect(item('호두').getAttribute('aria-selected')).toBe('true');
      fireEvent.focus(tree());
      expect(activeName()).toBe('호두');
      press('Home');
      press('ArrowRight');
      expect(onExpandedChange).toHaveBeenLastCalledWith(['fruits']);
      press(' ');
      expect(onChange).toHaveBeenLastCalledWith(['fruits']);
      expect(item('Fruits').getAttribute('aria-selected')).toBe('true');
    });
  });
});

describe.each([
  ['headless', HeadlessTreeView],
  ['ui', TreeView],
] as const)('%s TreeView: 포인터', (_, Component) => {
  const marked = (attribute: string) =>
    [...tree().querySelectorAll(`[${attribute}]`)].map((row) => row.textContent);
  const move = (name: string, pointerType = 'mouse') => {
    fireEvent.pointerMove(item(name).firstElementChild as Element, { pointerType });
  };

  it('마우스를 움직이면 그 노드 줄에 마우스 표시(data-hover)만 그리고(펼친 부모 안에서는 가장 안쪽 노드), 활성 노드는 옮기지 않으며 고르지도 않는다', () => {
    const onChange = vi.fn();
    render(
      <Component label="Food" nodes={nodes} defaultExpanded={['fruits']} onChange={onChange} />,
    );
    fireEvent.focus(tree());
    expect(activeName()).toBe('Fruits');
    expect(marked('data-active')).toEqual(['Fruits']);

    move('Banana');
    expect(activeName()).toBe('Fruits');
    expect(tree().hasAttribute('data-pointer')).toBe(true);
    expect(marked('data-hover')).toEqual(['Banana']);
    // 표시는 하나: 마우스로 쓰는 동안 활성 표시는 숨긴다
    expect(marked('data-active')).toEqual([]);
    move('Fruits');
    expect(marked('data-hover')).toEqual(['Fruits']);
    expect(onChange).not.toHaveBeenCalled();
  });

  it('마우스로 노드를 누르면 그 노드가 활성이 되고 골라지며 그 표시가 보인다. 키를 누르면 마우스 표시를 지우고 그 노드에서 이어 간다', () => {
    const onChange = vi.fn();
    render(<Component label="Food" nodes={nodes} onChange={onChange} />);
    move('Vegetables');
    fireEvent.focus(tree());
    fireEvent.click(item('Vegetables'));
    expect(activeName()).toBe('Vegetables');
    expect(onChange).toHaveBeenLastCalledWith(['veg']);
    // 누르면 마우스 모드를 끄고 누른 노드의 활성 표시를 그린다(마우스로 눌러 :focus-visible이 아니어도)
    expect(tree().hasAttribute('data-pointer')).toBe(false);
    expect(marked('data-hover')).toEqual([]);
    expect(marked('data-active')).toEqual(['Vegetables']);

    // 누른 노드 위에서 움직이면 표시는 그대로 하나다
    move('Vegetables');
    expect(marked('data-active')).toEqual(['Vegetables']);

    move('호두');
    expect(activeName()).toBe('Vegetables');
    expect(marked('data-hover')).toEqual(['호두']);
    expect(marked('data-active')).toEqual([]);

    press('ArrowDown');
    expect(tree().hasAttribute('data-pointer')).toBe(false);
    expect(marked('data-hover')).toEqual([]);
    expect(activeName()).toBe('Carrot');
    expect(marked('data-active')).toEqual(['Carrot']);

    // 마우스를 다시 움직이면 그 자리에 다시 그린다
    move('호두');
    expect(marked('data-hover')).toEqual(['호두']);
    expect(marked('data-active')).toEqual([]);
  });

  it('마우스가 트리를 떠나면 활성 표시가 다시 보이고, 쓸 수 없는 노드 위에서는 활성 표시가 그대로다', () => {
    render(<Component label="Food" nodes={nodes} defaultExpanded={['fruits']} />);
    fireEvent.focus(tree());
    move('Banana');
    expect(marked('data-active')).toEqual([]);
    fireEvent.pointerLeave(tree());
    expect(marked('data-hover')).toEqual([]);
    expect(marked('data-active')).toEqual(['Fruits']);
    move('Cherry');
    expect(marked('data-hover')).toEqual([]);
    expect(marked('data-active')).toEqual(['Fruits']);
  });

  it('마우스가 떠나면 마우스 표시만 지우고 마우스 모드(data-pointer)는 남긴다. Tab으로 들어오면 끈다', () => {
    render(
      <>
        <button type="button">앞</button>
        <Component label="Food" nodes={nodes} />
      </>,
    );
    move('호두');
    fireEvent.pointerLeave(tree());
    expect(marked('data-hover')).toEqual([]);
    expect(tree().hasAttribute('data-pointer')).toBe(true);

    act(() => {
      screen.getByRole('button', { name: '앞' }).focus();
    });
    act(() => {
      tree().focus();
    });
    expect(tree().matches(':focus-visible')).toBe(true);
    expect(tree().hasAttribute('data-pointer')).toBe(false);
    expect(activeName()).toBe('Fruits');
    expect(marked('data-active')).toEqual(['Fruits']);
  });

  it('터치로 끌 때는 마우스 표시도 활성 노드도 옮기지 않는다', () => {
    render(<Component label="Food" nodes={nodes} />);
    fireEvent.focus(tree());

    move('호두', 'touch');
    expect(activeName()).toBe('Fruits');
    expect(tree().hasAttribute('data-pointer')).toBe(false);
    expect(marked('data-hover')).toEqual([]);
  });
});

describe('ui TreeView의 모양', () => {
  it('펼침 화살표와 체크 표시는 장식이라 노드 이름에 들어가지 않는다', () => {
    render(<TreeView label="Food" nodes={nodes} defaultValue={['fruits']} />);
    const row = item('Fruits').firstElementChild;
    expect(row?.querySelectorAll('svg[aria-hidden="true"]')).toHaveLength(2);
    expect(item('Fruits').getAttribute('aria-selected')).toBe('true');
  });

  it('자식 없는 노드의 화살표 자리에는 장식 점을 둔다(부모 노드에는 없다)', () => {
    render(<TreeView label="Food" nodes={nodes} defaultExpanded={['fruits']} />);
    const slot = (name: string) => item(name).firstElementChild?.firstElementChild;

    expect(slot('Apple')?.getAttribute('aria-hidden')).toBe('true');
    expect(slot('Apple')?.querySelector('svg')).toBeNull();
    expect(slot('Apple')?.childElementCount).toBe(1);
    expect(slot('Fruits')?.querySelector('svg')).not.toBeNull();
  });
});
