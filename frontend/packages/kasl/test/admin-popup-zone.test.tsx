// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { koreanToday } from '../src/i18n/format.ts';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PopupZoneItemView } from '../src/api/types.ts';
import {
  BASE,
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
import { changeValue, optionsOf } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

/*
 * 팝업존 관리 화면 (`/popup-zone`): 목록(순서, 게시 상태), 만들기·편집(게시 기간은 한국 시간), 휴지통으로.
 */

const LIST = 'GET /api/admin/popup-zone-items';
const CREATE = 'POST /api/admin/popup-zone-items';
const ORDER = 'PUT /api/admin/popup-zone-items/order';
const ITEM = 'GET /api/admin/popup-zone-items/2';
const UPDATE = 'PUT /api/admin/popup-zone-items/2';
const REMOVE = 'DELETE /api/admin/popup-zone-items/2';
const LOCALES = 'GET /api/admin/content-locales';
const PLACEMENTS = 'GET /api/admin/popup-zone-items/placements';
const KO_EN = () => json(200, { locales: ['ko', 'en'], disabled: [] });

function item(overrides: Partial<PopupZoneItemView> = {}): PopupZoneItemView {
  return {
    id: 1,
    title: '봄 행사 안내',
    text: null,
    image: null,
    href: '/notices/24',
    newWindow: false,
    placement: 'CONTENT',
    placed: true,
    locale: 'ko',
    // 한국 시간 2026-11-20 09:00 ~ 2026-12-01 18:30
    startsAt: '2026-11-20T00:00:00Z',
    endsAt: '2026-12-01T09:30:00Z',
    state: 'ACTIVE',
    sortOrder: 0,
    version: 3,
    ...overrides,
  };
}
const SCHEDULED = item({
  id: 2,
  title: '가을 음악회 예고',
  text: '일정을 곧 알려 드립니다.',
  href: null,
  startsAt: '2026-12-10T00:00:00Z',
  endsAt: null,
  state: 'SCHEDULED',
  sortOrder: 1,
  version: 0,
});
const ENDED = item({ id: 3, title: '지난 휴관 안내', state: 'ENDED', sortOrder: 2, locale: 'en' });

/** 팝업존 메뉴의 권한을 가진 최고관리자가 아닌 관리자 */
const editor = (actions: ('VIEW' | 'CREATE' | 'UPDATE' | 'DELETE')[]) =>
  me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions: actions.map((action) => `popup-zone:${action}` as const),
    menus: [
      {
        key: 'popup-zone',
        label: '팝업존',
        group: 'CONTENT',
        zone: 'CORE',
        order: 10,
        personalData: false,
        actions,
      },
    ],
  });
const ALL = editor(['VIEW', 'CREATE', 'UPDATE', 'DELETE']);

const row = (title: string) => {
  const element = screen.getByText(title, { selector: 'strong' }).closest('li');
  if (element === null) throw new Error(`${title} 줄이 없습니다`);
  return within(element);
};
// (?)·근거 버튼의 이름도 칸 이름으로 시작하므로 버튼은 고르지 않는다
const field = (name: string | RegExp) =>
  screen.getByLabelText(name, { selector: 'input, textarea, select, [role="combobox"]' });
const type = (name: string | RegExp, value: string) => {
  changeValue(field(name), value);
};
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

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
});

/** 이미지 자리 규칙의 응답 */
const SLOTS = 'GET /api/admin/image-slots';
const slots = () => ({
  available: true,
  limits: {
    maxBytes: 25_000_000,
    jpegPixels: 60_000_000,
    progressiveJpegPixels: 20_000_000,
    pngPixels: 40_000_000,
  },
  slots: [
    {
      name: 'hero',
      displayWidth: 800,
      storeWidth: 1600,
      storeHeight: null,
      maxHeight: null,
      rule: 'ASPECT',
      aspect: '16:9',
      aspectMin: null,
      aspectMax: null,
      format: 'jpeg',
      variants: [800, 1600],
      recommendedWidth: 1600,
    },
  ],
  changedSlots: [],
});

