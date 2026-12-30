// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { notifyManager } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import { accountStates } from '../src/admin/index.ts';
import { createAiAdmin } from '../src/ai/admin/index.ts';
import { createCommentAdmin } from '../src/comment/admin/index.ts';
import { createMemberAdmin } from '../src/member/admin/index.ts';
import { createModerationAdmin } from '../src/moderation/admin/index.ts';
import {
  CATALOG,
  ME,
  REAUTH_OPTIONS,
  REAUTH_VERIFY,
  SYSTEM_ROLE,
  account,
  createBackend,
  empty,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
  publicKey,
  role,
  session,
  stubPasskey,
  refusedFirst,
  retryInDialog,
  actionFinished,
  asksBeforeUnload,
  leavingIsAsked,
} from './admin-fixtures.tsx';
import { changeValue, chooseOption, optionsOf } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

const LIST = 'GET /api/admin/accounts?page=1&size=20';
const SUPER_ADMINS = 'GET /api/admin/accounts/super-admins/active-count';
const ROLES = 'GET /api/admin/roles';
const MENUS = 'GET /api/admin/roles/menus';
const ONE = 'GET /api/admin/accounts/2';
const page = (items: unknown[], totalPages = 1) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages,
});
/** 상태 줄이 없는 동작의 실패를 보이는 오류 대화상자 */
const failure = async () =>
  within(await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' }));
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

/** 사유 입력 대화상자에 사유를 적고 확인한다 */
async function confirmWithReason(title: string, reason: string): Promise<void> {
  const dialog = within(await screen.findByRole('dialog', { name: title }));
  fireEvent.change(dialog.getByLabelText(/사유/), { target: { value: reason } });
  fireEvent.click(dialog.getByRole('button', { name: title }));
}

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  Reflect.deleteProperty(navigator, 'credentials');
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('accountStates', () => {
  const now = Date.parse('2026-11-27T03:00:00Z');

  it('초대 대기와 정지는 사용 기한이 지났으면 그것을 함께 보인다', () => {
    const past = { expiresOn: '2020-01-01' };

    expect(accountStates(account({ status: 'PENDING' }), now)).toEqual(['pending']);
    expect(accountStates(account({ status: 'PENDING', ...past }), now)).toEqual([
      'pending',
      'expired',
    ]);
    expect(accountStates(account({ status: 'DISABLED' }), now)).toEqual(['disabled']);
    expect(accountStates(account({ status: 'DISABLED', ...past }), now)).toEqual([
      'disabled',
      'expired',
    ]);
  });

  it('사용 중인 계정은 잠김과 사용 기간 만료를 함께 보일 수 있다', () => {
    const locked = '2026-11-27T03:20:00Z';

    expect(accountStates(account(), now)).toEqual(['active']);
    expect(accountStates(account({ lockedUntil: locked }), now)).toEqual(['locked']);
    expect(accountStates(account({ lockedUntil: '2026-11-27T02:00:00Z' }), now)).toEqual([
      'active',
    ]);
    expect(accountStates(account({ expiresOn: '2026-11-26', lockedUntil: locked }), now)).toEqual([
      'expired',
      'locked',
    ]);
  });

  it('사용 기간의 마지막 날은 한국 시간으로 그날까지 사용할 수 있다', () => {
    // 2026-11-27 12:00 KST
    expect(accountStates(account({ expiresOn: '2026-11-27' }), now)).toEqual(['active']);
    // 2026-11-28 00:30 KST
    expect(
      accountStates(account({ expiresOn: '2026-11-27' }), Date.parse('2026-11-27T15:30:00Z')),
    ).toEqual(['expired']);
  });
});

describe('메뉴와 접근', () => {
  it('최고관리자에게 계정 관리와 역할 메뉴를 서버가 준 이름으로 보인다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    const nav = within(screen.getByRole('navigation', { name: '관리자 메뉴' }));
    expect(nav.getAllByRole('link', { hidden: true }).map((link) => link.textContent)).toEqual([
      '대시보드',
      // 콘텐츠
      '공지 관리',
      '휴지통',
      // 개인정보: 서버의 전용 기능 목록에 키가 없는 최고관리자 화면은 같은 묶음의 전용 기능 뒤에 온다
      '개인정보 처리방침',
      '내부 관리계획',
      '법적 보류',
      // 보안·점검
      '계정 관리',
      '역할과 권한',
      '감사 로그',
      // 설정: 자주 쓰는 것이 먼저, 드물게 바꾸는 것이 뒤다
      '사이트 설정',
      '시스템 점검 예정 안내',
      '운영 주체의 법적 성격',
      '웹 접근성 인증마크',
      '버전 정보',
    ]);
  });

  it('최고관리자가 아니면 메뉴가 없고 주소로 들어와도 접근 권한 없음이다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false, superAdminFeatures: [] })),
    });

    mountApp(backend.client, '/accounts');

    expect(await heading('접근 권한이 없습니다')).toBeDefined();
    expect(screen.queryByRole('link', { name: '계정 관리' })).toBeNull();
    expect(backend.count(LIST)).toBe(0);
  });
});

describe('대시보드의 안내', () => {
  const UNASSIGNED = 'GET /api/admin/dashboard/unassigned-menus';

  it('최고관리자에게 역할에 배정되지 않은 메뉴를 알린다(재인증이 필요 없는 대시보드 API)', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ passkeyCount: 1, emailVerified: false })),
      [UNASSIGNED]: () =>
        json(200, [{ key: 'popupzone', label: '팝업존', group: 'CONTENT', personalData: false }]),
    });

    mountApp(backend.client, '/');
    await heading('대시보드');

    expect(
      await screen.findByText(
        /어느 역할에도 배정되지 않아 지금은 최고관리자만 사용할 수 있습니다: 팝업존/,
      ),
    ).toBeDefined();
    expect(screen.getByText(/패스키가 1개뿐입니다/)).toBeDefined();
    expect(screen.getByText(/이메일 주소를 아직 확인하지 않았습니다/)).toBeDefined();
    expect(backend.count(MENUS)).toBe(0);
  });

  it('없으면(빈 목록) 안내를 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [UNASSIGNED]: () => json(200, []),
    });

    mountApp(backend.client, '/');
    await heading('대시보드');
    await waitFor(() => {
      expect(backend.count(UNASSIGNED)).toBe(1);
    });

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByText(/역할에 배정되지 않은 메뉴/)).toBeNull();
  });
});

