// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { renderToStaticMarkup } from 'react-dom/server';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  type ToolGroup,
  type ToolItem,
  type ToolSelect,
  Toolbar,
  ToolbarPlaceholder,
} from '../src/editor/Toolbar.tsx';
import { TOOL_ICONS } from '../src/editor/tool-icons.tsx';
import { SELECT_TOOLS, TOOLBAR_LAYOUT, toolbarLayout } from '../src/editor/toolbar-layout.ts';

/*
 * 본문 에디터 도구 모음: 보이는 묶음 이름, 아이콘 버튼인 표 도구, "문단 모양" 콤보박스.
 * 에디터(Tiptap) 없이 도구 모음만 그린다. 실제 편집과 브라우저별 동작은 E2E(`e2e/editor.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
});

const OUTSIDE = '표 안에서만 사용할 수 있습니다.';

function blockType(overrides: Partial<ToolSelect> = {}): ToolSelect {
  return {
    kind: 'select',
    id: 'blockType',
    label: '문단 모양',
    help: '본문이나 제목 단계를 선택합니다.',
    options: [
      { value: 'paragraph', label: '본문' },
      { value: 'h2', label: '대제목' },
      { value: 'h3', label: '중제목' },
      { value: 'h4', label: '소제목' },
    ],
    value: 'paragraph',
    emptyText: '여러 모양',
    sizes: ['본문', '대제목', '중제목', '소제목', '여러 모양', '해당 없음'],
    shortcut: 'Control+Alt+0 Control+Alt+2 Control+Alt+3 Control+Alt+4',
    onSelect: () => undefined,
    ...overrides,
  };
}

function button(id: string, label: string, extra: Partial<ToolItem> = {}): ToolItem {
  return { id, label, run: () => undefined, ...extra };
}

function groups(select: ToolSelect = blockType(), inTable = false): ToolGroup[] {
  const outside = inTable ? undefined : OUTSIDE;
  return [
    { id: 'format', label: '서식', items: [select, button('bold', '굵게')] },
    { id: 'insert', label: '삽입', items: [button('link', '링크')] },
    {
      id: 'table',
      label: '표',
      note: { text: OUTSIDE, shown: !inTable },
      items: [
        button('rowAdd', '아래에 행 추가', { disabledReason: outside }),
        button('tableDelete', '표 삭제', { disabledReason: outside }),
      ],
    },
    { id: 'edit', label: '편집', items: [button('undo', '실행 취소')] },
  ];
}

function renderToolbar(
  toolGroups: ToolGroup[] = groups(),
  onDisabled: (item: ToolItem) => void = () => undefined,
) {
  return render(
    <Toolbar
      label="본문 서식 도구"
      controls="editor"
      groups={toolGroups}
      onEscape={() => undefined}
      onDisabled={onDisabled}
    />,
  );
}

const toolbar = () => screen.getByRole('toolbar', { name: '본문 서식 도구' });
const combobox = () => screen.getByRole('combobox', { name: '문단 모양' });
const focused = () => (document.activeElement as HTMLElement | null)?.dataset['tool'];

describe('묶음 이름', () => {
  it('묶음마다 이름이 글자로 보이고, 묶음(group)의 이름은 그 글자다', () => {
    renderToolbar();

    for (const name of ['서식', '삽입', '표', '편집']) {
      const group = within(toolbar()).getByRole('group', { name });
      const labelId = group.getAttribute('aria-labelledby') ?? '';
      const label = document.getElementById(labelId);
      expect(label?.textContent).toBe(name);
      // 이름은 버튼이 아니고 초점을 받지 않는다
      expect(label?.tagName).toBe('DIV');
      expect(label?.hasAttribute('tabindex')).toBe(false);
    }
  });

  it('화살표 이동은 이름에 멈추지 않고 다음 묶음의 첫 도구로 간다. 탭 정지는 하나다', () => {
    renderToolbar();
    expect(toolbar().querySelectorAll('[tabindex="0"]')).toHaveLength(1);

    act(() => {
      combobox().focus();
    });
    fireEvent.keyDown(combobox(), { key: 'ArrowRight' });
    expect(focused()).toBe('bold');
    fireEvent.keyDown(document.activeElement as HTMLElement, { key: 'ArrowRight' });
    expect(focused()).toBe('link');
    fireEvent.keyDown(document.activeElement as HTMLElement, { key: 'ArrowRight' });
    expect(focused()).toBe('rowAdd');
    fireEvent.keyDown(document.activeElement as HTMLElement, { key: 'End' });
    expect(focused()).toBe('undo');
    fireEvent.keyDown(document.activeElement as HTMLElement, { key: 'Home' });
    expect(focused()).toBe('blockType');
    expect(toolbar().querySelectorAll('[tabindex="0"]')).toHaveLength(1);
  });

  it('위·아래 화살표는 화면에 보이는 윗줄·아랫줄에서 가로로 가장 가까운 도구로 간다. 끝 줄에서는 머문다', () => {
    renderToolbar(groups(blockType(), true));
    // 첫 줄: 문단 모양(넓다)·굵게·링크, 둘째 줄: 아래에 행 추가·표 삭제, 셋째 줄: 실행 취소
    const places: Record<string, [left: number, top: number, width: number]> = {
      blockType: [0, 0, 100],
      bold: [104, 0, 36],
      link: [300, 2, 36],
      rowAdd: [60, 40, 36],
      tableDelete: [280, 40, 36],
      undo: [0, 80, 36],
    };
    for (const [id, [left, top, width]] of Object.entries(places)) {
      const tool = toolbar().querySelector(`[data-tool="${id}"]`);
      vi.spyOn(tool!, 'getBoundingClientRect').mockReturnValue(new DOMRect(left, top, width, 36));
    }
    const press = (key: string, init: object = {}) =>
      fireEvent.keyDown(document.activeElement as HTMLElement, { key, ...init });

    act(() => {
      toolbar().querySelector<HTMLElement>('[data-tool="link"]')?.focus();
    });
    // 기본 동작(페이지 스크롤)은 갈 줄이 없어도 막는다. `fireEvent`는 막혔으면 false다
    expect(press('ArrowUp')).toBe(false);
    expect(focused()).toBe('link');
    expect(press('ArrowDown')).toBe(false);
    expect(focused()).toBe('tableDelete');
    press('ArrowDown');
    expect(focused()).toBe('undo');
    expect(press('ArrowDown')).toBe(false);
    expect(focused()).toBe('undo');
    press('ArrowUp');
    expect(focused()).toBe('rowAdd');
    // 넓은 칸 바로 아래에서 올라가면, 가운데가 더 가까운 옆 도구가 아니라 그 칸으로 간다
    press('ArrowUp');
    expect(focused()).toBe('blockType');
    expect(toolbar().querySelectorAll('[tabindex="0"]')).toHaveLength(1);

    // 문단 모양 칸도 닫혀 있으면 줄을 옮긴다
    expect(press('ArrowDown')).toBe(false);
    expect(combobox().getAttribute('aria-expanded')).toBe('false');
    expect(focused()).toBe('rowAdd');
    press('ArrowUp');
    expect(focused()).toBe('blockType');
    // 열린 동안에는 줄을 옮기지 않고, 닫은 뒤 옆으로 나갈 수 있다
    press('ArrowDown', { altKey: true });
    expect(combobox().getAttribute('aria-expanded')).toBe('true');
    press('ArrowDown');
    expect(focused()).toBe('blockType');
    press('Escape');
    press('ArrowRight');
    expect(focused()).toBe('bold');
    // 수정 키와 함께 누른 화살표는 브라우저와 낭독기에 남긴다
    expect(press('ArrowDown', { altKey: true })).toBe(true);
    expect(focused()).toBe('bold');
  });

  it('불러오는 동안의 자리도 같은 묶음 이름과 같은 도구 차례를 갖고 보조기기에 숨는다', () => {
    const { container } = render(
      <ToolbarPlaceholder
        groups={TOOLBAR_LAYOUT.map(({ group, tools }) => ({
          id: group,
          label: group,
          tools: tools.map((id) => (SELECT_TOOLS.has(id) ? { id, sizes: ['본문'] } : { id })),
        }))}
      />,
    );
    const placeholder = container.querySelector('[data-kasl-toolbar-placeholder]');
    expect(placeholder?.getAttribute('aria-hidden')).toBe('true');
    expect(
      Array.from(placeholder?.querySelectorAll('[data-tool]') ?? []).map(
        (element) => (element as HTMLElement).dataset['tool'],
      ),
    ).toEqual(TOOLBAR_LAYOUT.flatMap(({ tools }) => tools));
    expect(placeholder?.querySelectorAll('[tabindex], button')).toHaveLength(0);
  });
});

describe('표 도구', () => {
  it('모든 버튼 도구에 아이콘이 있고, 표 도구의 아이콘은 서로 다르다', () => {
    const buttons = TOOLBAR_LAYOUT.flatMap(({ tools }) => tools).filter(
      (id) => !SELECT_TOOLS.has(id),
    );
    for (const id of buttons) expect(TOOL_ICONS[id], id).toBeDefined();

    const markups = buttons.map((id) => {
      const Icon = TOOL_ICONS[id];
      return Icon === undefined ? id : renderToStaticMarkup(<Icon />);
    });
    expect(new Set(markups).size).toBe(markups.length);
  });

  it('아이콘 버튼의 이름은 aria-label이고, 표 밖에서는 쓸 수 없는 상태로 초점을 받는다', () => {
    const onDisabled = vi.fn();
    renderToolbar(groups(), onDisabled);

    const rowAdd = screen.getByRole('button', { name: '아래에 행 추가' });
    expect(rowAdd.getAttribute('aria-label')).toBe('아래에 행 추가');
    expect(rowAdd.textContent).toBe('');
    expect(rowAdd.querySelector('svg')).not.toBeNull();
    expect(rowAdd.getAttribute('aria-disabled')).toBe('true');
    expect(rowAdd.hasAttribute('disabled')).toBe(false);

    fireEvent.click(rowAdd);
    expect(onDisabled).toHaveBeenCalledWith(expect.objectContaining({ id: 'rowAdd' }));
  });

  it('쓸 수 없는 이유는 버튼마다가 아니라 묶음에 한 번만 글로 보이고, 묶음의 설명이 된다', () => {
    renderToolbar();

    const table = screen.getByRole('group', { name: '표' });
    expect(within(table).getAllByText(OUTSIDE)).toHaveLength(1);
    const noteId = table.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(noteId)?.textContent).toBe(OUTSIDE);
  });

  it('표 안에서는 이유 글을 숨기되 자리는 남긴다(도구 모음이 밀리지 않게)', () => {
    renderToolbar(groups(blockType(), true));

    const table = screen.getByRole('group', { name: '표' });
    expect(table.hasAttribute('aria-describedby')).toBe(false);
    const note = table.querySelector('[data-kasl-toolbar-note]');
    expect(note?.textContent).toBe(OUTSIDE);
    expect(note?.className).toContain('invisible');
    expect(note?.getAttribute('aria-hidden')).toBe('true');
    expect(
      screen.getByRole('button', { name: '아래에 행 추가' }).hasAttribute('aria-disabled'),
    ).toBe(false);
  });
});

describe('문단 모양 콤보박스', () => {
  const value = () => combobox().querySelector('[data-kasl-select-value]')?.textContent;
  const listbox = () => screen.getByRole('listbox', { hidden: true });

  it('이름은 "문단 모양", 값은 지금 모양이다. 섞인 선택이면 "여러 모양"이고 고른 선택지가 없다', () => {
    const { rerender } = renderToolbar(groups(blockType({ value: 'h3' })));

    expect(combobox().getAttribute('aria-haspopup')).toBe('listbox');
    expect(combobox().getAttribute('aria-expanded')).toBe('false');
    expect(combobox().getAttribute('aria-keyshortcuts')).toContain('Control+Alt+2');
    expect(value()).toBe('중제목');
    // 툴팁(단계 설명)은 이름과 다른 글이라 설명으로 잇는다
    const describedBy = combobox().getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(describedBy)?.textContent).toBe(
      '본문이나 제목 단계를 선택합니다.',
    );

    rerender(
      <Toolbar
        label="본문 서식 도구"
        controls="editor"
        groups={groups(blockType({ value: null }))}
        onEscape={() => undefined}
        onDisabled={() => undefined}
      />,
    );
    expect(value()).toBe('여러 모양');
    expect(within(listbox()).queryAllByRole('option', { selected: true, hidden: true })).toEqual(
      [],
    );
  });

  it('Enter로 열면 지금 값이 활성 항목이고, 화살표로 옮겨 Enter로 적용하면 닫힌다', () => {
    const onSelect = vi.fn();
    renderToolbar(groups(blockType({ onSelect })));
    act(() => {
      combobox().focus();
    });

    fireEvent.keyDown(combobox(), { key: 'Enter' });
    expect(combobox().getAttribute('aria-expanded')).toBe('true');
    expect(listbox().hidden).toBe(false);
    const options = within(listbox()).getAllByRole('option');
    expect(options.map((option) => option.textContent)).toEqual([
      '본문',
      '대제목',
      '중제목',
      '소제목',
    ]);
    expect(options[0]?.getAttribute('aria-selected')).toBe('true');
    expect(combobox().getAttribute('aria-activedescendant')).toBe(options[0]?.id);

    fireEvent.keyDown(combobox(), { key: 'ArrowDown' });
    fireEvent.keyDown(combobox(), { key: 'ArrowDown' });
    expect(combobox().getAttribute('aria-activedescendant')).toBe(options[2]?.id);
    // 열린 동안 좌우 화살표는 도구 모음을 옮기지 않는다
    fireEvent.keyDown(combobox(), { key: 'ArrowRight' });
    expect(focused()).toBe('blockType');

    fireEvent.keyDown(combobox(), { key: 'Enter' });
    expect(onSelect).toHaveBeenCalledWith('h3');
    expect(combobox().getAttribute('aria-expanded')).toBe('false');
    expect(combobox().hasAttribute('aria-activedescendant')).toBe(false);
  });

  it('Space와 Alt+↓로도 열고, End·Alt+↑로 마지막 것을 적용한다', () => {
    const onSelect = vi.fn();
    renderToolbar(groups(blockType({ onSelect })));
    act(() => {
      combobox().focus();
    });

    fireEvent.keyDown(combobox(), { key: ' ' });
    expect(combobox().getAttribute('aria-expanded')).toBe('true');
    fireEvent.keyDown(combobox(), { key: 'Escape' });
    expect(combobox().getAttribute('aria-expanded')).toBe('false');

    fireEvent.keyDown(combobox(), { key: 'ArrowDown', altKey: true });
    expect(combobox().getAttribute('aria-expanded')).toBe('true');
    fireEvent.keyDown(combobox(), { key: 'End' });
    fireEvent.keyDown(combobox(), { key: 'ArrowUp', altKey: true });
    expect(onSelect).toHaveBeenCalledWith('h4');
  });

  it('Esc는 목록만 닫고 초점은 콤보박스에 남는다. 도구 모음의 Esc(편집 영역으로)는 일어나지 않는다', () => {
    const onEscape = vi.fn();
    const onSelect = vi.fn();
    render(
      <Toolbar
        label="본문 서식 도구"
        controls="editor"
        groups={groups(blockType({ onSelect }))}
        onEscape={onEscape}
        onDisabled={() => undefined}
      />,
    );
    act(() => {
      combobox().focus();
    });
    fireEvent.keyDown(combobox(), { key: 'Enter' });

    fireEvent.keyDown(combobox(), { key: 'Escape' });
    expect(combobox().getAttribute('aria-expanded')).toBe('false');
    expect(focused()).toBe('blockType');
    expect(onEscape).not.toHaveBeenCalled();
    expect(onSelect).not.toHaveBeenCalled();

    // 닫힌 콤보박스의 Esc는 다른 도구처럼 편집 영역으로 돌아간다
    fireEvent.keyDown(combobox(), { key: 'Escape' });
    expect(onEscape).toHaveBeenCalledTimes(1);
  });

  it('Tab은 적용하지 않고 닫는다. 누르면 열리고 선택지를 누르면 적용한다', () => {
    const onSelect = vi.fn();
    renderToolbar(groups(blockType({ onSelect })));
    act(() => {
      combobox().focus();
    });
    fireEvent.keyDown(combobox(), { key: 'Enter' });
    fireEvent.keyDown(combobox(), { key: 'Tab' });
    expect(combobox().getAttribute('aria-expanded')).toBe('false');
    expect(onSelect).not.toHaveBeenCalled();

    fireEvent.click(combobox());
    expect(combobox().getAttribute('aria-expanded')).toBe('true');
    fireEvent.click(within(listbox()).getByRole('option', { name: '대제목' }));
    expect(onSelect).toHaveBeenCalledWith('h2');
    expect(combobox().getAttribute('aria-expanded')).toBe('false');
  });
});

it('이미지와 동영상을 받지 않는 본문의 도구 모음에는 두 버튼이 없다', () => {
  const all = TOOLBAR_LAYOUT.flatMap(({ tools }) => [...tools] as string[]);
  const tools = toolbarLayout(false, false).flatMap((group) => [...group.tools] as string[]);

  expect(tools).toEqual(all.filter((id) => id !== 'image' && id !== 'video'));
  expect(toolbarLayout(true, true)).toBe(TOOLBAR_LAYOUT);
});
