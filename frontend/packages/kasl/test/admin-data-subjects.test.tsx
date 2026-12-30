// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import {
  DataSubjectGroupFields,
  type DataSubjectGroupValue,
  EMPTY_DATA_SUBJECT_GROUP,
} from '../src/admin/privacy/DataSubjectGroupFields.tsx';
import { DataSubjectNames, DataSubjectPicker } from '../src/admin/privacy/DataSubjectPicker.tsx';
import type {
  DataSubjectCandidate,
  DataSubjectContext,
  DataSubjectKind,
} from '../src/admin/privacy/data-subjects-api.ts';
import {
  ME,
  createBackend,
  heading,
  heldRoute,
  json,
  me,
  mountApp,
  problem,
} from './admin-fixtures.tsx';
import { chooseOption, chosenValue } from './select-helpers.ts';
import { expectOpensRightAfter } from './more-help.ts';
import { foundPage, openPicker, pickFrom, searchPicker } from './picker-helpers.ts';
import { unmountAll } from './mounted.ts';

const MEMBER: DataSubjectKind = {
  type: 'member',
  label: '회원',
  canGroup: true,
  groupFields: [
    {
      name: 'status',
      label: '상태',
      kind: 'select',
      options: [
        { value: 'ACTIVE', label: '활성' },
        { value: 'SUSPENDED', label: '정지' },
      ],
    },
    { name: 'joinedFrom', label: '가입 시작 날짜', kind: 'date', options: null },
  ],
};
const FORM: DataSubjectKind = {
  type: 'form-submission',
  label: '폼 제출',
  canGroup: true,
  groupFields: [],
};

const candidate = (id: number, label: string, type = 'member'): DataSubjectCandidate => ({
  ref: `${type}:${String(id)}`,
  type,
  id,
  label,
  secondary: `${label.slice(0, 1)}***@example.com`,
  date: '2026-11-03',
  parent: null,
  status: '활성',
});

const kindsKey = (context: DataSubjectContext) =>
  `GET /api/admin/data-subjects/kinds?context=${context}`;
const searchKey = (context: DataSubjectContext, type: string, q: string, page = 1, size = 20) =>
  `GET /api/admin/data-subjects/search?${new URLSearchParams({ context, type, q, page: String(page), size: String(size) }).toString()}`;
const DESCRIBE = 'POST /api/admin/data-subjects/describe';
const PREVIEW = 'POST /api/admin/data-subjects/group-preview';

let submitted = 0;
let picked: readonly string[] = [];
interface Setup {
  context?: DataSubjectContext;
  initial?: readonly string[];
  max?: number;
  types?: readonly string[];
}
let setup: Setup = {};

/** 테스트할 부품을 얹는 화면. 고른 값과 폼 제출 수를 화면에 보인다 */
function PickerPage() {
  const [value, setValue] = useState<readonly string[]>(setup.initial ?? []);
  return (
    <>
      <PageHeading>부품 테스트</PageHeading>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          submitted += 1;
        }}
      >
        <DataSubjectPicker
          context={setup.context ?? 'provisions'}
          label="제공한 사람"
          help="제공한 사람을 찾아서 선택합니다."
          moreHelp="탈퇴한 회원은 나오지 않습니다."
          value={value}
          onChange={(next) => {
            picked = next;
            setValue(next);
          }}
          {...(setup.max === undefined ? {} : { max: setup.max })}
          {...(setup.types === undefined ? {} : { types: setup.types })}
        />
        <button type="submit">저장</button>
      </form>
    </>
  );
}

function NamesPage() {
  return (
    <>
      <PageHeading>이름 보기</PageHeading>
      <p data-testid="names">
        <DataSubjectNames context="audit" refs={['member:1', 'member:99']} empty="없음" />
      </p>
    </>
  );
}

