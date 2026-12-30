// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ADMIN_MAIN_ID, resolveNav } from '../src/admin/index.ts';
import type { TrashedItem } from '../src/api/types.ts';
import {
  ME,
  createBackend,
  empty,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

const LIST = 'GET /api/admin/trash?page=1&size=20';
const NOTICES = 'GET /api/admin/trash?page=1&size=20&type=notice';
const TYPES = 'GET /api/admin/trash/types';
const RESTORE = 'POST /api/admin/trash/notice/11/restore';
const PURGE = 'DELETE /api/admin/trash/notice/11';
const LOCALES = 'GET /api/admin/content-locales';
const ENGLISH = 'GET /api/admin/trash?page=1&size=20&locale=en';
const JAPANESE = 'GET /api/admin/trash?page=1&size=20&locale=ja';

function item(overrides: Partial<TrashedItem> = {}): TrashedItem {
  return {
    type: 'notice',
    typeLabel: '공지',
    id: 11,
    title: '겨울 행사 안내',
    deletedAt: '2026-11-26T15:30:00Z',
    deletedBy: 3,
    deletedByName: null,
    purgeAt: '2026-12-26T15:30:00Z',
    purgeHeldAt: null,
    purgeCheck: 'FREE',
    locale: 'ko',
    publishable: true,
    ...overrides,
  };
}
const BANNER = item({
  type: 'banner',
  typeLabel: '배너',
  id: 4,
  title: '성탄 배너',
  deletedBy: 1,
});
const NO_ONE = item({ id: 12, title: '옛 공지', deletedBy: null });
const NAMED = item({ id: 13, title: '봄 공지', deletedBy: 7, deletedByName: '이글쓴' });
/** 서버의 종류 목록: 글이 없는 종류(행사)도 온다 */
const types = (notices = 1, banners = 1) => [
  { type: 'notice', typeLabel: '공지', count: notices },
  { type: 'banner', typeLabel: '배너', count: banners },
  { type: 'event', typeLabel: '행사', count: 0 },
];

const page = (items: TrashedItem[], totalPages = 1, current = 1) => ({
  items,
  page: current,
  size: 20,
  totalItems: totalPages > 1 ? 20 * (totalPages - 1) + items.length : items.length,
  totalPages,
});
/** 삭제 권한이 없는, 최고관리자가 아닌 관리자 */
const writer = () => me({ id: 5, superAdmin: false, superAdminFeatures: [] });
/** 상태 줄이 없는 동작의 실패를 보이는 오류 대화상자 */
const failure = async () =>
  within(await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' }));
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
const rowOf = (title: string) => {
  const row = screen.getByRole('rowheader', { name: title }).closest('tr');
  if (row === null) throw new Error(`${title} 행이 없습니다`);
  return within(row);
};
const cells = (title: string) =>
  rowOf(title)
    .getAllByRole('cell')
    .map((cell) => cell.textContent);
/** 행의 동작 메뉴에서 고른다 */
const choose = (title: string, action: string) => {
  fireEvent.click(screen.getByRole('button', { name: `${title} 관리` }));
  fireEvent.click(screen.getByRole('menuitem', { name: action }));
};

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('메뉴', () => {
  it('휴지통은 콘텐츠 묶음의 끝에 로그인한 누구에게나 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, writer()),
      [LIST]: () => json(200, page([])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    const nav = within(screen.getByRole('navigation', { name: '관리자 메뉴' }));
    expect(nav.getAllByRole('link', { hidden: true }).map((link) => link.textContent)).toEqual([
      '대시보드',
      '공지 관리',
      '휴지통',
      '내부 관리계획',
    ]);
    expect(nav.getByRole('link', { name: '휴지통' }).getAttribute('aria-current')).toBe('page');
  });

  it('키 없는 코어 항목은 같은 묶음의 서버 메뉴 뒤에, 묶음 없는 사이트 항목은 "사이트 기능" 묶음에 둔다', () => {
    const resolved = resolveNav(
      me({
        menus: [
          {
            key: 'popupzone',
            label: '팝업존',
            group: 'SETTINGS',
            zone: 'CORE',
            order: 10,
            personalData: false,
            actions: ['VIEW'],
          },
        ],
      }),
      [
        { to: '/help', label: '도움말' },
        { to: '/popupzone', label: 'Popup', menu: 'popupzone' },
      ],
      [{ to: '/trash', label: '휴지통', group: 'content' }],
    );

    expect(resolved.map((entry) => `${entry.group ?? ''} ${entry.to}`)).toEqual([
      'settings /popupzone',
      'content /trash',
      'site /help',
    ]);
  });
});

describe('목록', () => {
  it('제목·종류·삭제한 사람·삭제 시각·영구 삭제 예정일을 한국 시간으로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([item(), BANNER, NO_ONE, NAMED])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    const table = screen.getByRole('table', { name: /휴지통의 글/ });
    expect(
      within(table)
        .getAllByRole('columnheader')
        .map((header) => header.textContent),
    ).toEqual(['제목', '종류', '삭제한 사람', '삭제 시각', '영구 삭제 예정일', '관리']);
    // 서버가 이름을 주면 이름으로, 이름이 없는 관리자(없어진 계정)는 id로, 나는 "(나)"로 보인다
    expect(cells('겨울 행사 안내').slice(0, 2)).toEqual(['종류공지', '삭제한 사람관리자 #3']);
    expect(cells('봄 공지')[1]).toBe('삭제한 사람이글쓴');
    expect(cells('성탄 배너')[1]).toBe('삭제한 사람김관리 (나)');
    expect(cells('옛 공지')[1]).toBe('삭제한 사람알 수 없음');
    // 2026-11-26T15:30Z = 11월 27일 00:30 KST
    expect(cells('겨울 행사 안내')[2]).toMatch(/2026\. 11\. 27\..*12:30$/);
    expect(cells('겨울 행사 안내')[3]).toMatch(/2026\. 12\. 27\.$/);
    expect(within(table).getByText(/모두 4건/)).toBeDefined();
  });

  it('종류 목록이 늦게 와도 필터 폼이 생겨 행의 동작을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const held = heldRoute(() => json(200, types()));
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([item()])),
      [TYPES]: held.route,
    });
    mountApp(backend.client, '/trash');
    await waitFor(() => {
      expect(backend.count(TYPES)).toBe(1);
    });
    // 목록은 왔지만 종류를 기다리는 동안은 불러오는 중만 보인다(기한 4초보다 짧게 본다)
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('table', { name: /휴지통의 글/, hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('table', { name: /휴지통의 글/ })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    await heading('휴지통');
    // 표가 보일 때 위의 필터 폼은 이미 그려져 있다
    expect(screen.getByRole('table', { name: /휴지통의 글/ })).toBeDefined();
    expect(screen.getByRole('search')).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('휴지통이 비었으면 빈 상태를 보인다(종류가 있어도 거를 것이 없으면 필터를 그리지 않는다)', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => json(200, types(0, 0)),
      [LIST]: () => json(200, page([])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    expect(screen.getByText('휴지통이 비어 있습니다')).toBeDefined();
    expect(screen.getByText(/보관 기간 동안 복구할 수 있습니다/)).toBeDefined();
    expect(screen.queryByRole('table')).toBeNull();
    expect(screen.queryByRole('search')).toBeNull();
  });

  it('목록을 불러오지 못하면 오류와 다시 시도를 보인다', async () => {
    let fail = true;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => (fail ? problem(403, 'forbidden') : json(200, page([item()]))),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    expect(screen.getByText('내용을 불러오지 못했습니다')).toBeDefined();
    fail = false;
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));

    expect(await screen.findByRole('rowheader', { name: '겨울 행사 안내' })).toBeDefined();
  });
});