describe('목록', () => {
  it('공지를 순서대로 보이고 게시 상태·기간(한국 시간)·위치·언어를 글자로 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, [item(), SCHEDULED, ENDED]),
      [LOCALES]: KO_EN,
    });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');

    const titles = [...document.querySelectorAll('main li strong')].map((el) => el.textContent);
    expect(titles).toEqual(['봄 행사 안내', '가을 음악회 예고', '지난 휴관 안내']);
    expect(row('봄 행사 안내').getByText('게시 중')).toBeDefined();
    expect(row('가을 음악회 예고').getByText('게시 예정')).toBeDefined();
    expect(row('지난 휴관 안내').getByText('게시 종료')).toBeDefined();
    // 기간은 한국 시간으로 적는다 (UTC 00:00 → 오전 9:00)
    expect(
      row('봄 행사 안내').getByText(/^2026\. 11\. 20\. \S+ 9:00부터 2026\. 12\. 1\. \S+ 6:30까지$/),
    ).toBeDefined();
    expect(
      row('가을 음악회 예고').getByText(/^2026\. 12\. 10\. \S+ 9:00부터 \(내릴 때까지\)$/),
    ).toBeDefined();
    expect(await row('지난 휴관 안내').findByText('위치: 본문 안 · 언어: 영어')).toBeDefined();
    // 메뉴의 코어 구역에 팝업존이 있다
    expect(
      screen
        .getByRole('navigation', { name: '관리자 메뉴' })
        .querySelector('a[href$="/popup-zone"]')?.textContent,
    ).toBe('팝업존');
  });

  it('사이트 화면에 없는 자리의 공지는 게시 중이라고 적지 않고 보이지 않는다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, [item({ placement: 'LEFT', placed: false }), SCHEDULED]),
    });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');

    expect(row('봄 행사 안내').getByText('이 위치는 사이트 화면에 없습니다')).toBeDefined();
    expect(row('봄 행사 안내').queryByText('게시 중')).toBeNull();
    expect(row('가을 음악회 예고').getByText('게시 예정')).toBeDefined();
  });

  it('사이트 언어가 하나뿐이면 언어를 적지 않고 언어 필터도 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, [item(), SCHEDULED]),
      [LOCALES]: () => json(200, { locales: ['ko'], disabled: [] }),
    });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');
    await waitFor(() => {
      expect(backend.count(LOCALES)).toBe(1);
    });

    expect(row('봄 행사 안내').getByText('위치: 본문 안')).toBeDefined();
    expect(screen.queryByText(/언어/)).toBeNull();
    expect(screen.queryByRole('search')).toBeNull();
  });

  it('언어 필터를 적용하면 그 언어의 공지만 보이고 순서는 바꿀 수 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, [item(), SCHEDULED, ENDED]),
      [LOCALES]: KO_EN,
    });
    mountApp(backend.client, '/popup-zone?locale=en');
    await heading('팝업존');

    expect(await screen.findByText(/순서를 변경할 수 없습니다/)).toBeDefined();
    const titles = [...document.querySelectorAll('main li strong')].map((el) => el.textContent);
    expect(titles).toEqual(['지난 휴관 안내']);
    expect(screen.queryByRole('button', { name: /위로/ })).toBeNull();
    expect(document.querySelector('main li strong')?.getAttribute('lang')).toBe('en');
  });

  it('언어 목록이 늦게 와도 언어 필터 폼이 목록을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const locales = heldRoute(KO_EN);
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, [item(), SCHEDULED, ENDED]),
      [LOCALES]: locales.route,
    });
    mountApp(backend.client, '/popup-zone');
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('link', { name: '봄 행사 안내 편집', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('link', { name: '봄 행사 안내 편집' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      locales.release();
      await Promise.resolve();
    });
    await heading('팝업존');
    expect(screen.getByRole('link', { name: '봄 행사 안내 편집' })).toBeDefined();
    expect(screen.getByRole('search')).toBeDefined();
    expect(row('봄 행사 안내').getByText(/언어: /)).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('순서를 옮기면 바로 저장한다(모든 공지의 id를 새 순서로 보낸다)', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, [item(), SCHEDULED, ENDED]),
      [ORDER]: () => json(200, [SCHEDULED, item(), ENDED]),
    });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');

    fireEvent.click(screen.getByRole('button', { name: '가을 음악회 예고 위로' }));

    await waitFor(() => {
      expect(backend.bodyOf(ORDER)).toEqual({ ids: [2, 1, 3] });
    });
  });

  it('권한에 따라 동작을 가린다: 조회만 있으면 새 공지·순서 바꾸기·휴지통으로가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, editor(['VIEW'])),
      [LIST]: () => json(200, [item(), SCHEDULED]),
    });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');

    expect(screen.queryByRole('link', { name: '새 공지' })).toBeNull();
    expect(screen.queryByRole('button', { name: /위로$/ })).toBeNull();
    expect(screen.queryByRole('button', { name: /휴지통으로/ })).toBeNull();
    // 편집 화면으로 가는 링크는 있다(내용을 볼 수 있다)
    expect(screen.getByRole('link', { name: '봄 행사 안내 편집' })).toBeDefined();
  });

  it('메뉴의 조회 권한이 없으면 화면 대신 접근 권한 없음이 나오고 메뉴에도 없다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me({ superAdmin: false })) });
    mountApp(backend.client, '/popup-zone');

    await heading(/권한/);
    expect(backend.count(LIST)).toBe(0);
    expect(document.querySelector('a[href$="/popup-zone"]')).toBeNull();
  });

  it('공지가 없으면 빈 목록 안내를 보인다', async () => {
    const backend = createBackend({ [ME]: () => json(200, ALL), [LIST]: () => json(200, []) });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');

    expect(screen.getByText('아직 공지가 없습니다.')).toBeDefined();
    expect(screen.getAllByRole('link', { name: '새 공지' }).length).toBeGreaterThan(0);
  });

  it('휴지통으로: 확인한 뒤 옮기고 알린다', async () => {
    let items = [item(), SCHEDULED];
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, items),
      [REMOVE]: () => {
        items = [item()];
        return empty();
      },
    });
    mountApp(backend.client, '/popup-zone');
    await heading('팝업존');

    fireEvent.click(screen.getByRole('button', { name: '가을 음악회 예고 휴지통으로' }));
    const dialog = within(await screen.findByRole('alertdialog'));
    fireEvent.click(dialog.getByRole('button', { name: '휴지통으로 이동' }));

    expect(
      (await notice()).getByText('"가을 음악회 예고" 공지를 휴지통으로 이동했습니다.'),
    ).toBeDefined();
    expect(backend.count(REMOVE)).toBe(1);
    expect(screen.queryByText('가을 음악회 예고', { selector: 'strong' })).toBeNull();
  });
});