let group: DataSubjectGroupValue = EMPTY_DATA_SUBJECT_GROUP;
function GroupPage() {
  const [value, setValue] = useState(EMPTY_DATA_SUBJECT_GROUP);
  return (
    <>
      <PageHeading>묶음 테스트</PageHeading>
      <DataSubjectGroupFields
        context="provisions"
        kind={MEMBER}
        value={value}
        onChange={(next) => {
          group = next;
          setValue(next);
        }}
      />
    </>
  );
}

const ROUTES = {
  routes: [
    { path: '/picker', page: PickerPage, title: '부품 테스트' },
    { path: '/names', page: NamesPage, title: '이름 보기' },
    { path: '/group', page: GroupPage, title: '묶음 테스트' },
  ],
};

function open(routes: Parameters<typeof createBackend>[0], path = '/picker') {
  const backend = createBackend({ [ME]: () => json(200, me()), ...routes });
  mountApp(backend.client, path, ROUTES);
  return backend;
}

const status = () => document.querySelector('[data-kasl-picker-status]');

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  submitted = 0;
  picked = [];
  setup = {};
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('정보주체 찾기 부품', () => {
  it('폼에는 찾기 버튼만 있고, (?)의 글은 버튼 바로 다음, 늘 보이는 도움말 앞에 펼친다', async () => {
    open({ [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }) });
    await heading('부품 테스트');
    const group = within(screen.getByRole('group', { name: '제공한 사람' }));
    const button = await group.findByRole('button', { name: '회원 찾기' });
    expect(group.queryByRole('searchbox')).toBeNull();
    expect(group.queryByRole('list')).toBeNull();
    expectOpensRightAfter(group.getByRole('button', { name: '제공한 사람 도움말' }), [
      group.getByText('제공한 사람을 찾아서 선택합니다.'),
      button,
    ]);
  });

  it('종류를 받기 전에는 찾기 버튼을 막아 둔다', async () => {
    const held = heldRoute(() => json(200, { items: [MEMBER] }));
    open({ [kindsKey('provisions')]: held.route });
    await heading('부품 테스트');
    const waiting = screen.getByRole('button', { name: '정보주체 찾기' });
    expect(waiting.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(waiting);
    expect(screen.queryByRole('dialog')).toBeNull();
    held.release();
    expect(await screen.findByRole('button', { name: '회원 찾기' })).toBeDefined();
  });

  it('대화상자는 검색 칸에서 시작하고, 검색하기 전에는 사람을 보이지 않으며, 두 글자부터 [검색]으로만 찾는다', async () => {
    const backend = open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER, FORM] }),
      [searchKey('provisions', 'member', '김회')]: () =>
        json(200, foundPage([candidate(1, '김회원'), candidate(7, '김회계')])),
      [searchKey('provisions', 'form-submission', '김회')]: () =>
        json(200, foundPage([candidate(12, '문의하기 · 김회원', 'form-submission')])),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('정보주체 찾기');
    const box = dialog.getByRole('searchbox', { name: '검색어(필수)' });
    expect(document.activeElement).toBe(box);
    expect(status()?.getAttribute('role')).toBe('status');
    expect(status()?.textContent).toBe('검색어를 입력하고 [검색]을 누르면 결과가 표로 표시됩니다.');
    expect(dialog.queryByRole('table')).toBeNull();

    searchPicker(dialog, '김');
    expect(dialog.getByText('검색어를 두 글자 이상 입력해 주세요.')).toBeDefined();
    fireEvent.change(box, { target: { value: '김회' } });
    expect(backend.calls.some((call) => call.key.includes('/search?'))).toBe(false);

    fireEvent.click(dialog.getByRole('button', { name: '검색' }));
    const table = within(await dialog.findByRole('table', { name: /회원 검색 결과/ }));
    expect(status()?.textContent).toBe('2건을 찾았습니다.');
    expect(table.getAllByRole('columnheader').map((each) => each.textContent)).toEqual([
      expect.stringContaining('이 페이지의 모든 행 선택'),
      '닉네임',
      '가입일',
      '상태',
      '이메일',
    ]);
    const row = table.getByRole('rowheader', { name: /김회원/ }).closest('tr');
    expect(row?.textContent).toContain('2026. 11. 3.');
    expect(row?.textContent).toContain('김***@example.com');

    // 종류를 바꾸면 앞 종류의 결과를 지우고 다시 검색하기를 기다린다
    chooseOption(dialog.getByRole('combobox', { name: '찾을 종류' }), 'form-submission');
    expect(dialog.queryByRole('table')).toBeNull();
    fireEvent.click(dialog.getByRole('button', { name: '검색' }));
    expect(await dialog.findByLabelText('문의하기 · 김회원 선택')).toBeDefined();
    expect(submitted).toBe(0);
  });

  it('검색어와 페이지를 바꿔도 고른 것이 남고, [선택]을 눌러야 폼에 들어간다', async () => {
    const all = Array.from({ length: 45 }, (_, index) =>
      candidate(45 - index, `회원${45 - index}`),
    );
    const backend = open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [searchKey('provisions', 'member', '회원')]: () =>
        json(200, foundPage(all.slice(0, 20), 1, 45)),
      [searchKey('provisions', 'member', '회원', 3)]: () =>
        json(200, foundPage(all.slice(40), 3, 45)),
      [searchKey('provisions', 'member', '회원', 1, 50)]: () =>
        json(200, foundPage(all, 1, 45, 50)),
      [searchKey('provisions', 'member', '김회', 1, 50)]: () =>
        json(200, foundPage([candidate(77, '김회장')], 1, 1, 50)),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('회원 찾기');
    searchPicker(dialog, '회원');
    fireEvent.click(await dialog.findByLabelText('회원45 선택'));
    expect(status()?.textContent).toBe('45건을 찾았습니다.');
    fireEvent.click(dialog.getByRole('button', { name: /^3/ }));
    fireEvent.click(await dialog.findByLabelText('회원1 선택'));
    // 한 페이지의 행 수를 바꾸면 첫 페이지부터 다시 보인다
    fireEvent.click(dialog.getByRole('button', { name: '50개' }));
    expect((await dialog.findByLabelText<HTMLInputElement>('회원45 선택')).checked).toBe(true);
    expect(dialog.getByLabelText<HTMLInputElement>('회원1 선택').checked).toBe(true);

    // 다시 검색해도 고른 행 수는 그대로다
    searchPicker(dialog, '김회');
    fireEvent.click(await dialog.findByLabelText('김회장 선택'));
    expect(document.querySelector('[data-kasl-picker-count]')?.textContent).toBe(
      '3건 선택함 (한 번에 1,000건까지 선택할 수 있습니다)',
    );
    // 고른 수는 대화상자 아래쪽에만 보이고 표 제목에 되풀이하지 않는다
    expect(dialog.queryByText(/개 선택됨/)).toBeNull();
    // 지금 결과에 없는 것도 모아서 확인하고 풀 수 있다. 풀어도 행은 그대로다
    fireEvent.click(dialog.getByRole('button', { name: '선택한 3건 확인' }));
    fireEvent.click(await dialog.findByLabelText('회원1 선택'));
    expect(dialog.getByLabelText<HTMLInputElement>('회원1 선택').checked).toBe(false);
    fireEvent.click(dialog.getByRole('button', { name: '검색 결과로 돌아가기' }));
    expect(dialog.getByRole('table', { name: /회원 검색 결과/ })).toBeDefined();

    expect(picked).toEqual([]);
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    expect(picked).toEqual(['member:45', 'member:77']);
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '회원 찾기' }));
    expect(
      within(screen.getByRole('list', { name: '선택한 사람 2명' })).getAllByRole('listitem'),
    ).toHaveLength(2);
    expect(submitted).toBe(0);
    expect(backend.count(searchKey('provisions', 'member', '회원'))).toBe(1);
  });

  it('[취소]와 Esc는 고른 것을 바꾸지 않고, 다시 열면 폼의 값이 선택된 채로 보인다', async () => {
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [searchKey('provisions', 'member', '회원')]: () =>
        json(200, foundPage([candidate(1, '김회원'), candidate(2, '이회원')])),
    });
    await heading('부품 테스트');
    await pickFrom('회원 찾기', '회원', ['김회원']);
    expect(picked).toEqual(['member:1']);

    let dialog = await openPicker('회원 찾기');
    expect(
      within(dialog.getByRole('table', { name: /선택한 사람/ })).getByLabelText<HTMLInputElement>(
        '김회원 선택',
      ).checked,
    ).toBe(true);
    fireEvent.click(dialog.getByLabelText('김회원 선택'));
    // 선택을 변경했으면 닫기 전에 묻는다
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(picked).toEqual(['member:1']);

    dialog = await openPicker('회원 찾기');
    searchPicker(dialog, '회원');
    fireEvent.click(await dialog.findByLabelText('이회원 선택'));
    fireEvent.keyDown(screen.getByRole('dialog'), { key: 'Escape' });
    fireEvent.click(dialog.getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(picked).toEqual(['member:1']);
  });

  it('[제거] 버튼의 이름에 그 사람 이름이 있고, 제거하면 초점이 다음 사람으로, 마지막이면 찾기 버튼으로 간다', async () => {
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [searchKey('provisions', 'member', '회원')]: () =>
        json(
          200,
          foundPage([candidate(1, '김회원'), candidate(2, '이회원'), candidate(3, '박회원')]),
        ),
    });
    await heading('부품 테스트');
    await pickFrom('회원 찾기', '회원', ['김회원', '이회원', '박회원']);
    fireEvent.click(screen.getByRole('button', { name: '이회원 제거' }));
    expect(picked).toEqual(['member:1', 'member:3']);
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('button', { name: '박회원 제거' }));
    });
    fireEvent.click(screen.getByRole('button', { name: '박회원 제거' }));
    fireEvent.click(screen.getByRole('button', { name: '김회원 제거' }));
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('button', { name: '회원 찾기' }));
    });
    expect(picked).toEqual([]);
  });

  it('고른 것이 20건을 넘으면 폼에는 20건만 보이고 나머지는 펼친다', async () => {
    const refs = Array.from({ length: 120 }, (_, index) => `member:${String(index + 1)}`);
    setup = { initial: refs };
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [DESCRIBE]: () =>
        json(200, {
          items: refs.map((_, index) => candidate(index + 1, `회원${index + 1}`)),
          missing: [],
        }),
    });
    await heading('부품 테스트');
    const list = within(await screen.findByRole('list', { name: '선택한 사람 120명' }));
    expect(list.getAllByRole('listitem')).toHaveLength(20);
    const more = screen.getByRole('button', { name: '나머지 100건도 표시' });
    fireEvent.click(more);
    expect(list.getAllByRole('listitem')).toHaveLength(120);
    expect(more.getAttribute('aria-expanded')).toBe('true');

    // 대화상자의 고른 것 표도 페이지로 나눈다
    const dialog = await openPicker('회원 찾기');
    expect(await dialog.findAllByRole('rowheader')).toHaveLength(20);
    fireEvent.click(dialog.getByRole('button', { name: '100개' }));
    expect(dialog.getAllByRole('rowheader')).toHaveLength(100);
  });

  it('결과가 없으면 탈퇴 회원은 찾을 수 없다고 알리고, 제공 대장에서는 넘긴 자료를 적는 곳도 알린다', async () => {
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [searchKey('provisions', 'member', '없는 사람')]: () => json(200, foundPage([])),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('회원 찾기');
    searchPicker(dialog, '없는 사람');
    await waitFor(() => {
      expect(status()?.textContent).toBe(
        '검색 결과가 없습니다. 탈퇴해 파기된 회원은 찾을 수 없습니다. 탈퇴한 회원에게 넘긴 자료가 보류와 관련 있으면 법적 보류 화면에서 그 보류의 "수사기관에 제공한 자료"에 기록합니다.',
      );
    });
    expect(dialog.queryByRole('table')).toBeNull();
    // 고른 것 없이 [선택]을 누르면 닫지 않고 알린다
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    expect(dialog.getByText('검색 결과의 표에서 먼저 선택해 주세요.')).toBeDefined();
  });

  it('종류가 여럿이면 서버가 준 순서와 관계없이 회원부터 찾는다', async () => {
    open({ [kindsKey('provisions')]: () => json(200, { items: [FORM, MEMBER] }) });
    await heading('부품 테스트');
    const dialog = await openPicker('정보주체 찾기');
    expect(chosenValue(dialog.getByRole('combobox', { name: /찾을 종류/ }))).toBe('member');
  });

  it('종류가 여럿이면 결과가 없을 때 다른 종류로 바꿔 찾아 보라고 알린다', async () => {
    open({
      [kindsKey('provisions')]: () =>
        json(200, { items: [MEMBER, { ...MEMBER, type: 'form-submission', label: '폼 제출' }] }),
      [searchKey('provisions', 'member', '없는 사람')]: () => json(200, foundPage([])),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('정보주체 찾기');
    searchPicker(dialog, '없는 사람');
    await waitFor(() => {
      expect(status()?.textContent).toContain(
        '지금은 "회원"에서만 찾았습니다. 찾는 사람이 없으면 [찾을 종류]를 변경해 다시 검색해 주세요.',
      );
    });
  });

  it('서버가 검색어를 거부하면 그 이유를 검색 칸에 보이고, 다른 실패는 다시 검색하라고 알린다', async () => {
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [searchKey('provisions', 'member', 'ab')]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'q', message: '검색어를 두 글자 이상 입력해 주세요.' }],
        }),
      [searchKey('provisions', 'member', 'cd')]: () => problem(500, 'internal'),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('회원 찾기');
    searchPicker(dialog, 'ab');
    await waitFor(() => {
      expect(
        dialog.getByRole('searchbox', { name: '검색어(필수)' }).getAttribute('aria-invalid'),
      ).toBe('true');
    });
    searchPicker(dialog, 'cd');
    expect(await dialog.findByRole('alert')).toBeDefined();
    expect(dialog.queryByRole('table')).toBeNull();
  });

  it('저장된 참조는 이름을 다시 보이고, 원천이 파기된 것은 "파기됨"으로 보인다', async () => {
    setup = { initial: ['member:1', 'member:99'] };
    const backend = open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [DESCRIBE]: () => json(200, { items: [candidate(1, '김회원')], missing: ['member:99'] }),
    });
    await heading('부품 테스트');
    const list = within(screen.getByRole('list', { name: '선택한 사람 2명' }));
    expect(await list.findByRole('button', { name: '김회원 제거' })).toBeDefined();
    expect(await list.findByRole('button', { name: '회원 99번 제거' })).toBeDefined();
    expect(list.getByText(/파기됨/)).toBeDefined();
    expect(backend.bodyOf(DESCRIBE)).toEqual({
      context: 'provisions',
      refs: ['member:1', 'member:99'],
    });
    expect(backend.count(DESCRIBE)).toBe(1);
  });

  it('상세의 이름 보기도 같은 방법으로 이름과 "파기됨"을 보인다', async () => {
    open(
      {
        [kindsKey('audit')]: () => json(200, { items: [MEMBER] }),
        [DESCRIBE]: () => json(200, { items: [candidate(1, '김회원')], missing: ['member:99'] }),
      },
      '/names',
    );
    await heading('이름 보기');
    await waitFor(() => {
      expect(screen.getByTestId('names').textContent).toBe('김회원 (회원 1번), 회원 99번 (파기됨)');
    });
    // 회원 화면을 볼 수 없는 관리자에게는 링크를 두지 않는다
    expect(within(screen.getByTestId('names')).queryByRole('link')).toBeNull();
  });

  it('회원 화면을 볼 수 있는 관리자에게는 회원의 이름을 회원 상세로 가는 링크로 보인다', async () => {
    open(
      {
        [ME]: () => json(200, me({ permissions: ['members:VIEW'] })),
        [kindsKey('audit')]: () => json(200, { items: [MEMBER] }),
        [DESCRIBE]: () => json(200, { items: [candidate(1, '김회원')], missing: ['member:99'] }),
      },
      '/names',
    );
    await heading('이름 보기');
    const names = within(screen.getByTestId('names'));
    const link = await names.findByRole('link', { name: '김회원' });
    expect(link.getAttribute('href')).toMatch(/\/members\/1$/);
    expect(names.getAllByRole('link')).toHaveLength(1);
    expect(screen.getByTestId('names').textContent).toBe('김회원 (회원 1번), 회원 99번 (파기됨)');
  });

  it('이름을 불러오지 못하면 불러오는 중에 머물지 않고 그렇다고 보인다', async () => {
    open(
      {
        [kindsKey('audit')]: () => json(200, { items: [MEMBER] }),
        [DESCRIBE]: () => problem(500, 'internal', {}),
      },
      '/names',
    );
    await heading('이름 보기');
    await waitFor(() => {
      expect(screen.getByTestId('names').textContent).toBe(
        '회원 1번(이름을 불러오지 못함), 회원 99번(이름을 불러오지 못함)',
      );
    });
  });

  it('종류의 이름이 오기 전에는 내부 키를 보이지 않고, 받지 못하면 그렇다고 알린다', async () => {
    const held = heldRoute(() => problem(500, 'internal', {}));
    open(
      {
        [kindsKey('audit')]: held.route,
        [DESCRIBE]: () => json(200, { items: [candidate(1, '김회원')], missing: ['member:99'] }),
      },
      '/names',
    );
    await heading('이름 보기');
    await waitFor(() => {
      expect(screen.getByTestId('names').textContent).toBe(
        '김회원 (회원 1번), 정보주체 99번 (파기됨)',
      );
    });

    held.release();
    await waitFor(() => {
      expect(screen.getByTestId('names').textContent).toBe(
        '김회원 (회원 1번), 이름을 불러오지 못한 항목(member) 99번 (파기됨)',
      );
    });
  });

  it('종류 목록에 없는 종류(없앤 기능)는 키를 그대로 보인다', async () => {
    open(
      {
        [kindsKey('audit')]: () => json(200, { items: [] }),
        [DESCRIBE]: () => json(200, { items: [candidate(1, '김회원')], missing: ['member:99'] }),
      },
      '/names',
    );
    await heading('이름 보기');
    await waitFor(() => {
      expect(screen.getByTestId('names').textContent).toBe(
        '김회원 (회원 1번), member 99번 (파기됨)',
      );
    });
  });

  it('한도를 넘겨 고르면 더하지 않고 묶음으로 고르라고 알린다. 모두 선택으로도 넘지 못한다', async () => {
    setup = { max: 2 };
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }),
      [searchKey('provisions', 'member', '회원')]: () =>
        json(
          200,
          foundPage([candidate(1, '김회원'), candidate(2, '이회원'), candidate(3, '박회원')]),
        ),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('회원 찾기');
    searchPicker(dialog, '회원');
    fireEvent.click(await dialog.findByLabelText('이 페이지의 모든 행 선택'));
    expect(document.querySelector('[data-kasl-picker-count]')?.textContent).toMatch(/^0건/);
    fireEvent.click(dialog.getByLabelText('김회원 선택'));
    fireEvent.click(dialog.getByLabelText('이회원 선택'));
    expect(dialog.queryByRole('alert')).toBeNull();
    fireEvent.click(dialog.getByLabelText('박회원 선택'));
    expect(dialog.getByRole('alert').textContent).toBe(
      '한 번에 2명까지 선택할 수 있습니다. 더 많으면 전체나 조건으로 선택하는 방법을 사용합니다.',
    );
    expect(dialog.getByLabelText<HTMLInputElement>('박회원 선택').checked).toBe(false);
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    expect(picked).toEqual(['member:1', 'member:2']);
  });

  it('한 사람만 고르는 자리는 표의 라디오로 고르고 [선택]으로 바꾼다. 종류는 넘긴 것만 보인다', async () => {
    setup = { max: 1, types: ['member'] };
    open({
      [kindsKey('provisions')]: () => json(200, { items: [MEMBER, FORM] }),
      [searchKey('provisions', 'member', '회원')]: () =>
        json(200, foundPage([candidate(1, '김회원'), candidate(2, '이회원')])),
    });
    await heading('부품 테스트');
    const dialog = await openPicker('회원 찾기');
    expect(dialog.queryByRole('combobox', { name: '찾을 종류' })).toBeNull();
    searchPicker(dialog, '회원');
    fireEvent.click(await dialog.findByRole('radio', { name: '김회원 선택' }));
    fireEvent.click(dialog.getByRole('radio', { name: '이회원 선택' }));
    expect(dialog.getAllByRole<HTMLInputElement>('radio').map((each) => each.checked)).toEqual([
      false,
      true,
    ]);
    expect(dialog.queryByLabelText('이 페이지의 모든 행 선택')).toBeNull();
    expect(picked).toEqual([]);
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    expect(picked).toEqual(['member:2']);
    expect(screen.getByRole('button', { name: '이회원 제거' })).toBeDefined();
  });

  it('종류를 받지 못하면 알리고, 고를 종류가 없으면 그렇다고 보인다', async () => {
    open({ [kindsKey('provisions')]: () => problem(500, 'internal') });
    await heading('부품 테스트');
    expect(
      await screen.findByText(
        '선택할 수 있는 종류를 불러오지 못했습니다. 화면을 새로 고쳐 주세요.',
      ),
    ).toBeDefined();
    cleanup();
    document.body.replaceChildren();
    document.head.replaceChildren();

    setup = { types: ['comment'] };
    open({ [kindsKey('provisions')]: () => json(200, { items: [MEMBER] }) });
    await heading('부품 테스트');
    expect(
      await screen.findByText('이 사이트에는 여기서 선택할 수 있는 정보주체 종류가 없습니다.'),
    ).toBeDefined();
  });
});