describe('언어', () => {
  it('사이트 언어가 하나뿐이면 언어 열과 언어 필터가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => json(200, types()),
      [LIST]: () => json(200, page([item()])),
      [LOCALES]: () => json(200, { locales: ['ko'], disabled: [] }),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    await waitFor(() => {
      expect(backend.count(LOCALES)).toBe(1);
    });

    expect(screen.queryByRole('columnheader', { name: '언어' })).toBeNull();
    expect(screen.queryByRole('combobox', { name: '언어' })).toBeNull();
  });

  it('사이트 언어가 둘 이상이면 언어를 글자로 보이고, 언어를 골라 [적용]하면 그 언어만 다시 불러온다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => json(200, types()),
      [LIST]: () => json(200, page([item(), item({ id: 14, title: 'Winter', locale: 'en' })])),
      [ENGLISH]: () => json(200, page([item({ id: 14, title: 'Winter', locale: 'en' })])),
      [LOCALES]: () => json(200, { locales: ['ko', 'en'], disabled: [] }),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    expect(await screen.findByRole('columnheader', { name: '언어' })).toBeDefined();
    expect(cells('Winter')).toContain('언어영어');
    expect(screen.getByText('Winter').getAttribute('lang')).toBe('en');
    const filter = within(screen.getByRole('search'));
    const select = filter.getByRole('combobox', { name: '언어' });
    expect(optionsOf(select).map((option) => option.textContent)).toEqual([
      '모든 언어',
      '한국어',
      '영어',
    ]);
    chooseOption(select, 'en');
    fireEvent.click(filter.getByRole('button', { name: '적용' }));

    await waitFor(() => {
      expect(screen.queryByRole('rowheader', { name: '겨울 행사 안내' })).toBeNull();
    });
    expect(window.location.search).toBe('?locale=en');
  });

  it('꺼진 언어의 글이 있으면 한국어만 쓰는 사이트에도 언어 필터가 보이고 꺼진 언어를 고를 수 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => json(200, types()),
      [LIST]: () => json(200, page([item(), item({ id: 15, title: '日本語', locale: 'ja' })])),
      [JAPANESE]: () => json(200, page([item({ id: 15, title: '日本語', locale: 'ja' })])),
      [LOCALES]: () => json(200, { locales: ['ko'], disabled: ['ja'] }),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    const select = await screen.findByRole('combobox', { name: '언어' });
    expect(optionsOf(select).map((option) => option.textContent)).toEqual([
      '모든 언어',
      '한국어',
      '일본어(사용하지 않는 언어)',
    ]);
    expect(cells('日本語')).toContain('언어일본어(사용하지 않는 언어)');
    expect(screen.getByText(/사이트 언어 목록에서 제외된 언어/)).toBeDefined();
  });
});

