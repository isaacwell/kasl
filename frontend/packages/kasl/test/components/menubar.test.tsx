// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { type MenubarItem, Menubar as HeadlessMenubar } from '../../src/headless/Menubar.tsx';
import { Menubar } from '../../src/ui/Menubar.tsx';

/*
 * APG Menu and Menubar (https://www.w3.org/WAI/ARIA/apg/patterns/menubar/)의 키보드 표(메뉴 막대, 메뉴, 하위 메뉴)와
 * 역할·상태·속성 표를 그대로 옮긴 테스트다. 메뉴 하나의 세부(체크·라디오 항목, Esc 퍼짐)는 메뉴 버튼 테스트와 같은 부품이라
 * 여기서는 메뉴 막대와 이어지는 동작만 본다. 실제 키 입력은 E2E(`e2e/components/menubar.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const bar = (name: string) => screen.getByRole('menuitem', { name });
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
  onSave = () => undefined,
}: {
  Component: typeof HeadlessMenubar | typeof Menubar;
  onSave?: () => void;
}) {
  const [wrap, setWrap] = useState(true);
  const [zoom, setZoom] = useState('100');
  const items: MenubarItem[] = [
    {
      kind: 'submenu',
      id: 'file',
      label: '파일',
      items: [
        { id: 'save', label: '저장', onSelect: onSave },
        {
          kind: 'submenu',
          id: 'export',
          label: '내보내기',
          items: [
            { id: 'pdf', label: 'PDF', onSelect: () => undefined },
            { id: 'hwp', label: '한글 문서', onSelect: () => undefined },
          ],
        },
        { id: 'print', label: '인쇄', onSelect: () => undefined },
      ],
    },
    {
      kind: 'submenu',
      id: 'view',
      label: '보기',
      items: [
        { kind: 'checkbox', id: 'wrap', label: '줄 바꿈', checked: wrap, onCheckedChange: setWrap },
        {
          kind: 'radio',
          id: 'zoom',
          label: '확대',
          value: zoom,
          onValueChange: setZoom,
          options: [
            { value: '100', label: '100%' },
            { value: '200', label: '200%' },
          ],
        },
      ],
    },
    { id: 'help', label: '도움말', onSelect: () => undefined },
  ];
  return (
    <>
      <Component label="편집기" items={items} />
      <button type="button">다음 요소</button>
    </>
  );
}

describe.each([
  ['headless', HeadlessMenubar],
  ['ui', Menubar],
] as const)('%s Menubar', (_, Component) => {
  describe('역할·속성', () => {
    it('menubar는 이름을 갖고, 항목은 menuitem이며 Tab은 한 항목에만 멈춘다(roving tabindex)', () => {
      render(<Fixture Component={Component} />);

      expect(screen.getByRole('menubar', { name: '편집기' })).toBeDefined();
      expect([bar('파일'), bar('보기'), bar('도움말')].map((element) => element.tabIndex)).toEqual([
        0, -1, -1,
      ]);
    });

    it('메뉴를 여는 항목은 aria-haspopup="menu"와 aria-expanded를 갖고, 메뉴는 그 항목의 이름으로 불린다', () => {
      render(<Fixture Component={Component} />);

      expect(bar('파일').getAttribute('aria-haspopup')).toBe('menu');
      expect(bar('파일').getAttribute('aria-expanded')).toBe('false');
      expect(bar('도움말').hasAttribute('aria-haspopup')).toBe(false);
      fireEvent.click(bar('파일'));
      expect(bar('파일').getAttribute('aria-expanded')).toBe('true');
      expect(bar('파일').getAttribute('aria-controls')).toBe(
        screen.getByRole('menu', { name: '파일' }).id,
      );
    });
  });

  describe('키보드 (메뉴 막대)', () => {
    it('오른쪽·왼쪽 화살표는 끝에서 이어지며 옮기고, Home·End는 처음과 끝으로 간다', () => {
      render(<Fixture Component={Component} />);
      bar('파일').focus();

      key('ArrowRight');
      expect(focused()).toBe('보기');
      expect(bar('보기').tabIndex).toBe(0);
      key('End');
      expect(focused()).toBe('도움말');
      key('ArrowRight');
      expect(focused()).toBe('파일');
      key('ArrowLeft');
      expect(focused()).toBe('도움말');
      key('Home');
      expect(focused()).toBe('파일');
    });

    it('아래 화살표·Enter·Space는 메뉴를 열고 첫 항목으로, 위 화살표는 마지막 항목으로 간다', () => {
      render(<Fixture Component={Component} />);

      for (const name of ['ArrowDown', 'Enter', ' ']) {
        bar('파일').focus();
        key(name);
        expect(focused()).toBe('저장');
        key('Escape');
      }
      key('ArrowUp');
      expect(focused()).toBe('인쇄');
    });

    it('글자를 치면 그 글자로 시작하는 막대 항목으로 간다', () => {
      render(<Fixture Component={Component} />);
      bar('파일').focus();

      key('ㄷ');
      expect(focused()).toBe('도움말');
    });
  });

  describe('키보드 (메뉴)', () => {
    it('Esc는 메뉴를 닫고 막대 항목으로 돌아간다', () => {
      render(<Fixture Component={Component} />);
      bar('보기').focus();
      key('ArrowDown');

      key('Escape');
      expect(screen.queryByRole('menu')).toBeNull();
      expect(focused()).toBe('보기');
    });

    it('오른쪽 화살표(하위 메뉴가 없는 항목)는 메뉴를 닫고 다음 막대 항목의 메뉴를 연다. 왼쪽 화살표는 이전 것', () => {
      render(<Fixture Component={Component} />);
      bar('파일').focus();
      key('ArrowDown');

      key('ArrowRight');
      expect(screen.getByRole('menu', { name: '보기' })).toBeDefined();
      expect(screen.queryByRole('menu', { name: '파일' })).toBeNull();
      expect(focused()).toBe('줄 바꿈');
      key('ArrowLeft');
      expect(focused()).toBe('저장');
      key('ArrowLeft');
      // 이전 막대 항목(도움말)은 메뉴가 없으므로 그 항목으로만 간다
      expect(screen.queryByRole('menu')).toBeNull();
      expect(focused()).toBe('도움말');
    });

    it('하위 메뉴: 오른쪽 화살표로 열고, 왼쪽 화살표로 닫아 상위 항목으로. 하위 메뉴 안의 오른쪽 화살표는 다음 막대 메뉴로', () => {
      render(<Fixture Component={Component} />);
      bar('파일').focus();
      key('ArrowDown');
      key('ArrowDown');

      key('ArrowRight');
      expect(focused()).toBe('PDF');
      key('ArrowLeft');
      expect(focused()).toBe('내보내기');
      expect(screen.queryByRole('menu', { name: '내보내기' })).toBeNull();
      key('ArrowRight');
      key('ArrowRight');
      expect(screen.getByRole('menu', { name: '보기' })).toBeDefined();
      expect(focused()).toBe('줄 바꿈');
    });

    it('Enter는 항목을 실행하고 메뉴를 닫은 뒤 막대 항목으로 돌아간다', () => {
      const onSave = vi.fn();
      render(<Fixture Component={Component} onSave={onSave} />);
      bar('파일').focus();
      key('ArrowDown');

      key('Enter');
      expect(onSave).toHaveBeenCalledOnce();
      expect(screen.queryByRole('menu')).toBeNull();
      expect(focused()).toBe('파일');
    });

    it('체크·라디오 항목은 Space로 메뉴를 연 채 바꾼다', () => {
      render(<Fixture Component={Component} />);
      bar('보기').focus();
      key('ArrowDown');

      key(' ');
      expect(item('줄 바꿈').getAttribute('aria-checked')).toBe('false');
      key('End');
      key(' ');
      expect(item('200%').getAttribute('aria-checked')).toBe('true');
      expect(item('100%').getAttribute('aria-checked')).toBe('false');
      expect(screen.getByRole('menu', { name: '보기' })).toBeDefined();
    });

    it('Tab은 메뉴를 모두 닫는다(초점은 막대 항목 자리에서 다음으로 이어진다)', () => {
      render(<Fixture Component={Component} />);
      bar('파일').focus();
      key('ArrowDown');
      key('ArrowDown');
      key('ArrowRight');

      key('Tab');
      expect(screen.queryByRole('menu')).toBeNull();
      expect(focused()).toBe('파일');
    });
  });

  it('바깥을 누르면 닫힌다', () => {
    render(<Fixture Component={Component} />);
    fireEvent.click(bar('파일'));

    fireEvent.pointerDown(screen.getByRole('button', { name: '다음 요소' }));
    expect(screen.queryByRole('menu')).toBeNull();
  });
});