describe('만들기', () => {
  const open = async (viewer = ALL, placements = ['TOP', 'LEFT', 'CONTENT']) => {
    const backend = createBackend({
      [ME]: () => json(200, viewer),
      [LIST]: () => json(200, []),
      [PLACEMENTS]: () => json(200, placements),
      [CREATE]: () => json(201, item({ id: 9 })),
    });
    mountApp(backend.client, '/popup-zone/new');
    await heading('새 공지');
    return backend;
  };

  it('게시 기간을 한국 시간으로 읽어 UTC 시각으로 보낸다', async () => {
    const backend = await open();
    type(/^제목/, ' 겨울 강좌 안내 ');
    type(/^내용/, '접수를 시작합니다.');
    fireEvent.click(screen.getByRole('radio', { name: '링크 있음' }));
    type(/^링크 주소/, '/notices/30');
    fireEvent.click(field('새 창으로 열기'));
    type(/^위치/, 'TOP');
    type(/^시작 날짜/, '2026-12-01');
    type(/^시작 시각/, '09:00');
    fireEvent.click(screen.getByRole('radio', { name: '종료 일시 지정' }));
    // 끝나는 시각은 그날 끝으로 채워 둔다
    expect(field(/^끝나는 시각/)).toHaveProperty('value', '23:59');
    type(/^끝나는 날짜/, '2026-12-31');
    type(/^끝나는 시각/, '18:00');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(backend.count(CREATE)).toBe(1);
    });
    expect(backend.bodyOf(CREATE)).toEqual({
      title: '겨울 강좌 안내',
      text: '접수를 시작합니다.',
      image: null,
      href: '/notices/30',
      newWindow: true,
      placement: 'TOP',
      // 한국 시간 09:00은 UTC 00:00이다
      startsAt: '2026-12-01T00:00:00.000Z',
      endsAt: '2026-12-31T09:00:00.000Z',
      locale: 'ko',
    });
    // 목록으로 돌아가 알린다
    expect((await notice()).getByText('"겨울 강좌 안내" 공지를 저장했습니다.')).toBeDefined();
    expect(window.location.pathname).toBe(`${BASE}/popup-zone`);
  });

  it('종료 일시를 지정하면 시작 날짜와 같은 날의 23:59로 채우고, 직접 고치기 전에는 시작 날짜를 따라간다', async () => {
    await open();
    type(/^시작 날짜/, '2099-12-01');
    fireEvent.click(screen.getByRole('radio', { name: '종료 일시 지정' }));
    expect(field(/^끝나는 날짜/)).toHaveProperty('value', '2099-12-01');
    expect(field(/^끝나는 시각/)).toHaveProperty('value', '23:59');

    type(/^시작 날짜/, '2099-12-05');
    expect(field(/^끝나는 날짜/)).toHaveProperty('value', '2099-12-05');
  });

  it('종료 날짜를 직접 고친 뒤에는 시작 날짜를 바꿔도 종료 날짜를 바꾸지 않는다', async () => {
    await open();
    type(/^시작 날짜/, '2099-12-01');
    fireEvent.click(screen.getByRole('radio', { name: '종료 일시 지정' }));
    type(/^끝나는 날짜/, '2099-12-20');

    type(/^시작 날짜/, '2099-12-05');
    expect(field(/^끝나는 날짜/)).toHaveProperty('value', '2099-12-20');
    // 끝을 없앴다가 다시 정해도 직접 고친 날짜를 지킨다
    fireEvent.click(screen.getByRole('radio', { name: '내릴 때까지 게시' }));
    fireEvent.click(screen.getByRole('radio', { name: '종료 일시 지정' }));
    expect(field(/^끝나는 날짜/)).toHaveProperty('value', '2099-12-20');
  });

  it('위치는 이 사이트 화면에 있는 자리만 보이고, 기본은 본문 안이다', async () => {
    await open();
    expect(optionsOf(field(/^위치/)).map((option) => option.textContent)).toEqual([
      '상단',
      '좌측',
      '본문 안',
    ]);
    expect(screen.getByText('어디에 표시될지 선택합니다.')).toBeDefined();
  });

  it('자리가 하나뿐이면 위치를 묻지 않고 그 자리로 저장한다', async () => {
    const backend = await open(ALL, ['TOP']);
    expect(screen.queryByLabelText(/^위치/)).toBeNull();
    type(/^제목/, '안내');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.bodyOf(CREATE)).toMatchObject({ placement: 'TOP' });
    });
  });

  it('"내릴 때까지 게시"와 "링크 없음"이 기본이고, 그대로 두면 endsAt·href 없이 보낸다', async () => {
    const backend = await open();
    expect(screen.getByRole<HTMLInputElement>('radio', { name: '내릴 때까지 게시' }).checked).toBe(
      true,
    );
    expect(
      screen.getByRole<HTMLInputElement>('radio', { name: '링크 없음(누를 수 없는 카드)' }).checked,
    ).toBe(true);
    expect(screen.queryByLabelText(/^링크 주소/)).toBeNull();
    expect(screen.queryByLabelText(/^끝나는 날짜/)).toBeNull();
    type(/^제목/, '상시 안내');
    type(/^시작 날짜/, '2026-12-01');
    type(/^시작 시각/, '00:30');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(backend.count(CREATE)).toBe(1);
    });
    expect(backend.bodyOf(CREATE)).toMatchObject({
      text: null,
      href: null,
      // 한국 시간 12월 1일 00:30은 UTC로 전날이다
      startsAt: '2026-11-30T15:30:00.000Z',
      endsAt: null,
    });
  });

  it('빈 폼: 칸 옆에 고칠 방법을 보이고 첫 오류 칸으로 초점을 옮기며 보내지 않는다', async () => {
    const backend = await open();
    // 시작은 오늘 0시로 채워 둔다
    expect(field(/^시작 날짜/)).toHaveProperty('value', koreanToday());
    expect(field(/^시작 시각/)).toHaveProperty('value', '00:00');
    type(/^시작 날짜/, '');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^제목( \(필수\))?$/));
    });
    expect(screen.getByText('제목을 입력해 주세요.')).toBeDefined();
    expect(screen.getByText('게시를 시작할 날짜를 입력해 주세요.')).toBeDefined();
    expect(backend.count(CREATE)).toBe(0);
  });

  it('링크 주소와 게시 기간의 앞뒤를 검사한다', async () => {
    const backend = await open();
    type(/^제목/, '안내');
    fireEvent.click(screen.getByRole('radio', { name: '링크 있음' }));
    type(/^링크 주소/, 'http://example.org');
    type(/^시작 날짜/, '2026-12-10');
    type(/^시작 시각/, '09:00');
    fireEvent.click(screen.getByRole('radio', { name: '종료 일시 지정' }));
    type(/^끝나는 날짜/, '2026-12-01');
    type(/^끝나는 시각/, '09:00');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^링크 주소/));
    });
    expect(
      screen.getByText(
        '사이트 안의 주소(/로 시작)나 https:// 주소를 입력해 주세요. 주소에는 공백을 입력할 수 없습니다.',
      ),
    ).toBeDefined();
    expect(
      screen.getByText('종료 일시는 시작 일시보다 뒤여야 합니다. 날짜와 시각을 확인해 주세요.'),
    ).toBeDefined();
    expect(backend.count(CREATE)).toBe(0);

    // 끝나는 날짜만 적으면 시각을 묻는다
    type(/^링크 주소/, 'https://example.org/notice');
    type(/^끝나는 날짜/, '2026-12-20');
    type(/^끝나는 시각/, '');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect(
      await screen.findByText(
        '끝나는 시각을 입력해 주세요. 끝을 정하지 않으려면 "내릴 때까지 게시"를 선택해 주세요.',
      ),
    ).toBeDefined();
  });

  it('서버가 돌려준 칸 오류는 그 칸 옆에 보인다', async () => {
    const backend = await open();
    backend.routes[CREATE] = () =>
      problem(400, 'validation', {
        errors: [{ field: 'href', message: '주소를 확인해 주세요.' }],
      });
    type(/^제목/, '안내');
    fireEvent.click(screen.getByRole('radio', { name: '링크 있음' }));
    type(/^링크 주소/, '/a"b');
    type(/^시작 날짜/, '2026-12-10');
    type(/^시작 시각/, '09:00');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByText('주소를 확인해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^링크 주소/));
    });
  });

  it('이미 삭제된 공지면 다시 시도 대신 찾을 수 없다고 알리고 목록으로 가는 링크를 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [PLACEMENTS]: () => json(200, ['CONTENT']),
      [SLOTS]: () => json(200, slots()),
      [ITEM]: () => problem(404, 'not-found'),
    });
    mountApp(backend.client, '/popup-zone/2');
    expect(await screen.findByText(/찾을 수 없습니다/)).toBeDefined();
    expect(screen.getByRole('link', { name: '목록으로 돌아가기' }).getAttribute('href')).toMatch(
      /\/popup-zone$/,
    );
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();
  });

  it('만들 권한이 없으면 저장할 수 없다', async () => {
    const backend = await open(editor(['VIEW', 'UPDATE']));
    type(/^제목/, '안내');
    type(/^시작 날짜/, '2026-12-10');
    type(/^시작 시각/, '09:00');

    const save = screen.getByRole('button', { name: '저장' });
    fireEvent.click(save);

    expect(save.getAttribute('aria-disabled')).toBe('true');
    expect(backend.count(CREATE)).toBe(0);
  });
});