describe('종류 필터', () => {
  it('서버의 종류 목록(글이 없는 종류 포함)에서 고르고 [적용]을 눌러야 그 종류만 다시 불러온다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => json(200, types()),
      [LIST]: () => json(200, page([item(), BANNER])),
      [NOTICES]: () => json(200, page([item()])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    const filter = within(await screen.findByRole('search'));
    const select = filter.getByRole('combobox', { name: '종류' });
    expect(optionsOf(select).map((option) => option.textContent)).toEqual([
      '전체',
      '공지 (1건)',
      '배너 (1건)',
      '행사 (0건)',
    ]);
    chooseOption(select, 'notice');
    // 고르는 것만으로는 바뀌지 않는다 (KWCAG 7.2.1)
    expect(backend.count(NOTICES)).toBe(0);
    fireEvent.click(filter.getByRole('button', { name: '적용' }));

    await waitFor(() => {
      expect(screen.queryByRole('rowheader', { name: '성탄 배너' })).toBeNull();
    });
    expect(backend.count(NOTICES)).toBe(1);
    expect(window.location.search).toBe('?type=notice');
    // 걸러 본 뒤에도 모든 종류를 고를 수 있다
    expect(optionsOf(select).map((option) => option.getAttribute('data-value'))).toEqual([
      '',
      'notice',
      'banner',
      'event',
    ]);
  });

  it('종류 목록을 받지 못해도 휴지통은 쓸 수 있다(필터만 빠진다)', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => problem(500, 'server-error'),
      [LIST]: () => json(200, page([item()])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');

    expect(screen.getByRole('rowheader', { name: '겨울 행사 안내' })).toBeDefined();
    expect(screen.queryByRole('search')).toBeNull();
  });

  it('고른 종류의 글이 없으면 전체로 돌아가는 길을 준다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [TYPES]: () => json(200, types(0, 1)),
      [LIST]: () => json(200, page([BANNER])),
      [NOTICES]: () => json(200, page([])),
    });

    mountApp(backend.client, '/trash?type=notice');
    await heading('휴지통');

    expect(await screen.findByText('휴지통에 "공지" 종류의 글이 없습니다')).toBeDefined();
    fireEvent.click(screen.getByRole('link', { name: '전체 종류 보기' }));

    expect(await screen.findByRole('rowheader', { name: '성탄 배너' })).toBeDefined();
    expect(window.location.search).toBe('');
  });

  it('쪽을 옮겨도 고른 종류를 지킨다', async () => {
    const SECOND = 'GET /api/admin/trash?page=2&size=20&type=notice';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [NOTICES]: () => json(200, page([item()], 2)),
      [SECOND]: () => json(200, page([NO_ONE], 2, 2)),
    });

    mountApp(backend.client, '/trash?type=notice');
    await heading('휴지통');
    fireEvent.click(screen.getByRole('button', { name: '2페이지' }));

    expect(await screen.findByRole('rowheader', { name: '옛 공지' })).toBeDefined();
    expect(backend.count(SECOND)).toBe(1);
    expect(window.location.search).toBe('?type=notice&page=2');
  });
});

