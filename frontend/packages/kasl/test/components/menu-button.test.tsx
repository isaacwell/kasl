// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { isCodeFocusTarget } from '../../src/headless/a11y/focus.tsx';
import { type MenuItem, MenuButton as HeadlessMenuButton } from '../../src/headless/MenuButton.tsx';
import { MenuButton } from '../../src/ui/MenuButton.tsx';

/*
 * APG Menu Button (https://www.w3.org/WAI/ARIA/apg/patterns/menu-button/)과 그 메뉴(APG Menu)의 키보드 표,
 * 역할·상태·속성 표를 그대로 옮긴 테스트다. Enter·Space는 기본 `<button>`이 누름으로 바꾸므로 여기서는 누름으로 보고,
 * 실제 키 입력은 E2E(`e2e/components/menu-button.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const button = () => screen.getByRole('button', { name: /^글 동작/ });
/** 메뉴 항목(menuitem, menuitemcheckbox, menuitemradio) */
const item = (name: string) => {
  const found = screen.getByText(name).closest<HTMLElement>('[role^="menuitem"]');
  if (found === null) throw new Error(`메뉴 항목이 아닙니다: ${name}`);
  return found;
};
const focused = () => document.activeElement?.textContent;
const key = (name: string, init: Partial<KeyboardEventInit> = {}) => {
  fireEvent.keyDown(document.activeElement ?? document.body, { key: name, ...init });
};

function Fixture({
  Component,
  onCopy = () => undefined,
  onRemove = () => undefined,
}: {
  Component: typeof HeadlessMenuButton | typeof MenuButton;
  onCopy?: () => void;
  onRemove?: () => void;
}) {
  const [pinned, setPinned] = useState(false);
  const [size, setSize] = useState('m');
  const items: MenuItem[] = [
    { id: 'copy', label: '복사', onSelect: onCopy },
    { id: 'move', label: '옮기기', onSelect: () => undefined },
    { id: 'remove', label: '삭제', onSelect: onRemove, disabled: true },
    { kind: 'separator', id: 'line' },
    {
      kind: 'checkbox',
      id: 'pin',
      label: '맨 위에 고정',
      checked: pinned,
      onCheckedChange: setPinned,
    },
    {
      kind: 'radio',
      id: 'size',
      label: '글자 크기',
      value: size,
      onValueChange: setSize,
      options: [
        { value: 's', label: '작게' },
        { value: 'm', label: '보통' },
      ],
    },
    {
      kind: 'submenu',
      id: 'share',
      label: '공유',
      items: [
        { id: 'mail', label: '전자우편', onSelect: () => undefined },
        { id: 'link', label: '링크 복사', onSelect: () => undefined },
      ],
    },
  ];
  return (
    <>
      <Component items={items}>글 동작</Component>
      <button type="button">다음 요소</button>
    </>
  );
}