describe('이미지 자리의 늦은 응답', () => {
  /** 이미지 자리의 규칙을 붙잡은 동안 [저장]이 보이지 않고, 풀면 커진 이미지 칸과 함께 보인다 */
  async function holdsSaveUntilSlots(
    path: string,
    title: string,
    routes: Record<string, () => Response>,
  ) {
    const held = heldRoute(() => json(200, slots()));
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [PLACEMENTS]: () => json(200, ['CONTENT']),
      ...routes,
      [SLOTS]: held.route,
    });
    mountApp(backend.client, path);
    await waitFor(() => {
      expect(backend.count(SLOTS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '저장', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '저장' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      held.release();
      await Promise.resolve();
    });
    await heading(title);
    expect(screen.getByRole('button', { name: '저장' })).toBeDefined();
    expect(document.querySelector('[data-kasl-image-slot-field]')).not.toBeNull();
    expect(loadingShown()).toBe(false);
  }

  it('새 공지: 기다릴 주 조회가 없어도 이미지 칸이 커져 [저장]을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    await holdsSaveUntilSlots('/popup-zone/new', '새 공지', { [LIST]: () => json(200, []) });
  });

  it('편집: 공지가 온 뒤에도 이미지 자리를 기다렸다가 한 번에 보인다', async () => {
    await holdsSaveUntilSlots('/popup-zone/2', '팝업존 공지 편집', {
      [LIST]: () => json(200, []),
      [ITEM]: () => json(200, SCHEDULED),
    });
  });
});