describe('계정 목록', () => {
  it('조회에 재인증이 필요하면 재인증 창을 띄우고, 인증하면 같은 조회를 다시 보낸다', async () => {
    stubPasskey();
    let reauthenticated = false;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () =>
        reauthenticated ? json(200, page([account()])) : problem(403, 'reauth-required'),
      [REAUTH_OPTIONS]: () => json(200, { publicKey }),
      [REAUTH_VERIFY]: () => {
        reauthenticated = true;
        return json(200, session());
      },
    });
    mountApp(backend.client, '/accounts');

    const reauth = within(await screen.findByRole('dialog', { name: '본인 확인이 필요합니다' }));
    fireEvent.click(reauth.getByRole('button', { name: '패스키로 인증' }));

    expect(await screen.findByRole('table', { name: /관리자 계정/ })).toBeDefined();
    expect(backend.count(LIST)).toBe(2);
  });

  it('재인증을 취소하면 이유와 다시 시도를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => problem(403, 'reauth-required'),
    });
    mountApp(backend.client, '/accounts');

    fireEvent.click(
      within(await screen.findByRole('dialog', { name: '본인 확인이 필요합니다' })).getByRole(
        'button',
        { name: '취소' },
      ),
    );

    expect(await screen.findByText(/본인 확인을 해야 볼 수 있습니다/)).toBeDefined();
    expect(backend.count(LIST)).toBe(1);
  });

  it('사용 중인 최고관리자가 1명이면 한 명을 더 두라고 권한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([account()])),
      [SUPER_ADMINS]: () => json(200, { count: 1 }),
    });
    mountApp(backend.client, '/accounts');
    expect(await screen.findByText(/최고관리자가 1명입니다\./)).toBeDefined();
  });

  it('최고관리자 수가 늦게 와도 경고가 검색 폼을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const superAdmins = heldRoute(() => json(200, { count: 1 }));
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([account()])),
      [SUPER_ADMINS]: superAdmins.route,
    });
    mountApp(backend.client, '/accounts');
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(1);
    });
    // 목록은 왔지만 경고(검색 폼 위)를 기다리는 동안은 불러오는 중만 보인다
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '검색', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '검색' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      superAdmins.release();
      await Promise.resolve();
    });
    await heading('계정 관리');
    expect(screen.getByRole('button', { name: '검색' })).toBeDefined();
    expect(screen.getByText(/최고관리자가 1명입니다\./)).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('사용 중인 최고관리자가 2명 이상이면 알리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([account()])),
      [SUPER_ADMINS]: () => json(200, { count: 2 }),
    });
    mountApp(backend.client, '/accounts');
    await screen.findByRole('table', { name: /관리자 계정/ });
    await waitFor(() => {
      expect(backend.count(SUPER_ADMINS)).toBe(1);
    });
    expect(screen.queryByText(/최고관리자가 1명입니다\./)).toBeNull();
  });

  it('상태, 역할, 패스키 수, 초대 메일 상태를 글자로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () =>
        json(
          200,
          page([
            account(),
            account({
              id: 3,
              username: 'events',
              displayName: '박행사',
              status: 'PENDING',
              passkeyCount: 0,
              lastLoginAt: null,
              linkMailStatus: 'FAILED',
            }),
            account({
              id: 4,
              username: 'former',
              displayName: '최퇴직',
              status: 'DISABLED',
              linkMailStatus: 'SENDING',
            }),
          ]),
        ),
    });

    mountApp(backend.client, '/accounts');

    const table = within(await screen.findByRole('table', { name: /관리자 계정/ }));
    const cells = (name: RegExp) =>
      within(table.getByRole('row', { name }))
        .getAllByRole('cell')
        .map((cell) => cell.textContent);
    expect(cells(/이글쓴/).slice(0, 5)).toEqual([
      '상태활성',
      '역할콘텐츠 담당자',
      // 칸에는 KST를 붙이지 않는다. 한국어 화면의 열 머리도 시간대를 밝히지 않는다
      expect.stringMatching(/^마지막 로그인2026\..*\d$/),
      '패스키2개',
      '초대 이메일보냄',
    ]);
    expect(cells(/박행사/)[0]).toBe('상태초대 대기');
    expect(cells(/박행사/)[2]).toBe('마지막 로그인없음');
    expect(cells(/박행사/)[4]).toBe('초대 이메일발송 실패다시 보내기');
    expect(cells(/최퇴직/)[0]).toBe('상태정지');
    expect(cells(/최퇴직/)[4]).toBe('초대 이메일보내는 중');
  });

  it('발송 실패한 초대는 사유를 받아 다시 보낸다', async () => {
    const pending = account({
      id: 3,
      displayName: '박행사',
      status: 'PENDING',
      linkMailStatus: 'FAILED',
    });
    const RESEND = 'POST /api/admin/accounts/3/invite/resend';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([pending])),
      [RESEND]: refusedFirst(() => json(200, { ...pending, linkMailStatus: 'SENDING' })),
    });
    mountApp(backend.client, '/accounts');

    fireEvent.click(await screen.findByRole('button', { name: '박행사 초대 이메일 다시 보내기' }));
    await confirmWithReason('초대 이메일 다시 보내기', '메일 주소 확인 후 재발송');
    await retryInDialog('초대 이메일 다시 보내기');

    expect(
      await (await notice()).findByText('박행사 계정에 초대 이메일을 다시 보냈습니다.'),
    ).toBeDefined();
    expect(backend.bodyOf(RESEND)).toEqual({ reason: '메일 주소 확인 후 재발송' });
    expect(backend.count(LIST)).toBe(2);
  });

  it('다시 보내는 중에는 [다시 보내기]를 쓸 수 없고 처리 중임을 알린다', async () => {
    const pending = account({
      id: 3,
      displayName: '박행사',
      status: 'PENDING',
      linkMailStatus: 'FAILED',
    });
    const RESEND = 'POST /api/admin/accounts/3/invite/resend';
    let answer: (response: Response) => void = () => undefined;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, page([pending])),
      // 테스트가 풀 때까지 답하지 않는다
      [RESEND]: () =>
        new Promise<Response>((resolve) => {
          answer = resolve;
        }),
    });
    mountApp(backend.client, '/accounts');
    const resend = () => screen.getByRole('button', { name: '박행사 초대 이메일 다시 보내기' });
    const working = () =>
      screen.getAllByRole('status').filter((status) => status.textContent === '처리하는 중입니다.');

    fireEvent.click(await screen.findByRole('button', { name: '박행사 초대 이메일 다시 보내기' }));
    await confirmWithReason('초대 이메일 다시 보내기', '메일 주소 확인 후 재발송');
    await waitFor(() => {
      expect(backend.count(RESEND)).toBe(1);
    });

    // 보내는 중: 대화상자가 열린 채 확인·취소를 쓸 수 없고 Esc로도 닫히지 않는다
    const dialog = screen.getByRole('dialog');
    for (const name of ['취소', '초대 이메일 다시 보내기']) {
      expect(within(dialog).getByRole('button', { name }).getAttribute('aria-disabled')).toBe(
        'true',
      );
    }
    fireEvent.click(within(dialog).getByRole('button', { name: '초대 이메일 다시 보내기' }));
    fireEvent.keyDown(dialog, { key: 'Escape' });
    expect(screen.getByRole('dialog')).toBe(dialog);
    expect(backend.count(RESEND)).toBe(1);

    answer(json(200, { ...pending, linkMailStatus: 'SENDING' }));
    expect(
      await (await notice()).findByText('박행사 계정에 초대 이메일을 다시 보냈습니다.'),
    ).toBeDefined();
    await waitFor(() => {
      expect(resend().getAttribute('aria-disabled')).toBeNull();
    });
    expect(working()).toHaveLength(0);
    expect(backend.count(RESEND)).toBe(1);
  });

  it('검색어와 쪽은 주소의 쿼리로 가고 서버에 그대로 보낸다', async () => {
    const SEARCH = 'GET /api/admin/accounts?page=1&size=20&q=%EA%B9%80';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LIST]: () => json(200, { ...page([account()], 3), totalItems: 45 }),
      [SEARCH]: () => json(200, page([])),
      'GET /api/admin/accounts?page=2&size=20': () =>
        json(200, { ...page([account()], 3), page: 2 }),
    });
    mountApp(backend.client, '/accounts');
    await screen.findByRole('table', { name: /관리자 계정/ });

    fireEvent.click(screen.getByRole('button', { name: '2페이지' }));
    await waitFor(() => {
      expect(window.location.search).toBe('?page=2');
    });
    fireEvent.change(screen.getByLabelText(/계정 검색/), { target: { value: ' 김 ' } });
    fireEvent.click(screen.getByRole('button', { name: '검색' }));

    expect(await screen.findByText(/"김"에 맞는 계정이 없습니다/)).toBeDefined();
    expect(backend.count(SEARCH)).toBe(1);
  });
});