describe.each([
  ['headless', HeadlessMenuButton],
  ['ui', MenuButton],
] as const)('%s MenuButton', (_, Component) => {
  describe('역할·속성', () => {
    it('버튼은 aria-haspopup="menu"이고 닫혀 있을 때 aria-expanded="false", 메뉴가 없다', () => {
      render(<Fixture Component={Component} />);

      expect(button().getAttribute('aria-haspopup')).toBe('menu');
      expect(button().getAttribute('aria-expanded')).toBe('false');
      expect(screen.queryByRole('menu')).toBeNull();
    });

    it('열리면 aria-expanded="true", aria-controls가 버튼 이름으로 불리는 menu를 가리킨다', () => {
      render(<Fixture Component={Component} />);

      fireEvent.click(button());
      const menu = screen.getByRole('menu', { name: /^글 동작/ });
      expect(button().getAttribute('aria-expanded')).toBe('true');
      expect(button().getAttribute('aria-controls')).toBe(menu.id);
    });

    it('항목은 menuitem·menuitemcheckbox·menuitemradio(group 안)이고 모두 tabindex=-1이다. 구분선은 separator', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      expect(screen.getAllByRole('menuitem').map((element) => element.textContent)).toEqual([
        '복사',
        '옮기기',
        '삭제',
        '공유',
      ]);
      expect(item('맨 위에 고정').getAttribute('role')).toBe('menuitemcheckbox');
      expect(item('맨 위에 고정').getAttribute('aria-checked')).toBe('false');
      expect(screen.getByRole('group', { name: '글자 크기' })).toBeDefined();
      expect(item('보통').getAttribute('aria-checked')).toBe('true');
      expect(item('작게').getAttribute('aria-checked')).toBe('false');
      expect(screen.getByRole('separator')).toBeDefined();
      const all = screen.getByRole('menu').querySelectorAll('button');
      expect([...all].every((element) => element.tabIndex === -1)).toBe(true);
    });

    it('쓸 수 없는 항목은 aria-disabled이고 초점은 받지만 실행되지 않는다', () => {
      const onRemove = vi.fn();
      render(<Fixture Component={Component} onRemove={onRemove} />);
      fireEvent.click(button());

      key('ArrowDown');
      key('ArrowDown');
      expect(focused()).toBe('삭제');
      expect(item('삭제').getAttribute('aria-disabled')).toBe('true');
      key('Enter');
      fireEvent.click(item('삭제'));
      expect(onRemove).not.toHaveBeenCalled();
      expect(screen.getByRole('menu')).toBeDefined();
    });

    it('하위 메뉴 항목은 aria-haspopup="menu"와 aria-expanded를 갖고, 하위 메뉴는 그 항목의 이름으로 불린다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      expect(item('공유').getAttribute('aria-haspopup')).toBe('menu');
      expect(item('공유').getAttribute('aria-expanded')).toBe('false');
      fireEvent.click(item('공유'));
      expect(item('공유').getAttribute('aria-expanded')).toBe('true');
      expect(screen.getByRole('menu', { name: '공유' })).toBeDefined();
    });
  });

  describe('키보드 (버튼)', () => {
    it('Enter·Space(누름)와 아래 화살표는 메뉴를 열고 첫 항목에 초점을 준다', () => {
      render(<Fixture Component={Component} />);

      fireEvent.click(button());
      expect(focused()).toBe('복사');
      key('Escape');
      fireEvent.keyDown(button(), { key: 'ArrowDown' });
      expect(focused()).toBe('복사');
    });

    it('위 화살표는 메뉴를 열고 마지막 항목에 초점을 준다', () => {
      render(<Fixture Component={Component} />);

      fireEvent.keyDown(button(), { key: 'ArrowUp' });
      expect(focused()).toBe('공유');
    });
  });

  describe('키보드 (메뉴)', () => {
    it('아래·위 화살표는 끝에서 이어지며 옮기고, Home·End는 처음과 끝으로 간다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      key('ArrowUp');
      expect(focused()).toBe('공유');
      key('ArrowDown');
      expect(focused()).toBe('복사');
      key('End');
      expect(focused()).toBe('공유');
      key('Home');
      expect(focused()).toBe('복사');
    });

    it('글자를 치면 그 글자로 시작하는 항목으로 간다(한글 첫소리 포함)', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      key('ㅇ');
      expect(focused()).toBe('옮기기');
    });

    it('Enter는 항목을 실행하고 메뉴를 닫은 뒤 버튼으로 돌아간다', () => {
      const onCopy = vi.fn();
      render(<Fixture Component={Component} onCopy={onCopy} />);
      fireEvent.click(button());

      key('Enter');
      expect(onCopy).toHaveBeenCalledOnce();
      expect(screen.queryByRole('menu')).toBeNull();
      expect(document.activeElement).toBe(button());
    });

    it('Esc는 메뉴를 닫고 버튼으로 돌아간다. 감싼 요소(대화상자)로 퍼지지 않는다', () => {
      const outer = vi.fn();
      render(
        // eslint-disable-next-line jsx-a11y/no-static-element-interactions -- 대화상자처럼 감싼 요소에 Esc가 퍼지는지 본다
        <div
          onKeyDown={(event) => {
            outer(event.key);
          }}
        >
          <Fixture Component={Component} />
        </div>,
      );
      fireEvent.click(button());

      key('Escape');
      expect(screen.queryByRole('menu')).toBeNull();
      expect(document.activeElement).toBe(button());
      expect(outer).not.toHaveBeenCalledWith('Escape');
    });

    it('Tab은 메뉴를 닫는다(초점은 버튼 자리에서 다음으로 이어진다)', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      key('Tab');
      expect(screen.queryByRole('menu')).toBeNull();
      expect(document.activeElement).toBe(button());
    });

    it('체크 항목: Space는 메뉴를 연 채 바꾸고, Enter는 바꾸고 닫는다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      item('맨 위에 고정').focus();
      key(' ');
      expect(item('맨 위에 고정').getAttribute('aria-checked')).toBe('true');
      key('Enter');
      expect(screen.queryByRole('menu')).toBeNull();
      fireEvent.click(button());
      expect(item('맨 위에 고정').getAttribute('aria-checked')).toBe('false');
    });

    it('라디오 항목: Space로 고르면 같은 묶음의 다른 항목이 풀린다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      item('작게').focus();
      key(' ');
      expect(item('작게').getAttribute('aria-checked')).toBe('true');
      expect(item('보통').getAttribute('aria-checked')).toBe('false');
    });

    it('하위 메뉴: 오른쪽 화살표·Enter로 열고 첫 항목으로, 왼쪽 화살표·Esc는 하위 메뉴만 닫고 상위 항목으로 간다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      key('End');
      key('ArrowRight');
      expect(focused()).toBe('전자우편');
      key('ArrowUp');
      expect(focused()).toBe('링크 복사');
      key('ArrowLeft');
      expect(screen.queryByRole('menu', { name: '공유' })).toBeNull();
      expect(focused()).toBe('공유');
      key('Enter');
      expect(focused()).toBe('전자우편');
      key('Escape');
      expect(focused()).toBe('공유');
      expect(screen.getByRole('menu', { name: /^글 동작/ })).toBeDefined();
    });

    it('메뉴 버튼의 첫 단 메뉴에서 좌·우 화살표(하위 메뉴가 없는 항목)는 아무것도 하지 않는다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      key('ArrowRight');
      key('ArrowLeft');
      expect(focused()).toBe('복사');
      expect(screen.getByRole('menu')).toBeDefined();
    });
  });

  describe('포인터', () => {
    it('항목 위에서 포인터를 움직이면 그 항목이 초점을 받는다(쓸 수 없는 항목도). 사용자 활동으로 세지 않는다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      fireEvent.pointerMove(item('옮기기'), { pointerType: 'mouse' });
      expect(focused()).toBe('옮기기');
      expect(isCodeFocusTarget(item('옮기기'))).toBe(true);
      fireEvent.pointerMove(item('삭제'), { pointerType: 'mouse' });
      expect(focused()).toBe('삭제');
      // 키보드는 포인터가 옮긴 자리에서 이어 간다
      key('ArrowDown');
      expect(focused()).toBe('맨 위에 고정');
    });

    it('포인터가 메뉴 위에 있는 동안 메뉴에 data-pointer가 붙고, 키를 누르거나 떠나면 떨어진다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());
      const menu = screen.getByRole('menu', { name: /^글 동작/ });

      fireEvent.pointerMove(item('옮기기'), { pointerType: 'mouse' });
      expect(menu.hasAttribute('data-pointer')).toBe(true);
      key('ArrowDown');
      expect(menu.hasAttribute('data-pointer')).toBe(false);
      fireEvent.pointerMove(item('삭제'), { pointerType: 'mouse' });
      expect(menu.hasAttribute('data-pointer')).toBe(true);
      fireEvent.pointerLeave(menu);
      expect(menu.hasAttribute('data-pointer')).toBe(false);
    });

    it('포인터를 올리기만 해서는 하위 메뉴를 열거나 닫지 않는다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      fireEvent.pointerMove(item('공유'), { pointerType: 'mouse' });
      expect(screen.queryByRole('menu', { name: '공유' })).toBeNull();
      fireEvent.click(item('공유'));
      expect(focused()).toBe('전자우편');
      // 하위 메뉴로 가는 길에 다른 항목을 지나도 하위 메뉴는 남는다
      fireEvent.pointerMove(item('보통'), { pointerType: 'mouse' });
      expect(screen.getByRole('menu', { name: '공유' })).toBeTruthy();
      fireEvent.pointerMove(item('링크 복사'), { pointerType: 'mouse' });
      expect(focused()).toBe('링크 복사');
    });

    it('터치로 끌 때는 초점을 옮기지 않는다', () => {
      render(<Fixture Component={Component} />);
      fireEvent.click(button());

      fireEvent.pointerMove(item('옮기기'), { pointerType: 'touch' });
      expect(focused()).toBe('복사');
    });
  });

  it('바깥을 누르면 닫힌다', () => {
    render(<Fixture Component={Component} />);
    fireEvent.click(button());

    fireEvent.pointerDown(screen.getByRole('button', { name: '다음 요소' }));
    expect(screen.queryByRole('menu')).toBeNull();
  });
});

describe('ui MenuButton의 모양', () => {
  it('화살표·체크 표시는 장식이라 이름에 들어가지 않는다', () => {
    render(<Fixture Component={MenuButton} />);

    expect(button().textContent).toBe('글 동작');
    expect(button().querySelector('svg')?.getAttribute('aria-hidden')).toBe('true');
    fireEvent.click(button());
    expect(item('보통').querySelector('svg')?.closest('[aria-hidden="true"]')).not.toBeNull();
    expect(item('작게').querySelector('svg')).toBeNull();
  });
});
