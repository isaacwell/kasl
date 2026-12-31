// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { type ReactNode, useState } from 'react';
import { Link, MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  AdminDialog,
  AdminForm,
  AdminLayout,
  AdminTabs,
  Button,
  CheckboxField,
  ConfirmDialog,
  DataTable,
  type DataTableSort,
  EmptyState,
  ErrorState,
  IconButton,
  LinkButton,
  LoadingState,
  Notice,
  RadioGroupField,
  ReasonDialog,
  ReauthPrompt,
  ReorderList,
  SelectField,
  Status,
  StatusBadge,
  SwitchField,
  TextField,
  TextLink,
  ThemeMenu,
  ThemeSelect,
  icons,
  useNotify,
  SearchPanel,
} from '../src/admin/index.ts';
import { LIVE_REGION_ATTRIBUTE, LiveRegion } from '../src/headless/a11y/live-region.tsx';
import { ActionStatus, useActionStatus } from '../src/admin/ActionStatus.tsx';
import { ApiError } from '../src/api/errors.ts';
import { type Scope, expectCloseGuarded } from './close-guard.ts';
import { chooseOption } from './select-helpers.ts';

beforeEach(() => {
  // 레이아웃이 하는 것처럼 알림 영역을 먼저 만들어 둔다
  render(<LiveRegion />);
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: false,
    media: query,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }));
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.documentElement.removeAttribute('data-theme');
  document.documentElement.removeAttribute('data-contrast');
  localStorage.clear();
});

const live = (role: 'status' | 'alert' = 'status') =>
  document.querySelector(`[${LIVE_REGION_ATTRIBUTE}] [role="${role}"]`)?.textContent ?? '';