describe('계정 만들기', () => {
  const CREATE = 'POST /api/admin/accounts';
  const fill = (label: RegExp, value: string) => {
    changeValue(screen.getByLabelText(label), value);
  };
  const fillAll = () => {
    fill(/^아이디/, 'newbie');
    fill(/^이름/, '새 직원');
    fill(/^이메일/, 'newbie@example.org');
    fill(/^역할/, '2');
  };
  const routes = {
    [ME]: () => json(200, me()),
    [ROLES]: () => json(200, [SYSTEM_ROLE, role()]),
  };

  it('역할을 고르면 그 역할의 설명과 메뉴별로 할 수 있는 일을 한 줄로 보인다', async () => {
    mountApp(
      createBackend({ ...routes, [MENUS]: () => json(200, CATALOG) }).client,
      '/accounts/new',
    );
    await screen.findByLabelText(/부여 사유/);
    expect(document.querySelector('[data-kasl-role-summary]')).toBeNull();
    fill(/^역할/, '2');
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-role-summary]')?.textContent).toBe(
        '콘텐츠를 쓰는 사람 이 역할로 할 수 있는 일: 공지 관리(조회·수정)',
      );
    });
    fill(/^역할/, '1');
    expect(document.querySelector('[data-kasl-role-summary]')?.textContent).toBe('모든 권한');
  });

  it('입력한 내용이 있으면 저장하지 않고 떠나기 전에 묻는다', async () => {
    mountApp(createBackend(routes).client, '/accounts/new');
    await heading('계정 만들기');
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByLabelText(/^이름/), { target: { value: '박새롬' } });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
  });

  it('"한 사람에게 한 계정만" 안내가 있다', async () => {
    mountApp(createBackend(routes).client, '/accounts/new');

    await heading('계정 만들기');

    expect(await screen.findByText(/한 사람에게 한 계정만 만듭니다/)).toBeDefined();
  });

  it('교육 일정에 정한 새 관리자의 첫 교육 시기와 기록하는 화면을 알리고, 불러오지 못해도 폼은 보인다', async () => {
    const backend = createBackend({
      ...routes,
      'GET /api/admin/reviews/training': () =>
        json(200, {
          schedule: { interval: 'YEARLY', firstTraining: 'WITHIN_7_DAYS', methods: ['ONLINE'] },
          duty: 'REQUIRED',
          people: [],
        }),
    });
    mountApp(backend.client, '/accounts/new');
    await heading('계정 만들기');
    expect(
      screen.getByText(/새 관리자는 계정을 만든 날부터 7일 안에 첫 교육을 받아야 합니다/),
    ).toBeDefined();
    expect(
      screen.getByRole('link', { name: '개인정보취급자 교육 화면 열기' }).getAttribute('href'),
    ).toMatch(/\/reviews\/training$/);
    unmountAll();

    mountApp(
      createBackend({ ...routes, 'GET /api/admin/reviews/training': () => json(500, {}) }).client,
      '/accounts/new',
    );
    await heading('계정 만들기');
    expect(screen.getByLabelText(/부여 사유/)).toBeDefined();
    expect(document.querySelector('[data-kasl-training-notice]')).toBeNull();
  });

  it('부여 사유가 없으면 보내지 않고 칸 옆에 알린다', async () => {
    const backend = createBackend(routes);
    mountApp(backend.client, '/accounts/new');
    await screen.findByLabelText(/부여 사유/);
    fillAll();

    fireEvent.click(screen.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }));

    expect(screen.getByText(/사유를 입력해 주세요/)).toBeDefined();
    expect(document.activeElement).toBe(screen.getByLabelText(/부여 사유/));
    expect(backend.count(CREATE)).toBe(0);
  });

  it('형식이 틀린 칸을 알리고 첫 오류 칸으로 초점을 옮긴다', async () => {
    const backend = createBackend(routes);
    mountApp(backend.client, '/accounts/new');
    await screen.findByLabelText(/부여 사유/);
    fill(/^아이디/, 'Bad Name');

    fireEvent.click(screen.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }));

    expect(
      screen.getByText(/영문 소문자, 숫자, 점\(\.\), 밑줄\(_\), 하이픈\(-\)으로 3~32자여야 합니다/),
    ).toBeDefined();
    expect(screen.getByText('역할을 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(screen.getByLabelText(/^아이디/));
  });

  it('만들면 상세 화면으로 가서 초대 메일을 보냈다고 알린다', async () => {
    const created = account({
      id: 9,
      username: 'newbie',
      displayName: '새 직원',
      status: 'PENDING',
      linkMailStatus: 'SENDING',
    });
    const backend = createBackend({
      ...routes,
      [CREATE]: () => json(201, created),
      'GET /api/admin/accounts/9': () => json(200, created),
    });
    mountApp(backend.client, '/accounts/new');
    await screen.findByLabelText(/부여 사유/);
    fillAll();
    // 사용 기한은 "제한 없음"이 골라져 있다. 기한을 정하면 날짜 칸이 나온다
    expect(screen.getByRole<HTMLInputElement>('radio', { name: '제한 없음' }).checked).toBe(true);
    fireEvent.click(screen.getByRole('radio', { name: '기한 정함' }));
    fill(/사용 기한\(마지막 날\)/, '2099-12-31');
    fill(/부여 사유/, ' 홍보팀 입사 ');

    fireEvent.click(screen.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }));

    expect(await heading('계정: 새 직원')).toBeDefined();
    expect(backend.bodyOf(CREATE)).toEqual({
      username: 'newbie',
      displayName: '새 직원',
      email: 'newbie@example.org',
      roleId: 2,
      expiresOn: '2099-12-31',
      reason: '홍보팀 입사',
    });
    expect(
      await (
        await notice()
      ).findByText('새 직원 계정을 만들고 newbie@example.org 주소로 초대 이메일을 보냈습니다.'),
    ).toBeDefined();
  });

  it('지난 사용 기한은 보내지 않고 칸 옆에 알리며, 날짜를 고치면 오류가 사라진다', async () => {
    const backend = createBackend(routes);
    mountApp(backend.client, '/accounts/new');
    await screen.findByLabelText(/부여 사유/);
    fillAll();
    fill(/부여 사유/, '단기 근무');
    fireEvent.click(screen.getByRole('radio', { name: '기한 정함' }));
    const date = screen.getByLabelText<HTMLInputElement>(/사용 기한\(마지막 날\)/);
    expect(date.min).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    fill(/사용 기한\(마지막 날\)/, '2020-01-01');

    fireEvent.click(screen.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }));

    expect(
      screen.getByText(
        '사용 기한은 오늘이나 그 뒤 날짜로 입력해 주세요. 지금 바로 차단하려면 계정 정지를 사용합니다.',
      ),
    ).toBeDefined();
    expect(document.activeElement).toBe(date);
    expect(backend.count(CREATE)).toBe(0);
    fill(/사용 기한\(마지막 날\)/, '2099-12-31');
    expect(
      screen.queryByText(
        '사용 기한은 오늘이나 그 뒤 날짜로 입력해 주세요. 지금 바로 차단하려면 계정 정지를 사용합니다.',
      ),
    ).toBeNull();
  });

  it('최고관리자 역할을 고르면 사용 기한을 묻지 않고, 앞서 고른 기한도 보내지 않는다', async () => {
    const created = account({ id: 9, superAdmin: true, roleId: 1, status: 'PENDING' });
    const backend = createBackend({
      ...routes,
      [CREATE]: () => json(201, created),
      'GET /api/admin/accounts/9': () => json(200, created),
    });
    mountApp(backend.client, '/accounts/new');
    await screen.findByLabelText(/부여 사유/);
    fillAll();
    fill(/부여 사유/, '운영 책임자 추가');
    fireEvent.click(screen.getByRole('radio', { name: '기한 정함' }));
    fill(/사용 기한\(마지막 날\)/, '2099-12-31');

    fill(/^역할/, '1');

    expect(screen.getByText('최고관리자 계정에는 사용 기한을 설정하지 않습니다.')).toBeDefined();
    expect(screen.queryByRole('radio', { name: '기한 정함' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }));
    await heading('계정: 이글쓴');
    expect(backend.bodyOf(CREATE)).not.toHaveProperty('expiresOn');
  });

  it('서버의 필드 오류(이미 사용하는 아이디)를 칸 옆에 보인다', async () => {
    const backend = createBackend({
      ...routes,
      [CREATE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'username', message: '이미 사용하는 아이디입니다.' }],
        }),
    });
    mountApp(backend.client, '/accounts/new');
    await screen.findByLabelText(/부여 사유/);
    fillAll();
    fill(/부여 사유/, '입사');

    fireEvent.click(screen.getByRole('button', { name: '계정 만들고 초대 이메일 보내기' }));

    expect(await screen.findByText('이미 사용하는 아이디입니다.')).toBeDefined();
    expect(screen.getByLabelText(/^아이디/).getAttribute('aria-invalid')).toBe('true');
  });
});

