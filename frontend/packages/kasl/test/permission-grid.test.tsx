// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it } from 'vitest';
import {
  PermissionGrid,
  columnState,
  groupMenus,
  resolveNav,
  rowState,
  setCell,
  setColumn,
  setRow,
  toPermissions,
} from '../src/admin/index.ts';
import { samePermissions } from '../src/admin/manage/permission-grid.ts';
import { CATALOG, me } from './admin-fixtures.tsx';

const ME = me();

const { menus } = CATALOG;
const [popupzone, notice, event] = menus as [
  (typeof menus)[number],
  (typeof menus)[number],
  (typeof menus)[number],
];

afterEach(cleanup);

describe('조회 권한의 설명', () => {
  it('노출 점검의 조회 칸은 글의 내용을 볼 수 있고 접속기록에 남는다는 설명과 이어진다', () => {
    const exposure = { ...notice, key: 'exposure', label: '개인정보 노출 점검' };
    render(<PermissionGrid caption="권한" menus={[notice, exposure]} selection={new Set()} />);

    const view = screen.getByRole('checkbox', { name: '개인정보 노출 점검, 조회' });
    const note = document.getElementById(view.getAttribute('aria-describedby') ?? '');
    expect(note?.textContent).toMatch(/글의 내용을 열어 볼 수 있습니다.*접속기록에 남습니다/);
    expect(
      screen
        .getByRole('checkbox', { name: `${notice.label}, 조회` })
        .getAttribute('aria-describedby'),
    ).toBeNull();
  });
});

describe('권한 선택 로직', () => {
  it('setCell: 칸을 켜고 끄며, 메뉴가 쓰지 않는 동작은 켜지 않는다', () => {
    const on = setCell(new Set(), notice, 'VIEW', true);
    const unused = setCell(on, notice, 'EXPORT', true);
    const off = setCell(unused, notice, 'VIEW', false);

    expect([...on]).toEqual(['notice:VIEW']);
    expect([...unused]).toEqual(['notice:VIEW']);
    expect([...off]).toEqual([]);
  });

  it('setCell: 다른 동작을 켜면 조회도 켜지고, 다른 동작이 켜져 있는 동안 조회는 꺼지지 않는다', () => {
    const on = setCell(new Set(), notice, 'UPDATE', true);
    expect([...on].sort()).toEqual(['notice:UPDATE', 'notice:VIEW']);

    expect([...setCell(on, notice, 'VIEW', false)].sort()).toEqual([
      'notice:UPDATE',
      'notice:VIEW',
    ]);
    const viewOnly = setCell(on, notice, 'UPDATE', false);
    expect([...viewOnly]).toEqual(['notice:VIEW']);
    expect([...setCell(viewOnly, notice, 'VIEW', false)]).toEqual([]);
  });

  it('setCell: 조회를 쓰지 않는 메뉴는 다른 동작만 켤 수 있다', () => {
    const writeOnly = { ...notice, key: 'upload', actions: ['CREATE' as const] };

    expect([...setCell(new Set(), writeOnly, 'CREATE', true)]).toEqual(['upload:CREATE']);
  });

  it('setRow: 그 메뉴가 쓰는 동작만 모두 켜고, 다른 메뉴는 건드리지 않는다', () => {
    const selected = setRow(new Set(['notice:VIEW']), event, true);

    expect([...selected].sort()).toEqual([
      'event:EXPORT',
      'event:UPDATE',
      'event:VIEW',
      'notice:VIEW',
    ]);
    expect([...setRow(selected, event, false)]).toEqual(['notice:VIEW']);
  });

  it('setColumn: 그 동작을 쓰는 메뉴에서만 켠다', () => {
    const selected = setColumn(new Set(), menus, 'EXPORT', true);

    expect([...selected].sort()).toEqual(['event:EXPORT', 'event:VIEW']);
  });

  it('setColumn: 모든 메뉴의 조회를 꺼도 다른 동작이 켜진 메뉴의 조회는 남는다', () => {
    const selection = new Set(['notice:VIEW', 'notice:UPDATE', 'event:VIEW']);

    expect([...setColumn(selection, menus, 'VIEW', false)].sort()).toEqual([
      'notice:UPDATE',
      'notice:VIEW',
    ]);
  });

  it('rowState, columnState: 모두·일부·없음을 가르고, 아무 메뉴도 쓰지 않는 동작은 null이다', () => {
    const selection = new Set(['notice:VIEW', 'event:VIEW', 'popupzone:VIEW', 'popupzone:UPDATE']);

    expect(rowState(selection, popupzone)).toBe('all');
    expect(rowState(selection, notice)).toBe('some');
    expect(rowState(new Set(), notice)).toBe('none');
    expect(columnState(selection, menus, 'VIEW')).toBe('all');
    expect(columnState(selection, menus, 'UPDATE')).toBe('some');
    expect(columnState(selection, menus, 'DELETE')).toBe('none');
    expect(columnState(selection, [popupzone], 'EXPORT')).toBeNull();
  });

  it('groupMenus: 왼쪽 메뉴와 같은 묶음·순서다. 묶음 안에서는 코어 메뉴가 먼저이고 등록한 순서다', () => {
    const members = {
      ...event,
      key: 'members',
      group: 'ENGAGEMENT' as const,
      zone: 'CORE' as const,
    };
    const forms = { ...notice, key: 'form-contact', group: 'ENGAGEMENT' as const, order: 900 };
    const settings = { ...notice, key: 'site-option', group: 'SETTINGS' as const, order: 1 };
    const groups = groupMenus([settings, forms, event, members, notice, popupzone]);

    expect(groups.map((group) => [group.group, group.menus.map((menu) => menu.key)])).toEqual([
      ['content', ['popupzone', 'notice', 'event']],
      ['engagement', ['members', 'form-contact']],
      ['settings', ['site-option']],
    ]);
  });

  it('groupMenus와 왼쪽 메뉴(resolveNav)의 순서가 같다', () => {
    const settings = { ...notice, key: 'site-option', group: 'SETTINGS' as const, order: 1 };
    const all = [settings, event, notice, popupzone];
    const nav = resolveNav(
      { ...ME, menus: all },
      all.map((menu) => ({ to: `/${menu.key}`, label: menu.label, menu: menu.key })),
    );

    expect(nav.map((item) => item.to.slice(1))).toEqual(
      groupMenus(all).flatMap((group) => group.menus.map((menu) => menu.key)),
    );
  });

  it('toPermissions: 표의 순서로 내고, 표에 없는 권한(없어진 메뉴)은 뺀다', () => {
    const selection = new Set(['sermon:VIEW', 'event:EXPORT', 'notice:UPDATE', 'notice:VIEW']);

    expect(toPermissions(selection, menus)).toEqual([
      'notice:VIEW',
      'notice:UPDATE',
      'event:EXPORT',
    ]);
  });

  it('samePermissions: 순서와 관계없이 같은 집합인지 본다', () => {
    expect(samePermissions(['a:VIEW', 'b:VIEW'], ['b:VIEW', 'a:VIEW'])).toBe(true);
    expect(samePermissions(['a:VIEW'], ['a:VIEW', 'b:VIEW'])).toBe(false);
  });
});