describe('편집', () => {
  const openSaved = async (saved: ReturnType<typeof item>) => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, []),
      [ITEM]: () => json(200, saved),
      [PLACEMENTS]: () => json(200, ['TOP', 'CONTENT']),
    });
    mountApp(backend.client, '/popup-zone/2');
    await heading('팝업존 공지 편집');
  };

  it('시작 날짜가 지난 공지에 종료 일시를 지정하면 오늘 날짜로 채운다', async () => {
    await openSaved(item({ id: 2, startsAt: '2020-01-01T00:00:00Z', endsAt: null }));
    fireEvent.click(screen.getByRole('radio', { name: '종료 일시 지정' }));
    expect(field(/^끝나는 날짜/)).toHaveProperty('value', koreanToday());
    expect(field(/^끝나는 시각/)).toHaveProperty('value', '23:59');
  });

  it('저장된 종료 날짜는 시작 날짜를 바꿔도 그대로 둔다', async () => {
    await openSaved(
      item({ id: 2, startsAt: '2099-12-01T00:00:00Z', endsAt: '2099-12-20T09:00:00Z' }),
    );
    type(/^시작 날짜/, '2099-12-05');
    expect(field(/^끝나는 날짜/)).toHaveProperty('value', '2099-12-20');
  });

  it('저장된 기간을 한국 시간으로 채우고, 읽은 version과 함께 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, []),
      [ITEM]: () => json(200, SCHEDULED),
      [PLACEMENTS]: () => json(200, ['TOP', 'CONTENT']),
      [UPDATE]: () => json(200, SCHEDULED),
    });
    mountApp(backend.client, '/popup-zone/2');
    await heading('팝업존 공지 편집');

    expect(field(/^제목( \(필수\))?$/)).toHaveProperty('value', '가을 음악회 예고');
    expect(field(/^시작 날짜/)).toHaveProperty('value', '2026-12-10');
    expect(field(/^시작 시각/)).toHaveProperty('value', '09:00');
    expect(screen.getByRole<HTMLInputElement>('radio', { name: '내릴 때까지 게시' }).checked).toBe(
      true,
    );
    expect(screen.queryByLabelText(/^끝나는 날짜/)).toBeNull();

    type(/^제목/, '가을 음악회 안내');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      title: '가을 음악회 안내',
      text: '일정을 곧 알려 드립니다.',
      startsAt: '2026-12-10T00:00:00.000Z',
      endsAt: null,
      version: 0,
    });
    // 언어는 만든 뒤에 바꾸지 않는다: 요청에 싣지 않는다
    expect(backend.bodyOf(UPDATE)).not.toHaveProperty('locale');
  });

  it('이미지 내용은 이미지 칸에서만 한 번 받고, 체크한 채 비우면 저장하지 않고 그 칸으로 초점을 옮긴다', async () => {
    const poster = item({
      id: 2,
      title: '봄 음악회',
      text: '무료로 관람합니다',
      image: {
        fileId: 'f1',
        alt: '봄 음악회 포스터',
        altState: 'DESCRIBED',
        focalPoint: null,
        longDescription: '4월 5일',
      },
      sortOrder: 1,
      version: 0,
    });
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, []),
      [ITEM]: () => json(200, poster),
      [PLACEMENTS]: () => json(200, ['TOP', 'CONTENT']),
      [UPDATE]: () => json(200, poster),
      [SLOTS]: () => json(200, slots()),
    });
    mountApp(backend.client, '/popup-zone/2');
    await heading('팝업존 공지 편집');
    expect(screen.getByText(/언어마다 항목을 따로 만듭니다/)).toBeDefined();
    expect(
      screen.getAllByRole<HTMLInputElement>('checkbox', { name: /글자/ }).map((box) => box.checked),
    ).toEqual([true]);
    type(/^이미지 내용을 글로 입력/, '');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^이미지 내용을 글로 입력/));
    });
    expect(screen.getByText(/^이미지 내용을 글로 입력해 주세요\./)).toBeDefined();
    expect(backend.count(UPDATE)).toBe(0);

    // 공지는 게시 기간이 되면 바로 보이므로 설명을 나중에 쓰는 "설명 요청"은 선택지에 없다
    expect(
      screen.getAllByRole('radio', { name: /^(대체 텍스트 입력|장식용 이미지|설명 요청)$/ }),
    ).toHaveLength(2);
    expect(screen.queryByRole('radio', { name: '설명 요청' })).toBeNull();

    // "내용"은 늘 카드의 짧은 글이다
    expect(field(/^내용/)).toHaveProperty('value', '무료로 관람합니다');
    type(/^이미지 내용을 글로 입력/, '4월 5일 오후 3시\n본당');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(UPDATE)).toBe(1);
    });
    expect(backend.bodyOf(UPDATE)).toMatchObject({
      text: '무료로 관람합니다',
      image: { fileId: 'f1', longDescription: '4월 5일 오후 3시\n본당' },
    });
    expect(backend.bodyOf(UPDATE)).not.toHaveProperty('imageHasText');
  });

  it('화면에서 없어진 자리의 공지는 위치를 다시 선택해야 저장한다', async () => {
    const left = item({ id: 2, title: '옛 자리 공지', placement: 'LEFT', placed: false });
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [LIST]: () => json(200, []),
      [ITEM]: () => json(200, left),
      [PLACEMENTS]: () => json(200, ['CONTENT']),
      [UPDATE]: () => json(200, left),
    });
    mountApp(backend.client, '/popup-zone/2');
    await heading('팝업존 공지 편집');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByText('어디에 표시될지 선택해 주세요.')).toBeDefined();
    expect(backend.count(UPDATE)).toBe(0);
    await waitFor(() => {
      expect(document.activeElement).toBe(field(/^위치/));
    });

    type(/^위치/, 'CONTENT');
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.bodyOf(UPDATE)).toMatchObject({ placement: 'CONTENT' });
    });
  });

  it('다른 사람이 먼저 고쳤으면(409) 덮어쓰지 않고 다시 불러오게 한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, ALL),
      [ITEM]: () => json(200, SCHEDULED),
      [PLACEMENTS]: () => json(200, ['TOP', 'CONTENT']),
      [UPDATE]: () => problem(409, 'conflict'),
    });
    mountApp(backend.client, '/popup-zone/2');
    await heading('팝업존 공지 편집');
    type(/^제목/, '내가 고친 제목');

    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    expect(await screen.findByRole('button', { name: '최신 내용 다시 불러오기' })).toBeDefined();
    expect(field(/^제목( \(필수\))?$/)).toHaveProperty('value', '내가 고친 제목');
  });
});