describe('묶음 조건', () => {
  it('종류가 준 칸을 그리고, 기준일 없이 미리 보면 기준일로 돌아가며, 미리 본 인원을 상태 줄로 알린다', async () => {
    const backend = open(
      { [PREVIEW]: () => json(200, { count: 3, summary: '회원(상태 활성), 2026-12-01 기준' }) },
      '/group',
    );
    await heading('묶음 테스트');
    const box = within(screen.getByRole('group', { name: '회원 묶음 조건' }));
    expect(box.getByText('조건을 비워 두면 이 종류의 전체입니다.')).toBeDefined();
    expect(box.getByLabelText('가입 시작 날짜')).toBeDefined();
    const asOf = box.getByLabelText('명단 기준일 (필수)');

    fireEvent.click(box.getByRole('button', { name: '인원 미리 보기' }));
    expect(box.getByText('명단 기준일을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(asOf);
    expect(backend.count(PREVIEW)).toBe(0);

    chooseOption(box.getByRole('combobox', { name: '상태' }), 'ACTIVE');
    fireEvent.change(asOf, { target: { value: '2026-12-01' } });
    expect(group).toEqual({ condition: { status: 'ACTIVE' }, asOf: '2026-12-01' });
    fireEvent.click(box.getByRole('button', { name: '인원 미리 보기' }));
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-data-subject-group-preview]')?.textContent).toBe(
        '회원(상태 활성), 2026-12-01 기준: 3명',
      );
    });
    expect(backend.bodyOf(PREVIEW)).toEqual({
      context: 'provisions',
      type: 'member',
      condition: { status: 'ACTIVE' },
      asOf: '2026-12-01',
    });
  });
});