function Harness({ initial = [] }: { initial?: string[] }) {
  const [selection, setSelection] = useState<ReadonlySet<string>>(new Set(initial));
  return (
    <>
      <PermissionGrid
        caption="Permissions"
        menus={menus}
        selection={selection}
        onChange={setSelection}
      />
      <output>{toPermissions(selection, menus).join(' ')}</output>
    </>
  );
}

const box = (name: string) => screen.getByRole<HTMLInputElement>('checkbox', { name });

describe('PermissionGrid', () => {
  it('표의 행 제목은 메뉴, 열 제목은 동작이고 왼쪽 메뉴의 묶음으로 묶는다', () => {
    render(<Harness />);

    const table = screen.getByRole('table', { name: /Permissions/ });
    expect(
      within(table)
        .getAllByRole('columnheader')
        .map((cell) => cell.textContent),
    ).toEqual(['메뉴', '모든 동작', '조회', '등록', '수정', '삭제', '다운로드']);
    // 메뉴 열의 머리글은 본문의 메뉴 이름처럼 앞줄에 맞추고, 체크 칸의 머리글만 가운데다
    const [menuHead, ...checkHeads] = within(table).getAllByRole('columnheader');
    expect(menuHead?.classList.contains('text-start')).toBe(true);
    expect(menuHead?.classList.contains('text-center')).toBe(false);
    expect(checkHeads.every((head) => head.classList.contains('text-center'))).toBe(true);
    const rowHeaders = within(table)
      .getAllByRole('rowheader')
      .map((cell) => cell.textContent);
    // 행 묶음은 왼쪽 메뉴의 묶음 이름이고, 사이트 기능의 메뉴(공지·행사)도 자기 묶음의 코어 메뉴 뒤에 온다
    expect(rowHeaders).toEqual([
      '모든 메뉴',
      '콘텐츠',
      '팝업존',
      '공지 관리',
      '행사 신청 관리개인정보 처리',
    ]);
  });

  it('칸의 이름은 "메뉴, 동작"이고, 메뉴가 쓰지 않는 동작의 칸은 비어 있다', () => {
    render(<Harness />);

    expect(box('공지 관리, 수정').checked).toBe(false);
    expect(screen.queryByRole('checkbox', { name: '공지 관리, 다운로드' })).toBeNull();
    expect(screen.queryByRole('checkbox', { name: '팝업존, 삭제' })).toBeNull();
    // 빈칸은 화면 낭독기에 "사용 안 함"으로 읽힌다
    const row = screen.getByRole('row', { name: /팝업존/ });
    expect(within(row).getAllByText('사용 안 함')).toHaveLength(3);
  });

  it('칸을 누르면 그 권한만 바뀐다', () => {
    render(<Harness initial={['notice:VIEW']} />);

    fireEvent.click(box('공지 관리, 수정'));

    expect(screen.getByRole('status').textContent).toBe('notice:VIEW notice:UPDATE');
  });

  it('모든 동작과 모든 메뉴: 한 번에 켜고 끄며 일부만 켜져 있으면 중간 상태다', () => {
    render(<Harness initial={['notice:VIEW']} />);
    expect(box('공지 관리의 모든 동작').indeterminate).toBe(true);
    expect(box('모든 메뉴의 조회').indeterminate).toBe(true);

    fireEvent.click(box('공지 관리의 모든 동작'));
    expect(screen.getByRole('status').textContent).toBe(
      'notice:VIEW notice:CREATE notice:UPDATE notice:DELETE',
    );
    expect(box('공지 관리의 모든 동작').checked).toBe(true);
    expect(box('공지 관리의 모든 동작').indeterminate).toBe(false);

    fireEvent.click(box('모든 메뉴의 조회'));
    expect(box('팝업존, 조회').checked).toBe(true);
    expect(box('행사 신청 관리, 조회').checked).toBe(true);

    // 수정·삭제가 켜져 있는 공지 관리의 조회는 남고, 조회만 있던 메뉴는 꺼진다
    fireEvent.click(box('모든 메뉴의 조회'));
    expect(box('팝업존, 조회').checked).toBe(false);
    expect(box('행사 신청 관리, 조회').checked).toBe(false);
    expect(box('공지 관리, 조회').checked).toBe(true);
    expect(box('모든 메뉴의 조회').indeterminate).toBe(true);
  });

  it('다른 동작이 켜져 있는 동안 조회 칸은 끌 수 없다고 알리고, 초점은 받을 수 있다', () => {
    render(<Harness />);
    fireEvent.click(box('공지 관리, 수정'));
    expect(screen.getByRole('status').textContent).toBe('notice:VIEW notice:UPDATE');
    const view = box('공지 관리, 조회');
    expect(view.getAttribute('aria-disabled')).toBe('true');
    expect(view.disabled).toBe(false);

    fireEvent.click(view);
    expect(view.checked).toBe(true);

    fireEvent.click(box('공지 관리, 수정'));
    expect(view.getAttribute('aria-disabled')).toBeNull();
    fireEvent.click(view);
    expect(screen.getByRole('status').textContent).toBe('');
  });

  it('화살표 키로 칸 사이를 옮긴다. 빈칸은 건너뛰고 Home·End는 행의 처음(모든 동작)·끝으로 간다', () => {
    render(<Harness />);
    const press = (key: string) => {
      fireEvent.keyDown(document.activeElement ?? document.body, { key });
    };
    box('공지 관리, 조회').focus();

    press('ArrowRight');
    expect(document.activeElement).toBe(box('공지 관리, 등록'));
    press('ArrowDown');
    // 행사 신청 관리는 등록을 쓰지 않는다. 그 아래에도 없으므로 그대로다
    expect(document.activeElement).toBe(box('공지 관리, 등록'));
    press('ArrowRight');
    press('ArrowDown');
    expect(document.activeElement).toBe(box('행사 신청 관리, 수정'));
    press('ArrowLeft');
    // 등록 칸이 비어 있어 조회로 건너뛴다
    expect(document.activeElement).toBe(box('행사 신청 관리, 조회'));
    press('End');
    expect(document.activeElement).toBe(box('행사 신청 관리, 다운로드'));
    press('Home');
    // 모든 동작 칸은 메뉴 이름 바로 다음, 조회 앞에 있다
    expect(document.activeElement).toBe(box('행사 신청 관리의 모든 동작'));
    press('ArrowRight');
    expect(document.activeElement).toBe(box('행사 신청 관리, 조회'));
    press('ArrowUp');
    press('ArrowUp');
    expect(document.activeElement).toBe(box('팝업존, 조회'));
    press('ArrowUp');
    expect(document.activeElement).toBe(box('모든 메뉴의 조회'));
  });
});