describe('복구', () => {
  it('공개 상태가 있는 글은 복구해도 공개되지 않으므로 묻지 않고 복구하고, 초점을 목록 제목으로 옮긴다', async () => {
    let items = [item(), BANNER];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [RESTORE]: () => {
        items = [BANNER];
        return empty();
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '복구');

    expect(screen.queryByRole('alertdialog')).toBeNull();

    expect(
      (await notice()).getByText('"겨울 행사 안내"를 복구했습니다. 아직 공개되지 않은 상태입니다.'),
    ).toBeDefined();
    expect(backend.count(RESTORE)).toBe(1);
    expect(screen.queryByRole('rowheader', { name: '겨울 행사 안내' })).toBeNull();
    expect(screen.getByRole('rowheader', { name: '성탄 배너' })).toBeDefined();
    // 누른 버튼이 있던 행이 사라졌다
    await waitFor(() => {
      expect(document.activeElement?.tagName).toBe('CAPTION');
    });
  });

  it('공개 상태가 없는 종류는 복구하면 방문자에게 다시 보인다고 알린다', async () => {
    const popup = item({ title: '봄 행사 팝업', publishable: false });
    let items = [popup];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [RESTORE]: () => {
        items = [];
        return empty();
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('봄 행사 팝업', '복구');

    const dialog = within(screen.getByRole('alertdialog', { name: '복구' }));
    expect(dialog.getByText(/복구하면 삭제하기 전처럼 방문자에게 다시 표시됩니다\./)).toBeDefined();
    expect(dialog.queryByText(/다시 공개되지 않습니다/)).toBeNull();
    fireEvent.click(dialog.getByRole('button', { name: '복구' }));

    expect(
      (await notice()).getByText(
        '"봄 행사 팝업"을 복구했습니다. 방문자에게 다시 표시될 수 있습니다.',
      ),
    ).toBeDefined();
  });

  it('취소하면 아무것도 보내지 않고 초점이 그 행의 동작 버튼으로 돌아간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([item({ publishable: false })])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '복구');
    fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: '취소' }));

    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(backend.count(RESTORE)).toBe(0);
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: '겨울 행사 안내 관리' }),
    );
  });

  it('고유값이 겹쳐 복구할 수 없으면(409) 서버의 글을 보이고 목록은 그대로 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([item()])),
      [RESTORE]: () =>
        problem(409, 'conflict', {
          detail:
            '글 주소처럼 겹치면 안 되는 값을 다른 글이 이미 사용하고 있어 복구할 수 없습니다.',
        }),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '복구');

    expect(
      (await failure()).getByText(
        '글 주소처럼 겹치면 안 되는 값을 다른 글이 이미 사용하고 있어 복구할 수 없습니다.',
      ),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '닫기' }));
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(screen.getByRole('rowheader', { name: '겨울 행사 안내' })).toBeDefined();
    expect(backend.count(LIST)).toBe(1);
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: '겨울 행사 안내 관리' }),
    );
  });

  it('같은 주소 이름의 글이 생겼으면(409 slug-conflict) 새 주소 이름을 받아 다시 복구한다', async () => {
    let items = [item()];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [RESTORE]: (body) => {
        const slug = (body as { slug?: string } | undefined)?.slug;
        if (slug === undefined) return problem(409, 'slug-conflict', { slug: 'winter' });
        if (slug === 'winter-2') return problem(409, 'slug-conflict', { slug: 'winter-2' });
        if (slug === 'bad-server') {
          return problem(400, 'validation', {
            errors: [{ field: 'slug', message: '서버가 거부한 글 주소입니다.' }],
          });
        }
        items = [];
        return empty();
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '복구');

    const dialog = within(await screen.findByRole('dialog', { name: '글 주소를 변경해 복구' }));
    expect(dialog.getByText(/사용하던 글 주소\(winter\)를 다른 글이 사용하고 있어/)).toBeDefined();
    const input = dialog.getByLabelText<HTMLInputElement>(/복구할 글 주소\(영문\)/);
    await waitFor(() => {
      expect(document.activeElement).toBe(input);
    });
    const submit = () => {
      fireEvent.click(dialog.getByRole('button', { name: '이 주소로 복구' }));
    };

    // 비었거나 형식이 틀리면 보내지 않고 칸 옆에 알린다
    submit();
    expect(dialog.getByText('복구할 글 주소를 입력해 주세요.')).toBeDefined();
    fireEvent.change(input, { target: { value: 'Winter 2' } });
    submit();
    expect(dialog.getByText(/^글 주소는 영문 소문자와 숫자, 그 사이의 하이픈/)).toBeDefined();
    expect(backend.count(RESTORE)).toBe(1);
    expect(input.getAttribute('aria-invalid')).toBe('true');

    // 새 이름도 겹치면 다시 받는다
    fireEvent.change(input, { target: { value: 'winter-2' } });
    submit();
    expect(await dialog.findByText(/winter-2도 다른 글이 사용하고 있습니다/)).toBeDefined();
    expect(backend.bodyOf(RESTORE)).toEqual({ slug: 'winter-2' });

    // 서버의 형식 오류는 서버의 글로 보인다
    fireEvent.change(input, { target: { value: 'bad-server' } });
    submit();
    expect(await dialog.findByText('서버가 거부한 글 주소입니다.')).toBeDefined();

    fireEvent.change(input, { target: { value: 'winter-3' } });
    submit();
    expect(
      (await notice()).getByText(
        '"겨울 행사 안내"를 글 주소 winter-3으로 복구했습니다. 아직 공개되지 않은 상태입니다.',
      ),
    ).toBeDefined();
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(await screen.findByText('휴지통이 비어 있습니다')).toBeDefined();
  });

  it('새 글 주소를 입력하다 닫으면 묻고, 입력하지 않았으면 바로 닫는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([item()])),
      [RESTORE]: () => problem(409, 'slug-conflict', { slug: 'winter' }),
    });
    mountApp(backend.client, '/trash');
    await heading('휴지통');
    await expectCloseGuarded({
      name: '글 주소를 변경해 복구',
      open: () => {
        choose('겨울 행사 안내', '복구');
      },
      field: (dialog) => dialog.getByLabelText(/복구할 글 주소\(영문\)/),
      value: 'winter-2',
    });
  });

  it('새 주소 이름 입력을 취소하면 글은 휴지통에 그대로 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([item()])),
      [RESTORE]: () => problem(409, 'slug-conflict', { slug: 'winter' }),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '복구');
    const dialog = within(await screen.findByRole('dialog', { name: '글 주소를 변경해 복구' }));
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));

    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(screen.getByRole('rowheader', { name: '겨울 행사 안내' })).toBeDefined();
    expect(backend.count(RESTORE)).toBe(1);
  });

  it('이미 휴지통에 없는 글이면(404) 알리고 목록을 다시 불러온다', async () => {
    let items = [item()];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [RESTORE]: () => {
        items = [];
        return problem(404, 'not-found');
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '복구');

    expect(
      (await failure()).getByText(/이미 복구되었거나 삭제되어 휴지통에 없습니다/),
    ).toBeDefined();
    expect(await screen.findByText('휴지통이 비어 있습니다')).toBeDefined();
    expect(backend.count(LIST)).toBe(2);
  });
});