function inLayout(page: ReactNode, initial = '/', next: ReactNode = null) {
  return render(
    <MemoryRouter initialEntries={[initial]}>
      <Routes>
        <Route
          element={
            <AdminLayout
              siteName="Sample site"
              nav={[
                { to: '/notices', label: 'Manage notices', group: 'content' },
                { to: '/trash', label: 'Trash', group: 'content' },
                { to: '/accounts', label: 'Accounts', group: 'security' },
                { to: '/events', label: 'Manage events' },
              ]}
            />
          }
        >
          <Route path="/" element={page} />
          <Route
            path="/notices"
            element={
              <>
                <Link to="/">back</Link>
                <Link to="/notices/1">detail</Link>
                {next}
              </>
            }
          />
          <Route path="/notices/1" element={<Link to="/accounts">to accounts</Link>} />
          <Route path="/accounts" element={<Link to="/">home</Link>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  );
}

describe('AdminLayout', () => {
  it('건너뛰기 링크가 맨 앞에 있고 랜드마크(banner, navigation, main)를 갖춘다', () => {
    inLayout(<h1>Dashboard page</h1>);

    const first = document.querySelector('a, button, input');
    expect(first).toBe(screen.getByRole('link', { name: '본문 바로가기' }));
    expect(screen.getByRole('banner').textContent).toContain('Sample site');
    expect(screen.getByRole('navigation', { name: '관리자 메뉴' })).toBeDefined();
    expect(screen.getByRole('main').id).toBe('kasl-main');

    fireEvent.click(first!);
    expect(document.activeElement).toBe(screen.getByRole('main'));
  });

  it('메뉴는 대시보드 다음에 묶음의 순서로 나뉘고, 지금 위치에 aria-current가 붙는다', () => {
    inLayout(<h1>Dashboard page</h1>, '/notices');
    const nav = screen.getByRole('navigation', { name: '관리자 메뉴' });

    const links = within(nav)
      .getAllByRole('link', { hidden: true })
      .map((link) => link.textContent);
    expect(links).toEqual(['대시보드', 'Manage notices', 'Trash', 'Accounts', 'Manage events']);
    expect(
      within(nav)
        .getAllByRole('heading', { level: 2 })
        .map((heading) => heading.textContent),
    ).toEqual(['콘텐츠', '보안·점검', '사이트 기능']);
    const heading = within(nav).getByRole('heading', { level: 2, name: '사이트 기능' });
    expect(
      heading.compareDocumentPosition(
        within(nav).getByRole('link', { name: 'Manage events', hidden: true }),
      ) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(
      within(nav).getByRole('link', { name: 'Manage notices' }).getAttribute('aria-current'),
    ).toBe('page');
    expect(within(nav).getByRole('link', { name: '대시보드' }).hasAttribute('aria-current')).toBe(
      false,
    );
  });

  it('지금 화면이 든 묶음만 펼치고, 다른 묶음은 묶음 이름의 버튼으로 편다', () => {
    inLayout(<h1>Dashboard page</h1>, '/notices');
    const nav = within(screen.getByRole('navigation', { name: '관리자 메뉴' }));
    const expanded = () =>
      nav
        .getAllByRole('button')
        .filter((button) => button.getAttribute('aria-expanded') === 'true')
        .map((button) => button.textContent);
    const content = nav.getByRole('button', { name: '콘텐츠' });
    const security = nav.getByRole('button', { name: '보안·점검' });

    expect(expanded()).toEqual(['콘텐츠']);
    const list = document.getElementById(security.getAttribute('aria-controls')!)!;
    expect(list.hidden).toBe(true);
    expect(nav.queryByRole('link', { name: 'Accounts' })).toBeNull();

    fireEvent.click(security);
    expect(security.getAttribute('aria-expanded')).toBe('true');
    expect(list.hidden).toBe(false);
    expect(nav.getByRole('link', { name: 'Accounts' })).toBeDefined();
    fireEvent.click(content);
    expect(expanded()).toEqual(['보안·점검']);
    // 저장하지 않는다
    expect(localStorage.length).toBe(0);
  });

  it('같은 묶음 안에서 옮기면 펴고 접은 것이 남고, 다른 묶음의 화면으로 옮기면 그 묶음만 펼친다', () => {
    inLayout(<h1>Dashboard page</h1>, '/notices');
    const nav = within(screen.getByRole('navigation', { name: '관리자 메뉴' }));
    const expanded = () =>
      nav
        .getAllByRole('button')
        .filter((button) => button.getAttribute('aria-expanded') === 'true')
        .map((button) => button.textContent);
    fireEvent.click(nav.getByRole('button', { name: '사이트 기능' }));
    expect(expanded()).toEqual(['콘텐츠', '사이트 기능']);

    // 목록 → 상세: 같은 콘텐츠 묶음이라 그대로다
    fireEvent.click(screen.getByRole('link', { name: 'detail' }));
    expect(expanded()).toEqual(['콘텐츠', '사이트 기능']);

    // 다른 묶음(보안·점검)의 화면으로 옮기면 그 묶음만 펼친다
    fireEvent.click(screen.getByRole('link', { name: 'to accounts' }));
    expect(expanded()).toEqual(['보안·점검']);
    expect(nav.getByRole('link', { name: 'Accounts' }).getAttribute('aria-current')).toBe('page');

    // 묶음 밖의 화면(대시보드)에서는 모두 접어 묶음 이름만 보인다
    fireEvent.click(screen.getByRole('link', { name: 'home' }));
    expect(expanded()).toEqual([]);
    expect(nav.getAllByRole('link').map((link) => link.textContent)).toEqual(['대시보드']);
  });

  it('좁은 화면용 메뉴 버튼은 aria-expanded로 상태를 알린다', () => {
    inLayout(<h1>Dashboard page</h1>);
    const toggle = screen.getByRole('button', { name: '메뉴' });

    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    fireEvent.click(toggle);
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(document.getElementById(toggle.getAttribute('aria-controls')!)).not.toBeNull();
  });
});

describe('알림 영역 (useNotify)', () => {
  function Page() {
    const notify = useNotify();
    return (
      <>
        <h1>Page</h1>
        <button
          type="button"
          onClick={() => {
            notify('저장했습니다.');
          }}
        >
          save
        </button>
        <button
          type="button"
          onClick={() => {
            // 오류는 화면을 옮긴 뒤의 결과일 때만 낼 수 있다(`keepOnNavigate`가 없으면 타입 오류)
            notify('저장하지 못했습니다.', { tone: 'danger', keepOnNavigate: true });
          }}
        >
          fail
        </button>
        <button
          type="button"
          onClick={() => {
            notify('목록에서도 보입니다.', { keepOnNavigate: true });
          }}
        >
          keep
        </button>
        <Link to="/notices">go</Link>
      </>
    );
  }

  it('본문 위 알림 영역에 글로 보이고 aria-live로 읽힌다', () => {
    inLayout(<Page />);

    fireEvent.click(screen.getByRole('button', { name: 'save' }));

    const region = screen.getByRole('region', { name: '알림' });
    expect(region.textContent).toContain('완료: 저장했습니다.');
    expect(screen.getByRole('main').contains(region)).toBe(true);
    expect(live()).toBe('저장했습니다.');
  });

  it('오류 알림은 assertive로 읽히고, 새 알림이 앞의 알림을 바꾼다', () => {
    inLayout(<Page />);

    fireEvent.click(screen.getByRole('button', { name: 'save' }));
    fireEvent.click(screen.getByRole('button', { name: 'fail' }));

    expect(live('alert')).toBe('저장하지 못했습니다.');
    expect(document.querySelectorAll('[data-kasl-notice]')).toHaveLength(1);
    expect(screen.getByRole('region', { name: '알림' }).textContent).toContain(
      '오류: 저장하지 못했습니다.',
    );
  });

  it('창 밖의 알림이라도 창을 옮기지 않고 초점은 누른 버튼에 둔다', () => {
    // Given: 알림 영역이 창 위로 스크롤되어 나가 있다
    const rect = vi
      .spyOn(HTMLElement.prototype, 'getBoundingClientRect')
      .mockReturnValue({ top: -600, bottom: -500 } as DOMRect);
    const scroll = vi.fn();
    const original = Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'scrollIntoView');
    HTMLElement.prototype.scrollIntoView = scroll;
    inLayout(<Page />);

    // When: 성공
    fireEvent.click(screen.getByRole('button', { name: 'save' }));

    // Then
    expect(scroll).not.toHaveBeenCalled();

    // When: 실패
    const fail = screen.getByRole('button', { name: 'fail' });
    fail.focus();
    fireEvent.click(fail);

    // Then
    expect(screen.getByRole('region', { name: '알림' }).textContent).toContain(
      '오류: 저장하지 못했습니다.',
    );
    expect(scroll).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(fail);
    rect.mockRestore();
    if (original === undefined) {
      Reflect.deleteProperty(HTMLElement.prototype, 'scrollIntoView');
    } else {
      Object.defineProperty(HTMLElement.prototype, 'scrollIntoView', original);
    }
  });

  it('저절로 사라지지 않는다. 닫기 버튼으로 닫고, 닫으면 초점이 본문으로 간다', () => {
    vi.useFakeTimers();
    inLayout(<Page />);
    fireEvent.click(screen.getByRole('button', { name: 'save' }));

    act(() => {
      vi.advanceTimersByTime(10 * 60_000);
    });
    expect(screen.getByRole('region', { name: '알림' })).toBeDefined();

    const dismiss = screen.getByRole('button', { name: '알림 닫기' });
    dismiss.focus();
    fireEvent.click(dismiss);
    expect(screen.queryByRole('region', { name: '알림' })).toBeNull();
    expect(document.activeElement).toBe(screen.getByRole('main'));
  });

  it('페이지를 옮기면 지우고, 남기기로 한 알림은 다음 화면까지만 남긴다', () => {
    inLayout(<Page />);

    fireEvent.click(screen.getByRole('button', { name: 'save' }));
    fireEvent.click(screen.getByRole('link', { name: 'go' }));
    expect(screen.queryByRole('region', { name: '알림' })).toBeNull();

    fireEvent.click(screen.getByRole('link', { name: 'back' }));
    fireEvent.click(screen.getByRole('button', { name: 'keep' }));
    fireEvent.click(screen.getByRole('link', { name: 'go' }));
    expect(screen.getByRole('region', { name: '알림' }).textContent).toContain(
      '목록에서도 보입니다.',
    );
    fireEvent.click(screen.getByRole('link', { name: 'back' }));
    expect(screen.queryByRole('region', { name: '알림' })).toBeNull();
  });

  it('앞 화면에서 남겨 온 결과는 이 화면에서 다음 일을 마치면 지운다. 실패 알림은 남긴다', () => {
    function Work() {
      const status = useActionStatus();
      return (
        <>
          <button
            type="button"
            onClick={() => {
              status.succeed(() => '저장했습니다.');
            }}
          >
            work
          </button>
          <ActionStatus state={status.state} />
        </>
      );
    }
    const region = () => screen.queryByRole('region', { name: '알림' });
    const go = (notice: string) => {
      const view = inLayout(<Page />, '/', <Work />);
      fireEvent.click(screen.getByRole('button', { name: notice }));
      fireEvent.click(screen.getByRole('link', { name: 'go' }));
      return view;
    };

    const kept = go('keep');
    expect(region()?.textContent).toContain('목록에서도 보입니다.');
    fireEvent.click(screen.getByRole('button', { name: 'work' }));
    expect(region()).toBeNull();
    kept.unmount();

    go('fail');
    fireEvent.click(screen.getByRole('button', { name: 'work' }));
    expect(region()?.textContent).toContain('저장하지 못했습니다.');
  });

  it('Notice: 색조의 뜻을 화면 낭독기용 글자로도 전한다', () => {
    render(
      <Notice tone="warning" title="공개할 수 없습니다">
        설명 요청 이미지가 있습니다.
      </Notice>,
    );

    expect(document.querySelector('[data-kasl-notice]')!.textContent).toBe(
      '주의: 공개할 수 없습니다설명 요청 이미지가 있습니다.',
    );
    expect(document.querySelector('svg')!.getAttribute('aria-hidden')).toBe('true');
  });
});

describe('버튼', () => {
  it('Button의 기본 type은 button이고, IconButton은 이름을 갖는다', () => {
    render(
      <>
        <Button>Cancel</Button>
        <IconButton label="공지 닫기">
          <icons.CloseIcon />
        </IconButton>
      </>,
    );

    expect(screen.getByRole('button', { name: 'Cancel' }).getAttribute('type')).toBe('button');
    const icon = screen.getByRole('button', { name: '공지 닫기' });
    expect(icon.querySelector('svg')!.getAttribute('aria-hidden')).toBe('true');
  });

  it('LinkButton과 TextLink는 링크이고, 새 창이면 알림 글자가 붙는다', () => {
    render(
      <MemoryRouter>
        <LinkButton to="/notices">Notices</LinkButton>
        <TextLink href="https://example.org/" newWindow>
          Guide
        </TextLink>
      </MemoryRouter>,
    );

    expect(screen.getByRole('link', { name: 'Notices' }).getAttribute('href')).toBe('/notices');
    expect(screen.getByRole('link', { name: 'Guide (새 창)' }).getAttribute('target')).toBe(
      '_blank',
    );
  });
});

describe('입력 칸', () => {
  it('TextField: 레이블, 필수 글자, 도움말, 오류, autocomplete를 연결한다', () => {
    render(
      <TextField
        label="메일 주소"
        required
        autoComplete="email"
        help="보안 알림을 보냅니다."
        error="메일 주소 형식이 아닙니다."
        value="wrong"
        onChange={vi.fn()}
      />,
    );
    const input = screen.getByRole<HTMLInputElement>('textbox', { name: /^메일 주소\s*\(필수\)$/ });

    expect(input.required).toBe(true);
    expect(input.getAttribute('autocomplete')).toBe('email');
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(input.value).toBe('wrong');
    const described = input
      .getAttribute('aria-describedby')!
      .split(' ')
      .map((id) => document.getElementById(id)!.textContent);
    expect(described).toEqual(['메일 주소 형식이 아닙니다.', '보안 알림을 보냅니다.']);
    expect(document.querySelectorAll(`label[for="${input.id}"]`)).toHaveLength(1);
  });

  it('TextField: 오류가 없으면 aria-invalid와 오류 연결이 없다', () => {
    render(<TextField label="이름" autoComplete="name" value="" onChange={vi.fn()} />);
    const input = screen.getByRole('textbox', { name: '이름' });

    expect(input.hasAttribute('aria-invalid')).toBe(false);
    expect(input.hasAttribute('aria-describedby')).toBe(false);
  });

  it('SelectField와 CheckboxField는 바뀐 값을 돌려준다', () => {
    const onRole = vi.fn();
    const onAgree = vi.fn();
    render(
      <>
        <SelectField
          label="역할"
          value="editor"
          onChange={onRole}
          options={[
            { value: 'editor', label: '편집자' },
            { value: 'viewer', label: '열람자' },
          ]}
        />
        <CheckboxField label="안내를 확인했습니다" required value={false} onChange={onAgree} />
      </>,
    );

    chooseOption(screen.getByRole('combobox', { name: '역할' }), 'viewer');
    fireEvent.click(screen.getByRole('checkbox', { name: /^안내를 확인했습니다\s*\(필수\)$/ }));

    expect(onRole).toHaveBeenCalledWith('viewer');
    expect(onAgree).toHaveBeenCalledWith(true);
  });

  it('RadioGroupField: 묶음의 이름과 오류가 묶음에 연결된다', () => {
    const onChange = vi.fn();
    render(
      <RadioGroupField
        label="알림 받는 방법"
        name="channel"
        required
        value=""
        error="하나를 골라 주세요."
        onChange={onChange}
        options={[
          { value: 'mail', label: '메일' },
          { value: 'none', label: '받지 않음', help: '대시보드에서만 봅니다.' },
        ]}
      />,
    );
    const group = screen.getByRole('radiogroup', { name: /^알림 받는 방법\s*\(필수\)$/ });

    expect(group.getAttribute('aria-invalid')).toBe('true');
    expect(group.getAttribute('aria-required')).toBe('true');
    expect(document.getElementById(group.getAttribute('aria-describedby')!)!.textContent).toBe(
      '하나를 골라 주세요.',
    );
    fireEvent.click(within(group).getByRole('radio', { name: '받지 않음' }));
    expect(onChange).toHaveBeenCalledWith('none');
  });

  it('SwitchField: switch 역할이고 상태를 글자로도 보인다', () => {
    function Example() {
      const [on, setOn] = useState(false);
      return <SwitchField label="자동 저장" value={on} onChange={setOn} />;
    }
    render(<Example />);
    const control = screen.getByRole<HTMLInputElement>('switch', { name: '자동 저장' });

    expect(control.checked).toBe(false);
    expect(screen.getByText('사용 안 함')).toBeDefined();
    fireEvent.click(control);
    expect(control.checked).toBe(true);
    expect(screen.getByText('사용')).toBeDefined();
  });
});

describe('상태 표시', () => {
  it('상태를 글자로 보이고 아이콘은 장식이다', () => {
    render(
      <>
        <Status status="published" />
        <Status status="altRequested" />
        <StatusBadge tone="danger">발송 실패</StatusBadge>
      </>,
    );

    expect(screen.getByText('공개')).toBeDefined();
    expect(screen.getByText('설명 요청')).toBeDefined();
    expect(screen.getByText('발송 실패').querySelector('svg[aria-hidden="true"]')).not.toBeNull();
  });
});

describe('DataTable', () => {
  interface Post {
    id: string;
    title: string;
    date: string;
  }
  const rows: Post[] = [
    { id: '1', title: 'First', date: '2026-01-05' },
    { id: '2', title: 'Second', date: '2026-02-05' },
  ];

  function Table({ data = rows, onAction = vi.fn() }: { data?: Post[]; onAction?: () => void }) {
    const [sort, setSort] = useState<DataTableSort>({ column: 'date', direction: 'ascending' });
    const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
    const [page, setPage] = useState(1);
    return (
      <DataTable
        caption="Notices"
        summary="Title and date."
        columns={[
          {
            id: 'title',
            header: 'Title',
            cell: (row) => row.title,
            sortable: true,
            rowHeader: true,
          },
          { id: 'date', header: 'Date', cell: (row) => row.date, sortable: true },
          { id: 'author', header: 'Author', cell: () => 'Kim' },
        ]}
        rows={data}
        getRowId={(row) => row.id}
        getRowName={(row) => row.title}
        sort={sort}
        onSortChange={setSort}
        selection={{ selected, onChange: setSelected }}
        rowActions={() => [{ id: 'edit', label: 'Edit', onSelect: onAction }]}
        pagination={{ page, pageCount: 3, onPageChange: setPage }}
        empty="No notices yet."
      />
    );
  }

  it('표 제목(caption), 열 제목, 행 머리글을 갖춘 표다', () => {
    render(<Table />);
    const table = screen.getByRole('table', { name: /Notices/ });

    expect(table.querySelector('caption')!.textContent).toContain('Title and date.');
    expect(within(table).getByRole('columnheader', { name: 'Author' })).toBeDefined();
    expect(within(table).getByRole('rowheader', { name: /First/ }).getAttribute('scope')).toBe(
      'row',
    );
  });

  it('정렬 버튼을 누르면 aria-sort가 바뀌고 알림이 나오며 초점은 버튼에 남는다', () => {
    render(<Table />);
    const header = (name: string) => screen.getByRole('columnheader', { name });
    expect(header('Date').getAttribute('aria-sort')).toBe('ascending');
    expect(header('Title').getAttribute('aria-sort')).toBe('none');
    expect(header('Author').hasAttribute('aria-sort')).toBe(false);

    const button = within(header('Title')).getByRole('button', { name: 'Title' });
    button.focus();
    fireEvent.click(button);
    expect(header('Title').getAttribute('aria-sort')).toBe('ascending');
    expect(header('Date').getAttribute('aria-sort')).toBe('none');

    fireEvent.click(button);
    expect(header('Title').getAttribute('aria-sort')).toBe('descending');
    expect(live()).toBe('Title 내림차순으로 정렬했습니다.');
    expect(document.activeElement).toBe(button);
  });

  it('행마다 이름이 붙은 선택 체크박스가 있고 고른 수를 글자로 보인다', () => {
    render(<Table />);
    const all = screen.getByRole<HTMLInputElement>('checkbox', {
      name: '이 페이지의 모든 행 선택',
    });

    fireEvent.click(screen.getByRole('checkbox', { name: 'First 선택' }));
    expect(screen.getByText('1개 선택됨')).toBeDefined();
    expect(all.indeterminate).toBe(true);
    expect(screen.getByRole('rowheader', { name: /First/ }).closest('tr')!.dataset).toHaveProperty(
      'selected',
    );

    fireEvent.click(all);
    expect(screen.getByText('2개 선택됨')).toBeDefined();
    expect(all.checked).toBe(true);
    fireEvent.click(all);
    expect(screen.getByText('0개 선택됨')).toBeDefined();
  });

  it('행 동작 메뉴는 행의 이름을 갖고 고른 동작을 실행한다', () => {
    const onAction = vi.fn();
    render(<Table onAction={onAction} />);

    fireEvent.click(screen.getByRole('button', { name: 'Second 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'Edit' }));

    expect(onAction).toHaveBeenCalledOnce();
  });

  it('쪽을 바꾸면 알리고 초점은 그대로 둔다', () => {
    render(<Table />);
    const nav = screen.getByRole('navigation', { name: '페이지 이동' });

    const second = within(nav).getByRole('button', { name: '2페이지' });
    second.focus();
    fireEvent.click(second);

    expect(live()).toBe('2페이지로 이동했습니다.');
    expect(document.activeElement).toBe(
      within(nav).getByRole('button', { name: '현재 페이지, 2페이지' }),
    );
  });

  it('표시 개수(20/50/100)는 누를 때만 바뀌고 알리며, 고른 수는 aria-pressed로 보인다', () => {
    const onPageSizeChange = vi.fn();
    const sized = (totalItems: number) => (
      <DataTable
        caption="Notices"
        columns={[{ id: 'title', header: 'Title', cell: (row: Post) => row.title }]}
        rows={rows}
        getRowId={(row) => row.id}
        getRowName={(row) => row.title}
        pagination={{
          page: 1,
          pageCount: 1,
          onPageChange: vi.fn(),
          pageSize: 20,
          onPageSizeChange,
          totalItems,
        }}
      />
    );
    const { rerender } = render(sized(45));
    const group = screen.getByRole('group', { name: '표시 개수' });
    const option = (name: string) => within(group).getByRole('button', { name });
    expect(option('20개').getAttribute('aria-pressed')).toBe('true');
    expect(option('50개').getAttribute('aria-pressed')).toBe('false');
    // 쪽이 하나뿐이면 쪽 이동은 없어도 행 수는 고를 수 있다
    expect(screen.queryByRole('navigation', { name: '페이지 이동' })).toBeNull();

    fireEvent.click(option('20개'));
    expect(onPageSizeChange).not.toHaveBeenCalled();
    option('50개').focus();
    fireEvent.click(option('50개'));
    expect(onPageSizeChange).toHaveBeenCalledWith(50);
    expect(live()).toBe('50개씩 표시합니다.');
    expect(document.activeElement).toBe(option('50개'));

    // 가장 작은 선택지보다 행이 적으면 고를 뜻이 없어 그리지 않는다
    rerender(sized(20));
    expect(screen.queryByRole('group', { name: '표시 개수' })).toBeNull();
  });

  it('새 결과를 기다리는 동안(busy) 표가 바쁨을 알리고, 선택·일괄 동작을 막고, 쪽 이동 알림은 결과가 온 뒤에 한다', () => {
    const onHide = vi.fn();
    function Busy({ busy }: { busy: boolean }) {
      const [selected, setSelected] = useState<ReadonlySet<string>>(new Set(['1']));
      const [page, setPage] = useState(1);
      return (
        <DataTable
          caption="Notices"
          columns={[{ id: 'title', header: 'Title', cell: (row: Post) => row.title }]}
          rows={rows}
          getRowId={(row) => row.id}
          getRowName={(row) => row.title}
          selection={{ selected, onChange: setSelected }}
          bulkActions={
            <button type="button" onClick={onHide}>
              Hide
            </button>
          }
          pagination={{ page, pageCount: 3, onPageChange: setPage }}
          busy={busy}
        />
      );
    }
    const { rerender } = render(<Busy busy={false} />);
    const nav = screen.getByRole('navigation', { name: '페이지 이동' });
    rerender(<Busy busy />);
    fireEvent.click(within(nav).getByRole('button', { name: '2페이지' }));

    const table = screen.getByRole('table', { name: /Notices/ });
    expect(table.getAttribute('aria-busy')).toBe('true');
    expect(table.querySelector('caption')!.textContent).toContain('불러오는 중');
    const row = screen.getByRole<HTMLInputElement>('checkbox', { name: 'First 선택' });
    const all = screen.getByRole<HTMLInputElement>('checkbox', {
      name: '이 페이지의 모든 행 선택',
    });
    expect(row.getAttribute('aria-disabled')).toBe('true');
    expect(all.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(row);
    fireEvent.click(all);
    expect(row.checked).toBe(true);
    const hide = screen.getByRole<HTMLButtonElement>('button', { name: 'Hide' });
    expect(hide.closest('fieldset')?.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(hide);
    expect(onHide).not.toHaveBeenCalled();
    expect(live()).not.toBe('2페이지로 이동했습니다.');

    rerender(<Busy busy={false} />);
    expect(table.hasAttribute('aria-busy')).toBe(false);
    expect(live()).toBe('2페이지로 이동했습니다.');
    expect(row.hasAttribute('aria-disabled')).toBe(false);
    fireEvent.click(hide);
    expect(onHide).toHaveBeenCalledOnce();
  });

  it('처리 줄: 고르기 전에는 안내를, 고르면 수와 버튼을 보이고, 고른 수는 한 번만 보이고 읽힌다', () => {
    function Bulk({ data }: { data: Post[] }) {
      const [selected, setSelected] = useState<ReadonlySet<string>>(new Set());
      return (
        <DataTable
          caption="Notices"
          columns={[{ id: 'title', header: 'Title', cell: (row: Post) => row.title }]}
          rows={data}
          getRowId={(row) => row.id}
          getRowName={(row) => row.title}
          selection={{ selected, onChange: setSelected }}
          bulkActions={<button type="button">Hide</button>}
        />
      );
    }
    const { rerender } = render(<Bulk data={rows} />);
    const bar = screen.getByRole('group', { name: '선택한 항목 처리' });
    expect(within(bar).getByText('처리할 항목을 표에서 선택해 주세요.')).toBeDefined();
    expect(within(bar).queryByRole('button')).toBeNull();

    const first = screen.getByRole<HTMLInputElement>('checkbox', { name: 'First 선택' });
    first.focus();
    fireEvent.click(first);
    expect(bar.textContent).toContain('1개 선택함');
    expect(screen.getByRole('table').querySelector('caption')!.textContent).toBe('Notices');
    expect(live()).toBe('1개 선택함');
    expect(document.activeElement).toBe(first);

    // 고른 행에만 처리 버튼으로 가는 버튼이 있다
    fireEvent.click(screen.getByRole('button', { name: '선택한 항목의 처리 버튼으로 이동' }));
    expect(document.activeElement).toBe(within(bar).getByRole('button', { name: 'Hide' }));

    fireEvent.click(first);
    expect(live()).toBe('처리할 항목을 표에서 선택해 주세요.');
    expect(within(bar).queryByRole('button')).toBeNull();

    // 고를 행이 없으면 처리 줄도 없다
    rerender(<Bulk data={[]} />);
    expect(screen.queryByRole('group', { name: '선택한 항목 처리' })).toBeNull();
  });

  it('일괄 처리 중에 누른 버튼과 체크박스가 초점을 잃지 않는다', () => {
    function Bulk() {
      const [busy, setBusy] = useState(false);
      return (
        <DataTable
          caption="Notices"
          columns={[{ id: 'title', header: 'Title', cell: (row: Post) => row.title }]}
          rows={[{ id: '1', title: 'First' } as Post]}
          getRowId={(row) => row.id}
          getRowName={(row) => row.title}
          selection={{ selected: new Set(['1']), onChange: vi.fn() }}
          bulkActions={
            <button
              type="button"
              onClick={() => {
                setBusy(true);
              }}
            >
              Hide
            </button>
          }
          busy={busy}
        />
      );
    }
    render(<Bulk />);
    const hide = screen.getByRole<HTMLButtonElement>('button', { name: 'Hide' });
    hide.focus();
    fireEvent.click(hide);

    expect(screen.getByRole('table').getAttribute('aria-busy')).toBe('true');
    expect(document.activeElement).toBe(hide);
    // `disabled`면 브라우저가 초점을 거둔다(jsdom은 거두지 않아 속성을 함께 본다)
    expect(hide.matches(':disabled')).toBe(false);
    for (const box of screen.getAllByRole('checkbox')) {
      expect(box.matches(':disabled')).toBe(false);
    }
  });

  it('행이 없으면 빈 상태를 보이고 전체 선택은 쓸 수 없다', () => {
    render(<Table data={[]} />);

    expect(screen.getByText('No notices yet.')).toBeDefined();
    expect(
      screen.getByRole<HTMLInputElement>('checkbox', { name: '이 페이지의 모든 행 선택' }).disabled,
    ).toBe(true);
  });
});

describe('검색 조건 영역', () => {
  it('검색 폼은 보이는 제목을 이름으로 갖고, SearchPanel 안에서는 제목을 되풀이하지 않는다', () => {
    const { rerender } = render(
      <AdminForm role="search" aria-label="Post filter">
        <span>field</span>
      </AdminForm>,
    );
    expect(screen.getByRole('search', { name: 'Post filter' }).textContent).toBe(
      'Post filterfield',
    );

    rerender(<AdminForm role="search">field</AdminForm>);
    expect(screen.getByRole('search', { name: '검색 조건' })).toBeDefined();

    rerender(
      <SearchPanel>
        <AdminForm role="search" aria-label="Post filter">
          field
        </AdminForm>
      </SearchPanel>,
    );
    const panel = screen.getByRole('group', { name: '검색 조건' });
    expect(within(panel).getByRole('search', { name: 'Post filter' }).textContent).toBe('field');
  });

  it('검색 폼이 아니면 상자와 제목을 그리지 않는다', () => {
    const { container } = render(<AdminForm aria-label="Edit">field</AdminForm>);
    expect(container.textContent).toBe('field');
  });
});

describe('ReorderList', () => {
  interface Item {
    id: string;
    name: string;
  }
  function List({ onMove = vi.fn() }: { onMove?: (ids: string[]) => void }) {
    const [items, setItems] = useState<readonly Item[]>([
      { id: 'a', name: 'About' },
      { id: 'n', name: 'Notices' },
      { id: 'e', name: 'Events' },
    ]);
    return (
      <ReorderList
        label="Menu order"
        items={items}
        getId={(item) => item.id}
        getName={(item) => item.name}
        onReorder={(next) => {
          setItems(next);
          onMove(next.map((item) => item.id));
        }}
      />
    );
  }
  const order = () =>
    within(screen.getByRole('list', { name: 'Menu order' }))
      .getAllByRole('listitem')
      .map((item) => item.dataset['reorderId']);

  it('위로·아래로 버튼으로 순서를 바꾸고 위치를 알리며 초점이 옮긴 항목에 남는다', () => {
    const onMove = vi.fn();
    render(<List onMove={onMove} />);
    const up = screen.getByRole('button', { name: 'Events 위로' });

    up.focus();
    fireEvent.click(up);

    expect(order()).toEqual(['a', 'e', 'n']);
    expect(onMove).toHaveBeenLastCalledWith(['a', 'e', 'n']);
    expect(live()).toBe('Events: 3개 중 2번째로 이동했습니다.');
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Events 위로' }));

    fireEvent.click(screen.getByRole('button', { name: 'About 아래로' }));
    expect(order()).toEqual(['e', 'a', 'n']);
    expect(live()).toBe('About: 3개 중 2번째로 이동했습니다.');
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'About 아래로' }));
  });

  it('맨 위의 "위로"는 aria-disabled이고 누르면 순서는 그대로, 이유를 알린다', () => {
    const onMove = vi.fn();
    render(<List onMove={onMove} />);
    const up = screen.getByRole<HTMLButtonElement>('button', { name: 'About 위로' });

    expect(up.getAttribute('aria-disabled')).toBe('true');
    expect(up.disabled).toBe(false);
    fireEvent.click(up);

    expect(onMove).not.toHaveBeenCalled();
    expect(live()).toBe('About: 이미 맨 위입니다.');
    expect(
      screen.getByRole('button', { name: 'Events 아래로' }).getAttribute('aria-disabled'),
    ).toBe('true');
  });

  it('자리를 글자로 보이고 사용법을 목록에 연결한다', () => {
    render(<List />);
    const list = screen.getByRole('list', { name: 'Menu order' });

    expect(within(list).getAllByRole('listitem')[1]!.textContent).toContain('2 / 3');
    expect(document.getElementById(list.getAttribute('aria-describedby')!)!.textContent).toContain(
      '위로, 아래로 버튼',
    );
  });

  it('끌어서 다른 항목 위에 놓으면 옮기고, 목록 밖에 놓으면 취소한다', () => {
    const onMove = vi.fn();
    render(<List onMove={onMove} />);
    const item = (id: string) => document.querySelector(`[data-reorder-id="${id}"]`)!;
    const dataTransfer = { setData: vi.fn(), effectAllowed: '', dropEffect: '' };

    fireEvent.dragStart(item('e'), { dataTransfer });
    fireEvent.dragEnd(item('e'), { dataTransfer });
    expect(onMove).not.toHaveBeenCalled();

    fireEvent.dragStart(item('e'), { dataTransfer });
    fireEvent.dragOver(item('a'), { dataTransfer });
    fireEvent.drop(item('a'), { dataTransfer });
    expect(order()).toEqual(['e', 'a', 'n']);
    expect(live()).toBe('Events: 3개 중 1번째로 이동했습니다.');
  });
});

describe('대화상자', () => {
  it('ConfirmDialog: 무엇이 일어나는지 설명이 연결되고 처음 초점은 취소다', () => {
    const onConfirm = vi.fn();
    const onCancel = vi.fn();
    render(
      <ConfirmDialog
        open
        danger
        title="공지 3건을 영구 삭제할까요?"
        description="되돌릴 수 없습니다."
        confirmLabel="영구 삭제"
        onConfirm={onConfirm}
        onCancel={onCancel}
      />,
    );
    const dialog = screen.getByRole('alertdialog', { name: '공지 3건을 영구 삭제할까요?' });

    expect(document.getElementById(dialog.getAttribute('aria-describedby')!)!.textContent).toBe(
      '되돌릴 수 없습니다.',
    );
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('button', { name: '닫기' })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '영구 삭제' }));
    expect(onConfirm).toHaveBeenCalledOnce();
    fireEvent.keyDown(dialog, { key: 'Escape' });
    expect(onCancel).toHaveBeenCalledOnce();
  });

  it('ConfirmDialog: 처리 중에는 확인을 다시 누를 수 없다', () => {
    const onConfirm = vi.fn();
    render(
      <ConfirmDialog
        open
        busy
        title="t"
        description="d"
        confirmLabel="삭제"
        onConfirm={onConfirm}
        onCancel={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: '삭제' }));

    expect(onConfirm).not.toHaveBeenCalled();
  });

  it('ConfirmDialog·ReasonDialog: 처리 중에는 취소·Esc·닫기로 닫히지 않는다(요청은 끝까지 가므로)', () => {
    const onCancel = vi.fn();
    const onReasonCancel = vi.fn();
    render(
      <>
        <ConfirmDialog
          open
          busy
          title="확인"
          description="d"
          confirmLabel="삭제"
          onConfirm={vi.fn()}
          onCancel={onCancel}
        />
      </>,
    );
    const confirm = screen.getByRole('alertdialog', { name: '확인' });
    const cancel = within(confirm).getByRole('button', { name: '취소' });
    expect(cancel.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(cancel);
    fireEvent.keyDown(confirm, { key: 'Escape' });
    expect(onCancel).not.toHaveBeenCalled();
    cleanup();

    render(
      <ReasonDialog
        open
        busy
        title="사유"
        description="d"
        confirmLabel="내려받기"
        reasonExample="예: 정기 점검 자료"
        onConfirm={vi.fn()}
        onCancel={onReasonCancel}
      />,
    );
    const reason = screen.getByRole('dialog', { name: '사유' });
    const reasonCancel = within(reason).getByRole('button', { name: '취소' });
    expect(reasonCancel.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(reasonCancel);
    fireEvent.keyDown(reason, { key: 'Escape' });
    for (const close of within(reason).queryAllByRole('button', { name: '닫기' })) {
      fireEvent.click(close);
    }
    expect(onReasonCancel).not.toHaveBeenCalled();
  });

  it('ReasonDialog: 사유를 입력하다 닫으면 묻고, 저장해 닫힌 뒤 다시 열면 비어 있고 묻지 않는다', async () => {
    function Host() {
      const [open, setOpen] = useState(false);
      const close = () => {
        setOpen(false);
      };
      return (
        <>
          <button
            type="button"
            onClick={() => {
              setOpen(true);
            }}
          >
            열기
          </button>
          <ReasonDialog
            open={open}
            title="접속 기록 내려받기"
            description="개인정보가 들어 있습니다."
            confirmLabel="내려받기"
            reasonExample="예: 정기 점검 자료"
            onConfirm={close}
            onCancel={close}
          />
        </>
      );
    }
    render(<Host />);
    const open = () => {
      fireEvent.click(screen.getByRole('button', { name: '열기' }));
    };
    const field = (dialog: Scope) => dialog.getByRole('textbox', { name: /^사유/ });
    await expectCloseGuarded({ name: '접속 기록 내려받기', open, field, value: '분기 점검' });

    open();
    const dialog = within(screen.getByRole('dialog'));
    fireEvent.change(field(dialog), { target: { value: '분기 점검' } });
    fireEvent.click(dialog.getByRole('button', { name: '내려받기' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    open();
    fireEvent.keyDown(screen.getByRole('dialog'), { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('ReasonDialog: 사유가 상대방에게 표시되는지를 주면 공용 도움말이 그 사실을 알린다', () => {
    const helpOf = (visibility?: 'recipient' | 'internal') => {
      const { unmount } = render(
        <ReasonDialog
          open
          title="신청 반려"
          description="신청을 반려합니다."
          confirmLabel="반려"
          reasonExample="예: 정원이 찼습니다."
          {...(visibility === undefined ? {} : { reasonVisibility: visibility })}
          onConfirm={vi.fn()}
          onCancel={vi.fn()}
        />,
      );
      const ids = screen.getByRole('textbox', { name: /^사유/ }).getAttribute('aria-describedby');
      const text = (ids ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join(' ');
      unmount();
      return text;
    };

    expect(helpOf()).toContain('감사 로그에 남습니다.');
    expect(helpOf()).not.toContain('상대방');
    expect(helpOf('recipient')).toContain('상대방에게 그대로 표시되고');
    expect(helpOf('recipient')).toContain('다른 사람의 개인정보');
    expect(helpOf('internal')).toContain('상대방에게는 표시되지 않습니다');
    for (const each of [undefined, 'recipient', 'internal'] as const) {
      expect(helpOf(each)).toContain('예: 정원이 찼습니다.');
    }
  });

  it('ReasonDialog: 사유가 없으면 칸 옆에 오류를 보이고 초점을 칸으로 옮긴다', () => {
    const onConfirm = vi.fn();
    render(
      <ReasonDialog
        open
        title="접속 기록 내려받기"
        description="개인정보가 들어 있습니다."
        confirmLabel="내려받기"
        reasonExample="예: 정기 점검 자료"
        onConfirm={onConfirm}
        onCancel={vi.fn()}
      />,
    );
    const reason = screen.getByRole<HTMLTextAreaElement>('textbox', { name: /^사유\s*\(필수\)$/ });
    expect(document.activeElement).toBe(reason);

    fireEvent.change(reason, { target: { value: '   ' } });
    screen.getByRole('button', { name: '내려받기' }).focus();
    fireEvent.submit(reason.closest('form')!);

    expect(onConfirm).not.toHaveBeenCalled();
    expect(reason.getAttribute('aria-invalid')).toBe('true');
    expect(screen.getByText(/사유를 입력해 주세요/)).toBeDefined();
    expect(document.activeElement).toBe(reason);
    expect(reason.value).toBe('   ');

    fireEvent.change(reason, { target: { value: ' 분기 점검 ' } });
    fireEvent.submit(reason.closest('form')!);
    expect(onConfirm).toHaveBeenCalledWith('분기 점검');
  });

  it('ReauthPrompt: 기다리는 중과 실패를 글로 알리고, 성공하면 이어 간다', async () => {
    let attempt = 0;
    const onReauth = vi.fn(() =>
      (attempt += 1) === 1 ? Promise.reject(new Error('cancelled')) : Promise.resolve(),
    );
    const onSuccess = vi.fn();
    render(<ReauthPrompt open onReauth={onReauth} onSuccess={onSuccess} onCancel={vi.fn()} />);
    const action = screen.getByRole('button', { name: '패스키로 인증' });
    const dialog = within(screen.getByRole('dialog', { name: '본인 확인이 필요합니다' }));
    expect(document.activeElement).toBe(action);

    fireEvent.click(action);
    expect(dialog.getByRole('status').textContent).toBe('패스키 인증을 기다리는 중입니다.');
    expect((await dialog.findByRole('alert')).textContent).toContain('인증하지 못했습니다');
    expect(onSuccess).not.toHaveBeenCalled();

    await act(async () => {
      fireEvent.click(action);
      await Promise.resolve();
    });
    expect(onSuccess).toHaveBeenCalledOnce();
  });
});

describe('탭과 상태 화면', () => {
  it('AdminTabs: headless 탭 동작 그대로다', () => {
    render(
      <AdminTabs
        label="계정"
        items={[
          { id: 'a', label: '기본 정보', panel: 'a panel' },
          { id: 'b', label: '패스키', panel: 'b panel' },
        ]}
      />,
    );
    const first = screen.getByRole('tab', { name: '기본 정보' });

    first.focus();
    fireEvent.keyDown(first, { key: 'ArrowRight' });

    expect(screen.getByRole('tab', { name: '패스키' }).getAttribute('aria-selected')).toBe('true');
    expect(screen.getByRole('tabpanel', { name: '패스키' }).textContent).toBe('b panel');
  });

  it('빈 상태는 다음 할 일을, 오류는 할 수 있는 일을, 로딩은 status로 알린다', () => {
    const onRetry = vi.fn();
    render(
      <>
        <EmptyState title="아직 공지가 없습니다" action={<Button>새 공지</Button>} />
        <ErrorState onRetry={onRetry} />
        <LoadingState />
      </>,
    );

    expect(screen.getByRole('button', { name: '새 공지' })).toBeDefined();
    expect(screen.getByText(/잠시 뒤 다시 시도해 주세요/).closest('[role="alert"]')).not.toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    expect(onRetry).toHaveBeenCalledOnce();
    expect(screen.getByText('불러오는 중').getAttribute('role')).toBe('status');
  });

  it('대화상자 안의 ErrorState에서 다시 시도해 버튼이 사라지면 초점이 대화상자로 가서 Esc로 닫힌다', () => {
    function Sample() {
      const [open, setOpen] = useState(true);
      const [failed, setFailed] = useState(true);
      return (
        <AdminDialog
          open={open}
          title="명단"
          onClose={() => {
            setOpen(false);
          }}
        >
          {failed ? (
            <ErrorState
              onRetry={() => {
                setFailed(false);
              }}
            />
          ) : (
            <p>불러온 내용</p>
          )}
        </AdminDialog>
      );
    }
    render(<Sample />);
    const retry = screen.getByRole('button', { name: '다시 시도' });
    retry.focus();
    fireEvent.click(retry);
    expect(screen.getByText('불러온 내용')).toBeDefined();
    expect(document.activeElement).toBe(screen.getByRole('dialog', { name: '명단' }));
    fireEvent.keyDown(document.activeElement ?? document.body, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('ErrorState는 오류 종류에 맞게 안내한다: 없음·권한 없음은 다시 시도를 두지 않고, 서버 오류는 추적 번호를 보인다', () => {
    const onRetry = vi.fn();
    const { rerender } = render(
      <ErrorState error={new ApiError('not-found', 404, {})} onRetry={onRetry} />,
    );
    expect(screen.getByText('찾을 수 없습니다')).toBeDefined();
    expect(screen.getByText(/휴지통으로 이동되었을 수 있습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();

    rerender(<ErrorState error={new ApiError('forbidden', 403, {})} onRetry={onRetry} />);
    expect(screen.getByText('열람 권한이 없습니다')).toBeDefined();
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();

    rerender(<ErrorState error={new ApiError('network', 0, {})} onRetry={onRetry} />);
    expect(screen.getByText(/인터넷 연결을 확인한 뒤/)).toBeDefined();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeDefined();

    rerender(
      <ErrorState error={new ApiError('server', 500, { traceId: 'trace-7' })} onRetry={onRetry} />,
    );
    expect(screen.getByText(/trace-7/)).toBeDefined();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeDefined();
  });

  it('ErrorState에 돌아갈 화면을 주면 없는 글에서도 목록으로 가는 링크를 둔다', () => {
    render(
      <MemoryRouter>
        <ErrorState error={new ApiError('not-found', 404, {})} backTo="/board-posts" />
      </MemoryRouter>,
    );
    expect(screen.getByRole('link', { name: '목록으로 돌아가기' }).getAttribute('href')).toBe(
      '/board-posts',
    );
  });
});

describe('ThemeSelect', () => {
  it('고르면 바로 적용하고 브라우저에 저장하며 알린다', () => {
    render(<ThemeSelect />);
    const group = screen.getByRole('radiogroup', { name: '화면 모드' });
    expect(within(group).getByRole<HTMLInputElement>('radio', { name: '기기 설정' }).checked).toBe(
      true,
    );

    fireEvent.click(within(group).getByRole('radio', { name: '어둡게' }));

    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(localStorage.getItem('kasl-admin-theme')).toBe('dark');

    fireEvent.click(within(group).getByRole('radio', { name: '기기 설정' }));
    expect(document.documentElement.hasAttribute('data-theme')).toBe(false);
    expect(localStorage.getItem('kasl-admin-theme')).toBeNull();
  });

  it('"선명하게"를 켜면 data-contrast를 붙이고 저장한다. 끄면 기기 설정을 따른다', () => {
    render(<ThemeSelect />);
    const sharper = screen.getByRole<HTMLInputElement>('checkbox', {
      name: '선명하게 (대비 높이기)',
    });
    expect(sharper.checked).toBe(false);

    fireEvent.click(sharper);

    expect(document.documentElement.getAttribute('data-contrast')).toBe('more');
    expect(localStorage.getItem('kasl-admin-contrast')).toBe('more');
    expect(live()).toBe('선명하게 보기를 활성화했습니다.');

    fireEvent.click(sharper);
    expect(document.documentElement.hasAttribute('data-contrast')).toBe(false);
    expect(localStorage.getItem('kasl-admin-contrast')).toBeNull();
  });
});

describe('ThemeMenu (머리글의 화면 모드 메뉴)', () => {
  it('메뉴 버튼 안의 라디오·체크 항목으로 고르고, 내 계정 화면의 선택과 같은 상태를 본다', () => {
    render(
      <>
        <ThemeMenu />
        <ThemeSelect />
      </>,
    );
    const button = screen.getByRole('button', { name: '화면 모드' });
    expect(button.getAttribute('aria-haspopup')).toBe('menu');

    fireEvent.click(button);
    const menu = screen.getByRole('menu');
    expect(
      within(menu).getByRole('menuitemradio', { name: '기기 설정' }).getAttribute('aria-checked'),
    ).toBe('true');
    fireEvent.click(within(menu).getByRole('menuitemradio', { name: '어둡게' }));

    expect(document.documentElement.getAttribute('data-theme')).toBe('dark');
    expect(localStorage.getItem('kasl-admin-theme')).toBe('dark');
    // 내 계정 화면의 선택도 함께 바뀐다
    expect(screen.getByRole<HTMLInputElement>('radio', { name: '어둡게' }).checked).toBe(true);

    fireEvent.click(button);
    const reopened = screen.getByRole('menu');
    expect(
      within(reopened).getByRole('menuitemradio', { name: '어둡게' }).getAttribute('aria-checked'),
    ).toBe('true');
    fireEvent.click(
      within(reopened).getByRole('menuitemcheckbox', { name: '선명하게 (대비 높이기)' }),
    );
    expect(document.documentElement.getAttribute('data-contrast')).toBe('more');
    expect(
      screen.getByRole<HTMLInputElement>('checkbox', { name: '선명하게 (대비 높이기)' }).checked,
    ).toBe(true);
  });
});