describe('계정 상세', () => {
  const routes = (target = account()) => ({
    [ME]: () => json(200, me()),
    [ONE]: () => json(200, target),
    [ROLES]: () => json(200, [SYSTEM_ROLE, role(), role({ id: 3, name: '행사 담당' })]),
  });

  it('중지는 사유 입력 대화상자를 거치고, 사유가 없으면 보내지 않는다', async () => {
    const SUSPEND = 'POST /api/admin/accounts/2/suspend';
    const backend = createBackend({
      ...routes(),
      [SUSPEND]: () => json(200, account({ status: 'DISABLED', version: 5 })),
    });
    mountApp(backend.client, '/accounts/2?tab=access');
    await heading('계정: 이글쓴');

    fireEvent.click(screen.getByRole('button', { name: '계정 정지' }));
    const dialog = within(await screen.findByRole('dialog', { name: '계정 정지' }));
    fireEvent.click(dialog.getByRole('button', { name: '계정 정지' }));
    expect(dialog.getByText(/사유를 입력해 주세요/)).toBeDefined();
    expect(backend.count(SUSPEND)).toBe(0);
    await confirmWithReason('계정 정지', '퇴직');

    expect(await actionFinished('이글쓴 계정을 정지했습니다.')).toBeDefined();
    expect(backend.bodyOf(SUSPEND)).toEqual({ reason: '퇴직', version: 4 });
    // 바뀐 상태로 다시 그린다: [계정 정지 해제]가 보인다
    expect(await screen.findByRole('button', { name: '계정 정지 해제' })).toBeDefined();
  });

  it('역할 변경은 고른 역할과 버전, 사유를 보낸다', async () => {
    const ROLE = 'PUT /api/admin/accounts/2/role';
    const backend = createBackend({
      ...routes(),
      [ROLE]: refusedFirst(() =>
        json(200, account({ roleId: 3, roleName: '행사 담당', version: 5 })),
      ),
    });
    mountApp(backend.client, '/accounts/2?tab=access');
    await heading('계정: 이글쓴');
    await waitFor(() => {
      expect(
        optionsOf(screen.getByRole('combobox', { name: '역할' })).map(
          (option) => option.textContent,
        ),
      ).toContain('행사 담당');
    });

    chooseOption(screen.getByLabelText('역할'), '3');
    fireEvent.click(screen.getByRole('button', { name: '역할 변경' }));
    await confirmWithReason('역할 변경', '담당 업무 변경');
    await retryInDialog('역할 변경');

    expect(await actionFinished('이글쓴 계정의 역할을 변경했습니다: 행사 담당')).toBeDefined();
    expect(backend.bodyOf(ROLE)).toEqual({ roleId: 3, version: 4, reason: '담당 업무 변경' });
  });

  it('정보 수정은 이름·이메일·사용 기간과 버전, 사유를 보낸다', async () => {
    const PATCH = 'PATCH /api/admin/accounts/2';
    const backend = createBackend({
      ...routes(),
      [PATCH]: refusedFirst(() => json(200, account({ displayName: '이작가', version: 5 }))),
    });
    mountApp(backend.client, '/accounts/2');
    await heading('계정: 이글쓴');

    fireEvent.change(screen.getByLabelText(/^이름/), { target: { value: '이작가' } });
    fireEvent.click(screen.getByRole('radio', { name: '기한 정함' }));
    fireEvent.change(screen.getByLabelText(/사용 기한\(마지막 날\)/), {
      target: { value: '2099-01-31' },
    });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    await confirmWithReason('계정 정보 수정', '개명');
    await retryInDialog('계정 정보 수정');

    expect(await heading('계정: 이작가')).toBeDefined();
    // 결과 글은 저장한 뒤의 이름이다
    expect(await actionFinished('이작가 계정의 정보를 저장했습니다.')).toBeDefined();
    expect(backend.bodyOf(PATCH)).toEqual({
      displayName: '이작가',
      email: 'writer@example.org',
      expiresOn: '2099-01-31',
      version: 4,
      reason: '개명',
    });
  });

  it('저장하지 않은 수정이나 역할이 있으면 떠나기 전에 묻고, 탭을 옮기거나 되돌리거나 저장한 뒤에는 묻지 않는다', async () => {
    const PATCH = 'PATCH /api/admin/accounts/2';
    const backend = createBackend({
      ...routes(),
      [PATCH]: () => json(200, account({ displayName: '이작가', version: 5 })),
    });
    mountApp(backend.client, '/accounts/2');
    await heading('계정: 이글쓴');
    const nameInput = () => screen.getByLabelText<HTMLInputElement>(/^이름/);
    expect(asksBeforeUnload()).toBe(false);

    fireEvent.change(nameInput(), { target: { value: '이작가' } });
    expect(asksBeforeUnload()).toBe(true);
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    // 탭을 옮길 때는 묻지 않고 입력이 남는다
    fireEvent.click(screen.getByRole('tab', { name: '역할과 정지' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    fireEvent.click(screen.getByRole('tab', { name: '계정 정보' }));
    expect(nameInput().value).toBe('이작가');

    fireEvent.change(nameInput(), { target: { value: '이글쓴' } });
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.click(screen.getByRole('radio', { name: '기한 정함' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('radio', { name: /제한 없음/ }));
    expect(asksBeforeUnload()).toBe(false);

    // 다른 탭에서 바꾼 역할도 같은 확인 하나가 묻는다
    fireEvent.click(screen.getByRole('tab', { name: '역할과 정지' }));
    await waitFor(() => {
      expect(optionsOf(screen.getByRole('combobox', { name: '역할' })).length).toBeGreaterThan(1);
    });
    chooseOption(screen.getByLabelText('역할'), '3');
    expect(asksBeforeUnload()).toBe(true);
    chooseOption(screen.getByLabelText('역할'), String(account().roleId));
    expect(asksBeforeUnload()).toBe(false);

    fireEvent.click(screen.getByRole('tab', { name: '계정 정보' }));
    fireEvent.change(nameInput(), { target: { value: '이작가' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    await confirmWithReason('계정 정보 수정', '개명');
    expect(await heading('계정: 이작가')).toBeDefined();
    await actionFinished('이작가 계정의 정보를 저장했습니다.');
    expect(asksBeforeUnload()).toBe(false);
  });

  it('정보 수정: 새로 정한 지난 사용 기한은 막고, 이미 지난 기한을 그대로 둔 저장은 막지 않는다', async () => {
    const PATCH = 'PATCH /api/admin/accounts/2';
    const expired = account({ expiresOn: '2020-01-31' });
    const backend = createBackend({
      ...routes(expired),
      [PATCH]: () => json(200, { ...expired, displayName: '이작가', version: 5 }),
    });
    mountApp(backend.client, '/accounts/2');
    await heading('계정: 이글쓴');
    const date = screen.getByLabelText(/사용 기한\(마지막 날\)/);

    fireEvent.change(date, { target: { value: '2020-02-01' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    expect(
      screen.getByText(
        '사용 기한은 오늘이나 그 뒤 날짜로 입력해 주세요. 지금 바로 차단하려면 계정 정지를 사용합니다.',
      ),
    ).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();

    fireEvent.change(date, { target: { value: '2020-01-31' } });
    expect(
      screen.queryByText(
        '사용 기한은 오늘이나 그 뒤 날짜로 입력해 주세요. 지금 바로 차단하려면 계정 정지를 사용합니다.',
      ),
    ).toBeNull();
    fireEvent.change(screen.getByLabelText(/^이름/), { target: { value: '이작가' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    await confirmWithReason('계정 정보 수정', '개명');
    await heading('계정: 이작가');
    expect(backend.bodyOf(PATCH)).toMatchObject({ expiresOn: '2020-01-31' });
  });

  it('정보 수정: 서버의 필드 오류를 칸 옆에 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      'PATCH /api/admin/accounts/2': () =>
        problem(400, 'validation', {
          errors: [{ field: 'email', message: '이미 사용하는 이메일입니다.' }],
        }),
    });
    mountApp(backend.client, '/accounts/2');
    await heading('계정: 이글쓴');

    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    await confirmWithReason('계정 정보 수정', '주소 변경');

    await waitFor(() => {
      expect(
        screen.getByLabelText(/^이메일/, { selector: 'input' }).getAttribute('aria-invalid'),
      ).toBe('true');
    });
  });

  it('최고관리자 계정은 사용 기한을 묻지 않고 이유를 적는다', async () => {
    const admin = account({ roleId: 1, roleName: '최고관리자', superAdmin: true });
    mountApp(createBackend(routes(admin)).client, '/accounts/2');
    await heading('계정: 이글쓴');

    expect(screen.getByText('최고관리자 계정에는 사용 기한을 설정하지 않습니다.')).toBeDefined();
    expect(screen.queryByRole('radio', { name: '기한 정함' })).toBeNull();
  });

  it('재설정 링크 발급은 패스키와 세션이 바로 무효가 된다고 미리 경고한다', async () => {
    const RESET = 'POST /api/admin/accounts/2/reset-link';
    const backend = createBackend({
      ...routes(),
      [RESET]: () => json(200, account({ status: 'PENDING', passkeyCount: 0, version: 5 })),
    });
    mountApp(backend.client, '/accounts/2?tab=login');
    await heading('계정: 이글쓴');

    expect(screen.getByText(/즉시 이 계정의 패스키와 복구 코드가 모두 무효가 되고/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '재설정 링크 발급' }));
    const dialog = within(await screen.findByRole('dialog', { name: '재설정 링크 발급' }));
    expect(dialog.getByText(/즉시 무효로 하고/)).toBeDefined();
    await confirmWithReason('재설정 링크 발급', '기기 분실');

    expect(await actionFinished(/재설정 링크를 이메일로 보냈습니다/)).toBeDefined();
    expect(backend.bodyOf(RESET)).toEqual({ reason: '기기 분실' });
  });

  it('링크 취소와 세션 종료는 처리한 수를 알린다', async () => {
    const backend = createBackend({
      ...routes(),
      'POST /api/admin/accounts/2/links/revoke': () => json(200, { count: 2 }),
      'POST /api/admin/accounts/2/sessions/terminate': () => json(200, { count: 1 }),
    });
    mountApp(backend.client, '/accounts/2?tab=login');
    await heading('계정: 이글쓴');

    fireEvent.click(screen.getByRole('button', { name: '보낸 링크 취소' }));
    const revoke = within(await screen.findByRole('dialog', { name: '보낸 링크 취소' }));
    expect(revoke.getByText('닫기', { selector: 'button' })).toBeDefined();
    expect(revoke.queryByRole('button', { name: '취소' })).toBeNull();
    await confirmWithReason('보낸 링크 취소', '잘못 보냄');
    expect(await actionFinished('링크 2개를 취소했습니다.')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '모든 기기에서 로그아웃' }));
    await confirmWithReason('모든 기기에서 로그아웃', '기기 분실 신고');

    expect(await actionFinished('1개 기기에서 로그아웃시켰습니다.')).toBeDefined();
  });

  it('다른 사람이 먼저 고쳤으면(409) 알리고 최신 내용을 다시 불러온다', async () => {
    const backend = createBackend({
      ...routes(),
      'POST /api/admin/accounts/2/suspend': () => problem(409, 'conflict'),
    });
    mountApp(backend.client, '/accounts/2?tab=access');
    await heading('계정: 이글쓴');

    fireEvent.click(screen.getByRole('button', { name: '계정 정지' }));
    await confirmWithReason('계정 정지', '퇴직');

    expect(
      (await failure()).getByText(/detail of conflict 최신 내용을 다시 불러왔습니다/),
    ).toBeDefined();
    await waitFor(() => {
      expect(backend.count(ONE)).toBe(2);
    });
  });

  it('409 뒤 최신 내용을 다시 불러오는 동안 작업 버튼을 쓸 수 없고, 최신 내용이 그려진 뒤에 알리며 최신 버전으로 보낸다', async () => {
    const SUSPEND = 'POST /api/admin/accounts/2/suspend';
    let reloaded: (response: Response) => void = () => undefined;
    let suspensions = 0;
    const backend = createBackend({
      ...routes(),
      // 처음은 바로, 다시 불러오기는 테스트가 풀 때까지 늦춘다. 그사이 다른 사람이 이름을 바꿨다(버전 5)
      [ONE]: () =>
        backend.count(ONE) === 1
          ? json(200, account())
          : new Promise<Response>((resolve) => {
              reloaded = resolve;
            }),
      [SUSPEND]: () =>
        (suspensions += 1) === 1
          ? problem(409, 'conflict')
          : json(200, account({ displayName: '이글쓴2', status: 'DISABLED', version: 6 })),
    });

    // 바쁜 브라우저처럼 쿼리 결과가 화면에 닿는 차례(`notifyManager`)를 늦춘다: 그사이 다른 그리기가 먼저 끝난다
    notifyManager.setScheduler((callback) => setTimeout(callback, 30));
    onTestFinished(() => {
      notifyManager.setScheduler((callback) => setTimeout(callback, 0));
    });
    mountApp(backend.client, '/accounts/2?tab=access');
    await heading('계정: 이글쓴');
    const suspend = () => screen.getByRole('button', { name: '계정 정지' });
    fireEvent.click(suspend());
    await confirmWithReason('계정 정지', '퇴직');

    await waitFor(() => {
      expect(backend.count(ONE)).toBe(2);
    });
    // 다시 불러오는 중: 버튼은 쓸 수 없고 눌러도 대화상자가 열리지 않는다. 아직 알리지 않는다
    for (const name of [
      '수정 내용 저장',
      '역할 변경',
      '계정 정지',
      '보낸 링크 취소',
      '모든 기기에서 로그아웃',
      '재설정 링크 발급',
    ]) {
      // 다른 탭의 버튼까지 본다
      expect(
        screen.getByRole('button', { name, hidden: true }).getAttribute('aria-disabled'),
        name,
      ).toBe('true');
    }
    fireEvent.click(suspend());
    fireEvent.click(screen.getByRole('button', { name: '모든 기기에서 로그아웃', hidden: true }));
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장', hidden: true }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByText(/detail of conflict/)).toBeNull();

    reloaded(json(200, account({ displayName: '이글쓴2', version: 5 })));
    // 알림이 보일 때는 이미 최신 내용(버전 5)이 그려져 있다
    const conflict = await screen.findByText(/detail of conflict/);
    expect(conflict.textContent).toContain('최신 내용을 다시 불러왔습니다');
    expect(screen.getByRole('heading', { level: 1, name: '계정: 이글쓴2' })).toBeDefined();
    await waitFor(() => {
      expect(suspend().getAttribute('aria-disabled')).toBeNull();
    });
    // 역할은 바꾸지 않았으므로 역할 변경은 여전히 쓸 수 없다(다른 이유)
    expect(screen.getByRole('button', { name: '역할 변경' }).getAttribute('aria-disabled')).toBe(
      'true',
    );

    fireEvent.click(suspend());
    await confirmWithReason('계정 정지', '퇴직');
    expect(await actionFinished('이글쓴2 계정을 정지했습니다.')).toBeDefined();
    expect(backend.bodyOf(SUSPEND)).toEqual({ reason: '퇴직', version: 5 });
  });

  it('자기 자신은 중지와 역할 변경 버튼을 그리지 않고 이유를 적는다', async () => {
    const self = account({
      id: 1,
      username: 'manager',
      displayName: '김관리',
      roleId: 1,
      roleName: '최고관리자',
      superAdmin: true,
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/accounts/1': () => json(200, self),
      [ROLES]: () => json(200, [SYSTEM_ROLE, role()]),
    });

    mountApp(backend.client, '/accounts/1?tab=access');
    await heading('계정: 김관리');

    expect(screen.getByText(/자기 역할은 변경할 수 없습니다/)).toBeDefined();
    expect(screen.getByText(/자기 계정은 정지할 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '계정 정지' })).toBeNull();
    expect(screen.queryByRole('button', { name: '역할 변경' })).toBeNull();
  });

  it('자기 계정에는 재설정 링크 발급 버튼과 경고 대신 내 계정에서 관리한다고 적는다', async () => {
    const self = account({ id: 1, displayName: '김관리', superAdmin: true });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/accounts/1': () => json(200, self),
      [ROLES]: () => json(200, [SYSTEM_ROLE, role()]),
    });

    mountApp(backend.client, '/accounts/1?tab=login');
    await heading('계정: 김관리');

    expect(
      screen.getByText('자기 계정의 패스키와 복구 코드는 내 계정에서 관리합니다.'),
    ).toBeDefined();
    expect(screen.queryByRole('button', { name: '재설정 링크 발급' })).toBeNull();
    expect(screen.queryByText(/즉시 이 계정의 패스키와 복구 코드가 모두 무효가 되고/)).toBeNull();
    expect(screen.getByRole('button', { name: '모든 기기에서 로그아웃' })).toBeDefined();
  });

  it('마지막 최고관리자처럼 서버가 거부한 이유(409)를 글로 보인다', async () => {
    const admin = account({ roleId: 1, roleName: '최고관리자', superAdmin: true });
    const backend = createBackend({
      ...routes(admin),
      'POST /api/admin/accounts/2/suspend': () =>
        problem(409, 'conflict', {
          detail:
            '최고관리자가 한 명도 없으면 사이트를 관리할 수 없으므로 마지막 최고관리자는 정지하거나 다른 역할로 변경할 수 없습니다.',
        }),
    });
    mountApp(backend.client, '/accounts/2?tab=access');
    await heading('계정: 이글쓴');
    expect(
      screen.getAllByText(/마지막 최고관리자는 정지하거나 다른 역할로 변경할 수 없습니다/).length,
    ).toBeGreaterThan(0);

    fireEvent.click(screen.getByRole('button', { name: '계정 정지' }));
    await confirmWithReason('계정 정지', '퇴직');

    expect((await failure()).getByText(/마지막 최고관리자는 정지하거나/)).toBeDefined();
  });

  it('없는 계정이면 목록으로 돌아가는 길을 보인다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/accounts/99');

    expect(await heading('계정을 찾을 수 없습니다')).toBeDefined();
    expect(screen.getByRole('link', { name: '계정 관리로 돌아가기' })).toBeDefined();
  });
});

describe('역할', () => {
  const routes = (target = role()) => ({
    [ME]: () => json(200, me()),
    [ROLES]: () => json(200, [SYSTEM_ROLE, target]),
    [MENUS]: () => json(200, CATALOG),
    'GET /api/admin/roles/2': () => json(200, target),
    'GET /api/admin/roles/1': () => json(200, SYSTEM_ROLE),
  });

  it('목록: 고정 역할 표시, 쓰는 계정 수, 역할에 배정되지 않은 메뉴 안내', async () => {
    mountApp(createBackend(routes()).client, '/roles');

    const table = within(await screen.findByRole('table', { name: /역할/ }));
    expect(
      within(table.getByRole('row', { name: /최고관리자/ })).getByText('고정 역할'),
    ).toBeDefined();
    expect(
      within(table.getByRole('row', { name: /최고관리자/ })).getByText('모든 권한'),
    ).toBeDefined();
    expect(
      within(table.getByRole('row', { name: /콘텐츠 담당자/ })).getByText('2개 계정'),
    ).toBeDefined();
    expect(await screen.findByText(/최고관리자만 사용할 수 있습니다: 팝업존/)).toBeDefined();
  });

  it('메뉴 목록이 늦게 와도 배정되지 않은 메뉴의 알림이 표를 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const menus = heldRoute(() => json(200, CATALOG));
    const backend = createBackend({ ...routes(), [MENUS]: menus.route });
    mountApp(backend.client, '/roles');
    // 메뉴 목록은 역할이 온 뒤에 묻는다
    await waitFor(() => {
      expect(backend.count(MENUS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('table', { name: /역할/, hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('table', { name: /역할/ })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      menus.release();
      await Promise.resolve();
    });
    expect(await screen.findByRole('table', { name: /역할/ })).toBeDefined();
    expect(screen.getByText(/최고관리자만 사용할 수 있습니다: 팝업존/)).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('최고관리자 역할은 읽기 전용이고 최고관리자 전용 기능을 따로 보인다', async () => {
    mountApp(createBackend(routes()).client, '/roles/1');

    await heading('역할: 최고관리자');

    expect(screen.getByText('모든 메뉴의 모든 권한을 가집니다.')).toBeDefined();
    const exclusive = within(screen.getByRole('region', { name: '최고관리자 전용 기능' }));
    expect(exclusive.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      '계정 관리',
      '역할과 권한',
      '감사 로그',
      // 서버의 목록에 없는 최고관리자 메뉴
      '개인정보 처리방침',
      '내부 관리계획',
      '법적 보류',
      '사이트 설정',
      '시스템 점검 예정 안내',
      '운영 주체의 법적 성격',
      '웹 접근성 인증마크',
      '버전 정보',
    ]);
    expect(screen.queryByRole('checkbox')).toBeNull();
    expect(screen.queryByRole('button', { name: '역할 저장' })).toBeNull();
  });

  it('최고관리자에게만 보이는 메뉴는 모듈과 사이트의 것까지 모두 전용 기능 목록에 한 번씩 있다', async () => {
    const modules = [
      createMemberAdmin(),
      createModerationAdmin(),
      createCommentAdmin(),
      createAiAdmin(),
    ];
    // 서버의 목록에 있는 메뉴(처리방침)는 두 번 적지 않는다
    const superAdmin = me({
      superAdminFeatures: [
        ...me().superAdminFeatures,
        { key: 'policy-documents', label: '개인정보 처리방침' },
      ],
    });
    const extra = {
      nav: [
        ...modules.flatMap((module) => module.nav),
        { to: '/site-only', label: '사이트의 전용 화면', superAdmin: true },
      ],
      routes: modules.flatMap((module) => module.routes),
    };
    const menuNames = () =>
      within(screen.getByRole('navigation', { name: '관리자 메뉴' }))
        .getAllByRole('link', { hidden: true })
        .map((link) => link.textContent);
    // 같은 메뉴 권한을 가진 다른 관리자에게 없는 메뉴가 전용 메뉴다
    mountApp(
      createBackend({
        [ME]: () => json(200, { ...superAdmin, superAdmin: false, superAdminFeatures: [] }),
      }).client,
      '/notices',
      extra,
    );
    await heading('Notice admin');
    const others = menuNames();

    mountApp(
      createBackend({ ...routes(), [ME]: () => json(200, superAdmin) }).client,
      '/roles/1',
      extra,
    );
    await heading('역할: 최고관리자');
    const exclusiveMenus = menuNames().filter((name) => !others.includes(name));
    const listed = within(screen.getByRole('region', { name: '최고관리자 전용 기능' }))
      .getAllByRole('listitem')
      .map((item) => item.textContent);

    expect(exclusiveMenus).toEqual(
      expect.arrayContaining(['이용약관', 'AI 사용량', '사이트의 전용 화면']),
    );
    expect(exclusiveMenus.filter((name) => !listed.includes(name))).toEqual([]);
    expect(new Set(listed).size).toBe(listed.length);
  });

  it('권한을 바꿔 저장하면 사유를 받고, 세션이 끝난다고 미리 알린다', async () => {
    const PUT = 'PUT /api/admin/roles/2';
    const backend = createBackend({
      ...routes(),
      [PUT]: refusedFirst(() =>
        json(
          200,
          role({ permissions: ['notice:VIEW', 'notice:UPDATE', 'event:VIEW'], version: 8 }),
        ),
      ),
    });
    mountApp(backend.client, '/roles/2');
    await heading('역할: 콘텐츠 담당자');
    expect(
      screen.getByText(/이 역할을 가진 계정 2개가 모든 기기에서 로그아웃됩니다/),
    ).toBeDefined();
    expect(
      screen.getByRole<HTMLInputElement>('checkbox', { name: '공지 관리, 수정' }).checked,
    ).toBe(true);

    fireEvent.click(screen.getByRole('checkbox', { name: '행사 신청 관리, 조회' }));
    fireEvent.click(screen.getByRole('button', { name: '역할 저장' }));
    const dialog = within(await screen.findByRole('dialog', { name: '역할 저장' }));
    fireEvent.click(dialog.getByRole('button', { name: '역할 저장' }));
    expect(dialog.getByText(/^사유를 입력해 주세요/)).toBeDefined();
    expect(backend.count(PUT)).toBe(0);
    await confirmWithReason('역할 저장', '행사 업무 추가');
    await retryInDialog('역할 저장');

    expect(
      await actionFinished(
        '콘텐츠 담당자 역할을 저장했습니다. 이 역할을 가진 계정 2개가 로그아웃되었습니다.',
      ),
    ).toBeDefined();
    expect(backend.bodyOf(PUT)).toEqual({
      name: '콘텐츠 담당자',
      description: '콘텐츠를 쓰는 사람',
      permissions: ['notice:VIEW', 'notice:UPDATE', 'event:VIEW'],
      version: 7,
      reason: '행사 업무 추가',
    });
  });

  it('없어진 메뉴의 남은 권한을 보이고 정리한다(지금 권한은 그대로 보낸다)', async () => {
    const PUT = 'PUT /api/admin/roles/2';
    const orphaned = role({ orphanedPermissions: ['sermon:VIEW'] });
    const backend = createBackend({
      ...routes(orphaned),
      [PUT]: () => json(200, role({ version: 8 })),
    });
    mountApp(backend.client, '/roles/2');
    await heading('역할: 콘텐츠 담당자');
    expect(
      screen.getByText(/현재 없는 메뉴나 동작의 권한이 남아 있습니다: sermon:VIEW/),
    ).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '남은 권한 정리' }));
    await confirmWithReason('남은 권한 정리', '없어진 메뉴 정리');

    expect(await actionFinished('콘텐츠 담당자 역할의 남은 권한을 정리했습니다.')).toBeDefined();
    expect(backend.bodyOf(PUT)).toEqual({
      name: '콘텐츠 담당자',
      description: '콘텐츠를 쓰는 사람',
      permissions: ['notice:VIEW', 'notice:UPDATE'],
      version: 7,
      reason: '없어진 메뉴 정리',
    });
    await waitFor(() => {
      expect(screen.queryByText(/sermon:VIEW/)).toBeNull();
    });
  });

  it('설명을 고치는 동안 남은 권한을 정리해도 고친 설명이 남고, 다음 저장은 새 버전으로 보낸다', async () => {
    const PUT = 'PUT /api/admin/roles/2';
    const backend = createBackend({
      ...routes(role({ orphanedPermissions: ['sermon:VIEW'] })),
      [PUT]: () => json(200, role({ version: 8 })),
    });
    mountApp(backend.client, '/roles/2');
    await heading('역할: 콘텐츠 담당자');
    const description = () => screen.getByRole<HTMLInputElement>('textbox', { name: /설명/ });
    fireEvent.change(description(), { target: { value: '고치던 설명' } });
    fireEvent.click(screen.getByRole('button', { name: '남은 권한 정리' }));
    await confirmWithReason('남은 권한 정리', '없어진 메뉴 정리');
    await waitFor(() => {
      expect(screen.queryByText(/sermon:VIEW/)).toBeNull();
    });
    expect(description().value).toBe('고치던 설명');

    fireEvent.click(screen.getByRole('button', { name: '역할 저장' }));
    await confirmWithReason('역할 저장', '설명 고침');
    await waitFor(() => {
      expect(backend.count(PUT)).toBe(2);
    });
    expect(backend.bodyOf(PUT)).toMatchObject({ description: '고치던 설명', version: 8 });
  });

  it('다른 관리자가 먼저 바꿨으면(409) 고친 설명을 남기고, 고치지 않은 권한은 새 값을 보인다. 다시 눌러도 새 버전으로 덮어쓰지 않는다', async () => {
    const PUT = 'PUT /api/admin/roles/2';
    let changed = false;
    const latest = role({
      description: '다른 관리자의 설명',
      permissions: ['notice:VIEW'],
      version: 8,
    });
    const backend = createBackend({
      ...routes(),
      'GET /api/admin/roles/2': () => json(200, changed ? latest : role()),
      [PUT]: () => {
        changed = true;
        return problem(409, 'conflict');
      },
    });
    mountApp(backend.client, '/roles/2');
    await heading('역할: 콘텐츠 담당자');
    const description = () => screen.getByRole<HTMLInputElement>('textbox', { name: /설명/ });
    fireEvent.change(description(), { target: { value: '고치던 설명' } });
    for (const reason of ['설명 고침', '다시 저장']) {
      fireEvent.click(screen.getByRole('button', { name: '역할 저장' }));
      await confirmWithReason('역할 저장', reason);
      fireEvent.click((await failure()).getByRole('button', { name: '닫기' }));
      expect(description().value).toBe('고치던 설명');
      expect(backend.bodyOf(PUT)).toMatchObject({ version: 7, reason });
    }
    expect(
      screen.getByRole<HTMLInputElement>('checkbox', { name: '공지 관리, 수정' }).checked,
    ).toBe(false);

    fireEvent.click(screen.getByRole('button', { name: '최신 내용 다시 불러오기' }));
    await waitFor(() => {
      expect(description().value).toBe('다른 관리자의 설명');
    });
  });

  it('쓰는 계정이 있으면 삭제 버튼 대신 이유를 보인다', async () => {
    mountApp(createBackend(routes()).client, '/roles/2');

    await heading('역할: 콘텐츠 담당자');

    expect(screen.getByText(/이 역할을 가진 계정이 2개 있어 삭제할 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '역할 삭제' })).toBeNull();
  });

  it('삭제는 사유를 본문으로 보내고 목록으로 돌아간다', async () => {
    const DELETE = 'DELETE /api/admin/roles/2';
    const backend = createBackend({
      ...routes(role({ accountCount: 0 })),
      [DELETE]: () => empty(),
    });
    mountApp(backend.client, '/roles/2');
    await heading('역할: 콘텐츠 담당자');

    fireEvent.click(screen.getByRole('button', { name: '역할 삭제' }));
    await confirmWithReason('역할 삭제', '쓰지 않는 역할');

    expect(await heading('역할과 권한')).toBeDefined();
    expect(backend.bodyOf(DELETE)).toEqual({ reason: '쓰지 않는 역할' });
    expect(await (await notice()).findByText('콘텐츠 담당자 역할을 삭제했습니다.')).toBeDefined();
  });

  it('그 사이 계정이 생겨 지울 수 없으면(409) 서버의 이유를 알린다', async () => {
    const backend = createBackend({
      ...routes(role({ accountCount: 0 })),
      'DELETE /api/admin/roles/2': () =>
        problem(409, 'conflict', { detail: '이 역할을 가진 계정이 있어 삭제할 수 없습니다.' }),
    });
    mountApp(backend.client, '/roles/2');
    await heading('역할: 콘텐츠 담당자');

    fireEvent.click(screen.getByRole('button', { name: '역할 삭제' }));
    await confirmWithReason('역할 삭제', '정리');

    expect(
      (await failure()).getByText(/이 역할을 가진 계정이 있어 삭제할 수 없습니다/),
    ).toBeDefined();
  });

  it('새 역할은 아무 권한 없이 시작하고, 이름과 사유가 있어야 만든다', async () => {
    const POST = 'POST /api/admin/roles';
    const backend = createBackend({
      ...routes(),
      [POST]: () =>
        json(
          201,
          role({
            id: 5,
            name: '행사 담당',
            permissions: ['event:VIEW', 'event:UPDATE', 'event:EXPORT'],
            accountCount: 0,
            version: 0,
          }),
        ),
    });
    mountApp(backend.client, '/roles/new');
    await heading('역할 만들기');
    expect(screen.getAllByRole<HTMLInputElement>('checkbox').every((input) => !input.checked)).toBe(
      true,
    );

    fireEvent.click(screen.getByRole('button', { name: '역할 만들기' }));
    expect(screen.getByText('역할 이름을 입력해 주세요.')).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    fireEvent.change(screen.getByLabelText(/역할 이름/), { target: { value: '행사 담당' } });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(screen.getByRole('checkbox', { name: '행사 신청 관리의 모든 동작' }));
    expect(screen.getByText('선택한 권한: 3개')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '역할 만들기' }));
    await confirmWithReason('역할 만들기', '행사 신청 업무 분리');

    expect(await heading('역할과 권한')).toBeDefined();
    expect(backend.bodyOf(POST)).toEqual({
      name: '행사 담당',
      permissions: ['event:VIEW', 'event:UPDATE', 'event:EXPORT'],
      reason: '행사 신청 업무 분리',
    });
  });

  it('새 역할은 기존 역할의 권한을 채워 시작할 수 있고, 채운 뒤 고친 권한으로 만든다(최고관리자 역할은 고를 수 없다)', async () => {
    const POST = 'POST /api/admin/roles';
    const backend = createBackend({
      ...routes(),
      [POST]: () => json(201, role({ id: 5, name: '소식 담당', accountCount: 0, version: 0 })),
    });
    mountApp(backend.client, '/roles/new');
    await heading('역할 만들기');
    const copy = screen.getByRole('combobox', { name: /기존 역할의 권한으로 시작/ });
    expect(optionsOf(copy).map((option) => option.textContent)).toEqual([
      '선택하지 않음(권한 없이 시작)',
      '콘텐츠 담당자',
    ]);
    chooseOption(copy, '콘텐츠 담당자');
    expect(screen.getByText('선택한 권한: 2개')).toBeDefined();
    // 채운 뒤 하나를 끄고 만든다: 복사한 역할은 그대로다
    fireEvent.click(screen.getByRole('checkbox', { name: '공지 관리, 수정' }));
    expect(screen.getByText('선택한 권한: 1개')).toBeDefined();
    fireEvent.change(screen.getByLabelText(/역할 이름/), { target: { value: '소식 담당' } });
    fireEvent.click(screen.getByRole('button', { name: '역할 만들기' }));
    await confirmWithReason('역할 만들기', '공지 열람만 맡김');

    expect(await heading('역할과 권한')).toBeDefined();
    expect(backend.bodyOf(POST)).toEqual({
      name: '소식 담당',
      permissions: ['notice:VIEW'],
      reason: '공지 열람만 맡김',
    });
    expect(backend.count('PUT /api/admin/roles/2')).toBe(0);
  });

  it('서버의 필드 오류(이미 있는 이름)를 칸 옆에 보인다', async () => {
    const backend = createBackend({
      ...routes(),
      'POST /api/admin/roles': () =>
        problem(400, 'validation', {
          errors: [{ field: 'name', message: '이미 있는 역할 이름입니다.' }],
        }),
    });
    mountApp(backend.client, '/roles/new');
    await heading('역할 만들기');
    fireEvent.change(screen.getByLabelText(/역할 이름/), { target: { value: '콘텐츠 담당자' } });

    fireEvent.click(screen.getByRole('button', { name: '역할 만들기' }));
    await confirmWithReason('역할 만들기', '사유');

    await waitFor(() => {
      expect(screen.getByLabelText(/역할 이름/).getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getAllByText('이미 있는 역할 이름입니다.').length).toBeGreaterThan(0);
  });
});