describe('영구 삭제', () => {
  it('최고관리자가 아니면 영구 삭제가 보이지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, writer()),
      [LIST]: () => json(200, page([item()])),
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    fireEvent.click(screen.getByRole('button', { name: '겨울 행사 안내 관리' }));

    expect(screen.getAllByRole('menuitem').map((entry) => entry.textContent)).toEqual(['복구']);
  });

  it('최고관리자는 되돌릴 수 없다는 확인을 거쳐 영구 삭제한다', async () => {
    let items = [item()];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [PURGE]: () => {
        items = [];
        return empty();
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    fireEvent.click(screen.getByRole('button', { name: '겨울 행사 안내 관리' }));
    expect(screen.getAllByRole('menuitem').map((entry) => entry.textContent)).toEqual([
      '복구',
      '영구 삭제',
    ]);
    fireEvent.click(screen.getByRole('menuitem', { name: '영구 삭제' }));

    const dialog = within(screen.getByRole('alertdialog', { name: '영구 삭제' }));
    expect(dialog.getByText(/되돌릴 수 없습니다\./)).toBeDefined();
    expect(document.activeElement).toBe(dialog.getByRole('button', { name: '취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '영구 삭제' }));

    expect((await notice()).getByText('"겨울 행사 안내"를 영구 삭제했습니다.')).toBeDefined();
    expect(backend.count(PURGE)).toBe(1);
    expect(await screen.findByText('휴지통이 비어 있습니다')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement?.id).toBe(ADMIN_MAIN_ID);
    });
  });

  it('처리 중인 신고가 있어 남겨 둔 글이면(202) 그렇게 알리고, 그 행은 "삭제 보류 중 보존"으로 남아 동작이 없다', async () => {
    let items = [item()];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [PURGE]: () => {
        items = [item({ purgeHeldAt: '2026-12-01T00:00:00Z' })];
        return empty(202);
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    choose('겨울 행사 안내', '영구 삭제');
    fireEvent.click(
      within(screen.getByRole('alertdialog', { name: '영구 삭제' })).getByRole('button', {
        name: '영구 삭제',
      }),
    );

    expect(
      (await failure()).getByText(
        '"겨울 행사 안내" 또는 그 글에 달린 댓글에 처리 중인 신고가 있어 내용을 남겨 뒀습니다. 신고 처리가 끝나면 자동으로 영구 삭제됩니다.',
      ),
    ).toBeDefined();
    expect(rowOf('겨울 행사 안내').getByText('삭제 보류 중 보존')).toBeDefined();
    expect(screen.queryByRole('button', { name: '겨울 행사 안내 관리' })).toBeNull();
  });

  it('근거가 "기타"인 보류가 걸린 글은 경고와 함께 까닭을 받아 보낸다', async () => {
    let items = [item({ purgeCheck: 'REASON_REQUIRED' })];
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page(items)),
      [PURGE]: () => {
        items = [];
        return empty();
      },
    });

    mountApp(backend.client, '/trash');
    await heading('휴지통');
    expect(rowOf('겨울 행사 안내').getByText('보류 중(근거: 기타)')).toBeDefined();
    choose('겨울 행사 안내', '영구 삭제');

    const dialog = within(screen.getByRole('dialog', { name: '영구 삭제' }));
    expect(dialog.getByText(/근거가 "기타"인 보류가 걸려 있습니다/)).toBeDefined();
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '분쟁이 취하됨' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '영구 삭제' }));

    expect((await notice()).getByText('"겨울 행사 안내"를 영구 삭제했습니다.')).toBeDefined();
    expect(backend.bodyOf(PURGE)).toEqual({ reason: '분쟁이 취하됨' });
  });
});
