// @vitest-environment jsdom
import { tallyOf } from '../styleguide/fake-privacy-incidents.ts';
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { notifyManager } from '@tanstack/react-query';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { AdminMe } from '../src/api/types.ts';
import type { PrivacyIncident } from '../src/admin/privacy/incidents-api.ts';
import {
  type MemberDetail,
  type MemberSummary,
  createMemberAdmin,
  periodAmount,
} from '../src/member/admin/index.ts';
import {
  type AdminReport,
  COPYRIGHT_CLAIMANT,
  ELECTION_CANDIDATE,
  reportActions,
} from '../src/moderation/admin/api.ts';
import { createModerationAdmin } from '../src/moderation/admin/index.ts';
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
  watchLoading,
  refusedFirst,
  retryInDialog,
  actionFinished,
  asksBeforeUnload,
  leavingIsAsked,
  openDialog,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { chooseOption, optionsOf } from './select-helpers.ts';
import { noticeDrafts } from './incident-notice-fixtures.ts';
import { foundPage, openPicker, pickFrom, searchPicker } from './picker-helpers.ts';
import { memberDetail as detail } from './member-detail-fixtures.ts';
import { unmountAll } from './mounted.ts';

/*
 * 회원 모듈의 관리자 화면(회원 관리, 유출 사고의 회원 메일 통지, 이용·제공 내역 통지)과
 * 신고 모듈의 신고 처리 화면.
 * 재인증 창과 키보드·초점·axe는 E2E(`e2e/member-admin.spec.ts`)가 가짜 서버로 본다. 여기서는 화면이 보내는 요청과 검사를 본다.
 */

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

const member = createMemberAdmin({ locales: ['ko', 'en'] });
/** 신고 처리 화면은 신고 모듈(kasl-moderation)의 관리자 번들에 있다 */
const moderation = createModerationAdmin();
const MEMBER_ACTIONS = ['VIEW', 'UPDATE', 'DELETE'] as const;

/** 회원 관리와 신고 처리의 권한을 가진 관리자 */
const admin = (
  overrides: Partial<AdminMe> = {},
  actions: readonly (typeof MEMBER_ACTIONS)[number][] = MEMBER_ACTIONS,
): AdminMe =>
  me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions: [
      ...actions.map((action) => `members:${action}` as const),
      'reports:VIEW',
      'reports:UPDATE',
    ],
    menus: [
      {
        key: 'members',
        label: '회원 관리',
        group: 'ENGAGEMENT',
        zone: 'CORE',
        order: 300,
        personalData: true,
        actions: [...actions],
      },
      {
        key: 'reports',
        label: '신고 처리',
        group: 'ENGAGEMENT',
        zone: 'CORE',
        order: 310,
        personalData: false,
        actions: ['VIEW', 'UPDATE'],
      },
    ],
    ...overrides,
  });

const page = <Item,>(items: Item[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});

const summary = (overrides: Partial<MemberSummary> = {}): MemberSummary => ({
  id: 1,
  maskedEmail: 'me***@example.com',
  nickname: '김회원',
  status: 'ACTIVE',
  locked: false,
  createdAt: '2026-10-01T00:00:00Z',
  lastLoginAt: null,
  version: 3,
  ...overrides,
});

/** 부가 정보 칸의 바탕: 선택으로 받는 한 줄 글 */
const FIELD = {
  sensitive: false,
  required: false,
  requiredToSave: false,
  type: 'TEXT',
  options: [],
  maxLength: null,
  min: null,
  max: null,
};

const OPTIONS = 'GET /api/member/auth/signup-options';
const signupOptions = () =>
  json(200, {
    signupMode: 'APPROVAL',
    under14: 'BLOCK',
    passwordMinLength: 15,
    passwordMaxLength: 128,
    consents: [],
    policyVersion: '2',
    keepLoginDays: 30,
    extensions: [
      {
        key: 'profile',
        requiredAtSignup: false,
        sensitiveConsent: 'sensitive-profile',
        fields: [
          { ...FIELD, name: 'affiliation', label: '소속' },
          {
            ...FIELD,
            name: 'region',
            label: '활동 지역',
            type: 'SELECT',
            options: [{ value: 'BUSAN', label: '부산' }],
          },
          { ...FIELD, name: 'joined', label: '가입한 날', type: 'DATE' },
          { ...FIELD, name: 'term', label: '활동 횟수', type: 'NUMBER' },
          { ...FIELD, name: 'mentor', label: '새 회원 안내', type: 'CHECKBOX' },
          { ...FIELD, name: 'position', label: '직분', sensitive: true },
        ],
      },
    ],
  });

/** 상태 줄이 없는 동작의 실패를 보이는 오류 대화상자 */
const failure = async () =>
  within(await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' }));
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
const dialog = () => within(screen.getByRole('dialog'));

describe('회원 관리', () => {
  const STATS = 'GET /api/admin/members/stats';
  const stats = () =>
    json(200, {
      total: 5,
      byStatus: { APPROVAL_PENDING: 1, ACTIVE: 3, SUSPENDED: 1 },
      signupsLast30Days: 3,
      pendingInvites: 1,
    });

  it('목록: 이메일은 가려서 보이고, 상태와 검색어는 [적용]을 눌러야 요청에 실린다', async () => {
    const FILTERED = 'GET /api/admin/members?page=1&size=20&status=SUSPENDED&q=%EB%B0%95';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [STATS]: stats,
      'GET /api/admin/members?page=1&size=20': () =>
        json(200, page([summary(), summary({ id: 5, nickname: '정잠김', locked: true })])),
      [FILTERED]: () =>
        json(200, page([summary({ id: 3, nickname: '박정지', status: 'SUSPENDED' })])),
    });

    mountApp(backend.client, '/members', member);
    await heading('회원 관리');

    const table = within(await screen.findByRole('table'));
    expect(table.getAllByText('me***@example.com')).toHaveLength(2);
    expect(table.getByText('비밀번호 로그인 잠김')).toBeDefined();
    // 내려받기는 없다: 수는 화면의 집계로 본다
    const counts = within(screen.getByRole('region', { name: '회원 수' }));
    expect(counts.getByText('5명')).toBeDefined();
    expect(screen.queryByRole('button', { name: /다운로드/ })).toBeNull();

    chooseOption(screen.getByRole('combobox', { name: '상태' }), 'SUSPENDED');
    fireEvent.change(screen.getByLabelText('검색어'), { target: { value: '박' } });
    expect(backend.count(FILTERED)).toBe(0);
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    expect(await table.findByText('박정지')).toBeDefined();
    expect(backend.count(FILTERED)).toBe(1);
  });

  it('초대로 가입하지 않고 승인도 받지 않는 사이트의 목록에는 초대와 생기지 않는 상태가 없다. 남은 것이 있으면 보인다', async () => {
    const open = async (counts: Record<string, number>, pendingInvites: number) => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [STATS]: () =>
          json(200, { total: 3, byStatus: counts, signupsLast30Days: 0, pendingInvites }),
        [OPTIONS]: () =>
          json(200, {
            signupMode: 'OPEN',
            under14: 'BLOCK',
            passwordMinLength: 15,
            passwordMaxLength: 128,
            consents: [],
            extensions: [],
          }),
        'GET /api/admin/members?page=1&size=20': () => json(200, page([summary()])),
      });
      mountApp(backend.client, '/members', member);
      await heading('회원 관리');
      return within(screen.getByRole('region', { name: '회원 수' }));
    };

    const none = await open(
      { APPROVAL_PENDING: 0, ACTIVE: 3, SUSPENDED: 0, GUARDIAN_REQUIRED: 0 },
      0,
    );
    expect(none.getByText('정지')).toBeDefined();
    expect(none.queryByText('승인 대기')).toBeNull();
    expect(none.queryByText('기한이 남은 초대')).toBeNull();
    expect(screen.queryByRole('link', { name: '회원 초대' })).toBeNull();
    unmountAll();

    const left = await open(
      { APPROVAL_PENDING: 1, ACTIVE: 2, SUSPENDED: 0, GUARDIAN_REQUIRED: 0 },
      1,
    );
    expect(left.getByText('승인 대기')).toBeDefined();
    expect(left.getByText('기한이 남은 초대')).toBeDefined();
    expect(screen.getByRole('link', { name: '회원 초대' })).toBeDefined();
  });

  it('상세: 열람이 감사 로그에 남는다고 알리고 민감정보 칸을 표시한다. 승인은 읽었던 버전을 보낸다', async () => {
    const APPROVE = 'POST /api/admin/members/2/approve';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () => json(200, detail()),
      [OPTIONS]: signupOptions,
      [APPROVE]: () => json(200, detail({ status: 'ACTIVE', version: 4 })),
    });

    mountApp(backend.client, '/members/2', member);
    await heading('회원: 이대기');

    // 승인을 기다리면 다른 탭을 보고 있어도 탭의 이름으로 안다
    const actionsTab = screen.getByRole('tab', { name: '회원 조치, 가입 승인 대기' });
    expect(screen.queryByRole('button', { name: '가입 승인' })).toBeNull();
    expect(screen.getByText(/누가 언제 열람했는지 감사 로그에 남습니다/)).toBeDefined();
    expect(screen.getByText('lee.wait@example.com')).toBeDefined();
    const extra = within(await screen.findByRole('region', { name: '부가 정보' }));
    expect(extra.getByText('총무')).toBeDefined();
    // 값은 저장된 모양이 아니라 회원이 고른 이름과 화면의 날짜·수 형식으로 보인다
    expect(extra.getByText('부산')).toBeDefined();
    expect(extra.queryByText('BUSAN')).toBeNull();
    expect(extra.getByText('2020. 3. 1.')).toBeDefined();
    expect(extra.getByText('1,200')).toBeDefined();
    expect(extra.getByText('예')).toBeDefined();
    expect(extra.getByText('민감정보')).toBeDefined();
    expect(screen.getByText(/어느 민감정보 항목을 봤는지도 따로 기록됩니다/)).toBeDefined();

    fireEvent.click(actionsTab);
    fireEvent.click(screen.getByRole('button', { name: '가입 승인' }));
    fireEvent.click(dialog().getByRole('button', { name: '가입 승인' }));

    expect(await actionFinished('이대기 님의 가입을 승인했습니다.')).toBeDefined();
    expect(backend.bodyOf(APPROVE)).toEqual({ version: 3 });
    // 상태가 바뀌면 승인·거절 대신 정지가 보인다
    expect(screen.queryByRole('button', { name: '가입 승인' })).toBeNull();
    expect(screen.getByRole('button', { name: '이용 정지' })).toBeDefined();
    expect(screen.getByRole('tab', { name: '회원 조치' }).getAttribute('aria-selected')).toBe(
      'true',
    );
  });

  it('상세: 읽지 못한 부가 정보는 빈칸이 아니라 읽지 못했다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () =>
        json(200, detail({ extensions: {}, unreadableExtensions: ['profile'] })),
      [OPTIONS]: signupOptions,
    });
    mountApp(backend.client, '/members/2', member);
    await heading('회원: 이대기');
    const extra = within(await screen.findByRole('region', { name: '부가 정보' }));
    // 읽지 못한 값이 "없음"으로 보이면 회원이 적지 않은 것으로 안다
    expect(extra.getAllByText(/불러오지 못했습니다/).length).toBeGreaterThan(0);
    expect(extra.queryByText('없음')).toBeNull();
  });

  it('회원 수가 늦게 와도 필터 폼을 밀지 않게 목록은 첫 응답이 모두 온 뒤 한 번에 보인다', async () => {
    // 회원 수 구역은 머리말과 필터 폼 사이에 붙는다
    const late = heldRoute(stats);
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [STATS]: late.route,
      'GET /api/admin/members?page=1&size=20': () => json(200, page([summary()])),
    });
    mountApp(backend.client, '/members', member);
    await waitFor(() => {
      expect(backend.count(STATS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '적용', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '적용' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      late.release();
      await Promise.resolve();
    });
    await heading('회원 관리');
    // [적용]이 보일 때 위의 회원 수 구역은 이미 그려져 있다
    expect(screen.getByRole('button', { name: '적용' })).toBeDefined();
    expect(screen.getByRole('region', { name: '회원 수' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('부가 정보·통지 구역이 늦게 와도 조치 버튼을 밀지 않게 상세는 첫 응답이 모두 온 뒤 한 번에 보인다', async () => {
    const STATE = 'GET /api/admin/members/2/usage-notice';
    // 부가 정보(가입 항목)와 이용 내역 통지 구역은 따로 와서 조치 구역 위에 붙는다
    const options = heldRoute(signupOptions);
    const state = heldRoute(() =>
      json(200, { memberId: 2, applies: true, refusedAt: null, method: null, receivedOn: null }),
    );
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () => json(200, detail()),
      [OPTIONS]: options.route,
      [STATE]: state.route,
    });
    mountApp(backend.client, '/members/2?tab=actions', member);
    await waitFor(() => {
      expect(backend.count(OPTIONS)).toBe(1);
    });
    await waitFor(() => {
      expect(backend.count(STATE)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '가입 승인', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '가입 승인' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      options.release();
      await Promise.resolve();
    });
    expect(screen.queryByRole('button', { name: '가입 승인' })).toBeNull();
    await act(async () => {
      state.release();
      await Promise.resolve();
    });
    await heading('회원: 이대기');
    // 조치 버튼이 보일 때 다른 탭의 두 구역은 이미 그려져 있다
    expect(screen.getByRole('button', { name: '가입 승인' })).toBeDefined();
    expect(screen.getByRole('region', { name: '부가 정보', hidden: true })).toBeDefined();
    expect(
      screen.getByRole('region', { name: '개인정보 이용·제공 내역 통지', hidden: true }),
    ).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('보호자가 동의한 아동 회원의 상세는 보호자의 요청·이의를 처리하는 순서를 보인다 (제38조 ②)', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () =>
        json(
          200,
          detail({
            status: 'ACTIVE',
            guardian: {
              stage: 'CONSENTED',
              basis: 'signup',
              requestedAt: '2026-11-01T00:00:00Z',
              expiresAt: null,
              consentedAt: '2026-11-01T00:05:00Z',
              provider: 'test',
              statementVersion: '1',
              turned14At: null,
            },
          }),
        ),
      [OPTIONS]: signupOptions,
    });

    mountApp(backend.client, '/members/2?tab=actions', member);
    await heading('회원: 이대기');

    expect(screen.getByText('보호자(법정대리인)가 요청하거나 이의를 제기하면')).toBeDefined();
    expect(screen.getByText(/먼저 요청한 사람이 이 회원의 보호자인지 확인합니다/)).toBeDefined();
  });

  it('승인 대기 회원은 신청이 자동으로 삭제되는 때를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () => json(200, detail()),
      [OPTIONS]: signupOptions,
    });

    mountApp(backend.client, '/members/2?tab=actions', member);
    await heading('회원: 이대기');

    expect(screen.getByText('신청 자동 삭제')).toBeDefined();
    expect(
      screen.getByText(/까지 승인이나 거절을 하지 않으면 가입 신청 정보가 자동으로 삭제됩니다/),
    ).toBeDefined();
  });

  it('만 14세 미만 확인됨: 보호자 동의 기한을 날수로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/1': () =>
        json(
          200,
          detail({
            id: 1,
            nickname: '김회원',
            status: 'ACTIVE',
            extensions: {},
            approvalExpiresAt: null,
            guardianDeadlineMinutes: 3 * 24 * 60,
          }),
        ),
      [OPTIONS]: signupOptions,
    });

    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');
    expect(screen.queryByText('신청 자동 삭제')).toBeNull();
    // 누르기 전에 버튼 옆에서 언제 누르는지와 무엇이 되는지를 알린다
    const button = screen.getByRole('button', { name: '만 14세 미만 확인됨' });
    expect(button.getAttribute('aria-describedby')).toBe(
      screen.getByText(/나이를 속여 가입한 아동임을 알게 됐을 때 누릅니다/).id,
    );
    fireEvent.click(button);
    expect(dialog().getByText(/3일 안에 보호자가 동의하지 않으면/)).toBeDefined();
  });

  it('만 14세 미만 확인됨: 보호자 동의를 받지 않는 사이트는 동의를 기다린다고 하지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () =>
        json(
          200,
          detail({
            status: 'ACTIVE',
            extensions: {},
            approvalExpiresAt: null,
            guardianConsentAvailable: false,
          }),
        ),
      [OPTIONS]: signupOptions,
    });

    mountApp(backend.client, '/members/2?tab=actions', member);
    await heading('회원: 이대기');
    fireEvent.click(screen.getByRole('button', { name: '만 14세 미만 확인됨' }));
    expect(dialog().getByText(/보호자 동의를 받을 수 없으므로, 5일 뒤/)).toBeDefined();
    expect(dialog().queryByText(/보호자 동의의 기한과 방법을 알립니다/)).toBeNull();
  });

  it('정지는 사유가 꼭 있어야 하고, 다른 사람이 먼저 바꿨으면(409) 최신 내용을 다시 불러온다', async () => {
    const GET = 'GET /api/admin/members/1';
    const SUSPEND = 'POST /api/admin/members/1/suspend';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [GET]: () =>
        json(200, detail({ id: 1, nickname: '김회원', status: 'ACTIVE', extensions: {} })),
      [OPTIONS]: signupOptions,
      [SUSPEND]: () => problem(409, 'conflict'),
    });

    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');
    fireEvent.click(screen.getByRole('button', { name: '이용 정지' }));
    fireEvent.click(dialog().getByRole('button', { name: '이용 정지' }));

    // 사유 없이는 보내지 않는다
    expect(
      dialog()
        .getByLabelText(/^사유/, { selector: 'input, textarea' })
        .getAttribute('aria-invalid'),
    ).toBe('true');
    expect(backend.count(SUSPEND)).toBe(0);
    fireEvent.change(dialog().getByLabelText(/^사유/, { selector: 'input, textarea' }), {
      target: { value: ' 이용 수칙 위반 ' },
    });
    fireEvent.click(dialog().getByRole('button', { name: '이용 정지' }));
    // 회원에게 알릴 사유도 꼭 있어야 한다: 이메일로 나간다
    const memberNotice = dialog().getByLabelText(/^회원에게 알릴 사유/, { selector: 'textarea' });
    expect(memberNotice.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(memberNotice);
    expect(backend.count(SUSPEND)).toBe(0);
    // 조항을 확인하는 링크는 적던 글이 남게 새 창으로 연다
    const terms = dialog().getByRole('link', { name: /^시행 중인 이용약관 보기/ });
    expect([terms.getAttribute('href'), terms.getAttribute('target')]).toEqual([
      '/terms',
      '_blank',
    ]);
    fireEvent.change(memberNotice, { target: { value: ' 이용약관 제10조를 어겼습니다. ' } });
    fireEvent.click(dialog().getByRole('button', { name: '이용 정지' }));

    expect((await failure()).getByText(/detail of conflict/)).toBeDefined();
    expect(backend.bodyOf(SUSPEND)).toEqual({
      version: 3,
      reason: '이용 수칙 위반',
      memberNotice: '이용약관 제10조를 어겼습니다.',
    });
    await waitFor(() => {
      expect(backend.count(GET)).toBe(2);
    });
  });

  it('409 뒤 최신 내용을 다시 불러오는 동안 작업 버튼을 쓸 수 없고, 최신 내용이 그려진 뒤에 알리며 최신 버전으로 보낸다', async () => {
    const GET = 'GET /api/admin/members/2';
    const APPROVE = 'POST /api/admin/members/2/approve';
    let reloaded: (response: Response) => void = () => undefined;
    let approvals = 0;
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      // 처음은 바로, 다시 불러오기는 테스트가 풀 때까지 늦춘다. 그사이 다른 사람이 별명을 바꿨다(버전 4)
      [GET]: () =>
        backend.count(GET) === 1
          ? json(200, detail())
          : new Promise<Response>((resolve) => {
              reloaded = resolve;
            }),
      [OPTIONS]: signupOptions,
      [APPROVE]: () =>
        (approvals += 1) === 1
          ? problem(409, 'conflict')
          : json(200, detail({ nickname: '이대기2', status: 'ACTIVE', version: 5 })),
    });

    // 바쁜 브라우저처럼 쿼리 결과가 화면에 닿는 차례(`notifyManager`)를 늦춘다: 그사이 다른 그리기가 먼저 끝난다
    notifyManager.setScheduler((callback) => setTimeout(callback, 30));
    onTestFinished(() => {
      notifyManager.setScheduler((callback) => setTimeout(callback, 0));
    });
    mountApp(backend.client, '/members/2?tab=actions', member);
    await heading('회원: 이대기');
    const approve = () => screen.getByRole('button', { name: '가입 승인' });
    fireEvent.click(approve());
    fireEvent.click(dialog().getByRole('button', { name: '가입 승인' }));

    await waitFor(() => {
      expect(backend.count(GET)).toBe(2);
    });
    // 다시 불러오는 중: 버튼은 쓸 수 없고 눌러도 대화상자가 열리지 않는다. 아직 알리지 않는다
    expect(approve().getAttribute('aria-disabled')).toBe('true');
    expect(screen.getByRole('button', { name: '가입 거절' }).getAttribute('aria-disabled')).toBe(
      'true',
    );
    fireEvent.click(approve());
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByText(/detail of conflict/)).toBeNull();

    reloaded(json(200, detail({ nickname: '이대기2', version: 4 })));
    // 알림이 보일 때는 이미 최신 내용(버전 4)이 그려져 있다
    const conflict = await screen.findByText(/detail of conflict/);
    expect(conflict.textContent).toContain('최신 내용을 다시 불러왔습니다');
    expect(screen.getByRole('heading', { level: 1, name: '회원: 이대기2' })).toBeDefined();
    await waitFor(() => {
      expect(approve().getAttribute('aria-disabled')).toBeNull();
    });

    fireEvent.click(approve());
    fireEvent.click(dialog().getByRole('button', { name: '가입 승인' }));
    expect(await actionFinished('이대기2 님의 가입을 승인했습니다.')).toBeDefined();
    expect(backend.bodyOf(APPROVE)).toEqual({ version: 4 });
  });

  describe('2단계 로그인 비활성화', () => {
    const GET = 'GET /api/admin/members/1';
    const DISABLE = 'POST /api/admin/members/1/two-step/disable';
    const using = (overrides: Partial<MemberDetail> = {}) =>
      detail({
        id: 1,
        nickname: '김회원',
        status: 'ACTIVE',
        extensions: {},
        twoStepEnabledAt: '2026-12-20T03:00:00Z',
        ...overrides,
      });
    const mount = async (member1: MemberDetail) => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, member1),
        [OPTIONS]: signupOptions,
        [DISABLE]: () => json(200, { ...member1, version: 4, twoStepEnabledAt: null }),
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      return backend;
    };
    const fill = () => {
      fireEvent.change(dialog().getByLabelText(/^관리자가 회원 본인을 확인한 방법/), {
        target: { value: ' 방문해 확인함 ' },
      });
      fireEvent.change(dialog().getByLabelText(/^비활성화하는 사유/), {
        target: { value: ' 이메일을 사용할 수 없음 ' },
      });
      fireEvent.click(dialog().getByRole('button', { name: '2단계 로그인 비활성화' }));
    };

    it('본인을 확인한 방법과 사유를 꼭 받아 화면이 보인 버전과 함께 보낸다', async () => {
      const backend = await mount(using());
      fireEvent.click(screen.getByRole('button', { name: '2단계 로그인 비활성화' }));

      expect(dialog().getByText(/다른 사람의 요청을 받고 비활성화하면/)).toBeDefined();
      expect(dialog().getByText(/회원의 이메일로 전달됩니다/)).toBeDefined();
      fireEvent.click(dialog().getByRole('button', { name: '2단계 로그인 비활성화' }));
      const verification = dialog().getByLabelText(/^관리자가 회원 본인을 확인한 방법/);
      expect(document.activeElement).toBe(verification);
      expect(verification.getAttribute('aria-invalid')).toBe('true');
      expect(dialog().getByText('2단계 로그인을 비활성화하는 사유를 입력해 주세요.')).toBeDefined();
      expect(backend.count(DISABLE)).toBe(0);

      fill();
      expect(
        await actionFinished(
          '김회원 님의 2단계 로그인을 비활성화했습니다. 회원에게 이메일로 알렸습니다.',
        ),
      ).toBeDefined();
      expect(backend.bodyOf(DISABLE)).toEqual({
        version: 3,
        verification: '방문해 확인함',
        reason: '이메일을 사용할 수 없음',
      });
      expect(screen.queryByRole('button', { name: '2단계 로그인 비활성화' })).toBeNull();
    });

    it('사유를 입력하다 닫으면 묻는다', async () => {
      await mount(using());
      await expectCloseGuarded({
        name: '2단계 로그인 비활성화',
        open: () => {
          fireEvent.click(screen.getByRole('button', { name: '2단계 로그인 비활성화' }));
        },
        field: (scope) => scope.getByLabelText(/^비활성화하는 사유/),
        value: '이메일을 사용할 수 없음',
      });
    });

    it('백업에서 이메일 주소가 이전 값으로 돌아간 계정이면 이메일을 보내지 않으니 직접 알리라고 한다', async () => {
      await mount(using({ identityCheck: true }));
      fireEvent.click(screen.getByRole('button', { name: '2단계 로그인 비활성화' }));

      expect(dialog().getByText(/회원에게 이메일을 보내지 않습니다/)).toBeDefined();
      fill();
      expect(
        await actionFinished(
          '김회원 님의 2단계 로그인을 비활성화했습니다. 회원에게 이메일을 보내지 않았으니 직접 알려 주세요.',
        ),
      ).toBeDefined();
    });

    it('사용하지 않는 회원에게는 버튼을 보이지 않는다', async () => {
      await mount(using({ twoStepEnabledAt: null }));

      expect(screen.queryByRole('button', { name: '2단계 로그인 비활성화' })).toBeNull();
    });
  });

  describe('약관 재동의 취소', () => {
    const GET = 'GET /api/admin/members/1';
    const CANCEL = 'POST /api/admin/members/1/terms-agreement/cancel';
    const reagreed = (overrides: Partial<MemberDetail> = {}) =>
      detail({
        id: 1,
        nickname: '김회원',
        status: 'ACTIVE',
        extensions: {},
        terms: {
          agreedVersion: 2,
          agreedAt: '2026-12-20T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [{ version: 1, agreedAt: '2026-10-01T00:00:00Z' }],
          currentVersion: 2,
        },
        ...overrides,
      });
    const cancelled = () =>
      reagreed({
        version: 4,
        terms: {
          agreedVersion: 1,
          agreedAt: '2026-10-01T00:00:00Z',
          agreementRequired: true,
          previousAgreements: [],
          currentVersion: 2,
        },
      });
    const openButton = () => screen.getByRole('button', { name: '약관 재동의 취소' });

    it('요청한 사람과 확인한 방법을 꼭 받고, 화면이 보인 버전과 함께 보낸다. 끝나면 버튼이 사라지고 초점은 조치 제목에 있다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, reagreed()),
        [OPTIONS]: signupOptions,
        [CANCEL]: () => json(200, cancelled()),
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      fireEvent.click(openButton());

      expect(dialog().getByText(/버전 2에 한 동의를 취소하고, 전에 동의한 버전 1\(/)).toBeDefined();
      expect(dialog().getByText(/회원의 이메일로 전달됩니다/)).toBeDefined();
      expect(dialog().getByText('닫기', { selector: 'button' })).toBeDefined();
      expect(dialog().queryByRole('button', { name: '취소' })).toBeNull();
      expect(dialog().queryByRole('radio', { checked: true })).toBeNull();
      const submit = () => {
        fireEvent.click(dialog().getByRole('button', { name: '약관 재동의 취소' }));
      };
      submit();
      expect(document.activeElement).toBe(dialog().getByRole('radio', { name: '회원 본인' }));
      expect(dialog().getByText('취소를 요청한 사람을 선택해 주세요.')).toBeDefined();
      fireEvent.click(dialog().getByRole('radio', { name: /^보호자/ }));
      submit();
      const verification = dialog().getByLabelText(/^확인한 방법/, { selector: 'textarea' });
      expect(document.activeElement).toBe(verification);
      expect(verification.getAttribute('aria-invalid')).toBe('true');
      expect(backend.count(CANCEL)).toBe(0);
      fireEvent.change(verification, { target: { value: ' 전화로 확인함 ' } });
      submit();

      expect(
        await actionFinished(
          '김회원 님의 약관 재동의를 취소하고 전에 동의한 버전 1로 되돌렸습니다.',
        ),
      ).toBeDefined();
      expect(backend.bodyOf(CANCEL)).toEqual({
        version: 3,
        agreedVersion: 2,
        termsVersion: 2,
        requestedBy: 'GUARDIAN',
        verification: '전화로 확인함',
      });
      expect(screen.queryByRole('button', { name: '약관 재동의 취소' })).toBeNull();
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '조치' }));
    });

    it('취소를 요청한 사람을 선택하다 닫으면 묻는다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, reagreed()),
        [OPTIONS]: signupOptions,
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      await expectCloseGuarded({
        name: '약관 재동의 취소',
        open: () => {
          fireEvent.click(openButton());
        },
        field: (scope) => scope.getByRole('radio', { name: '회원 본인' }),
        cancel: '닫기',
      });
    });

    it('여러 번 다시 동의했으면 취소할 것을 고르게 하고, 함께 취소되는 것과 돌아갈 버전을 선택지마다 알린다', async () => {
      const twice = reagreed({
        terms: {
          agreedVersion: 3,
          agreedAt: '2027-02-01T00:00:00Z',
          agreementRequired: false,
          previousAgreements: [
            { version: 2, agreedAt: '2026-12-20T00:00:00Z' },
            { version: 1, agreedAt: '2026-10-01T00:00:00Z' },
          ],
          currentVersion: 3,
        },
      });
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, twice),
        [OPTIONS]: signupOptions,
        [CANCEL]: () => json(200, cancelled()),
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      fireEvent.click(openButton());

      // 가입할 때의 동의(버전 1)는 선택지에 없다
      const choices = within(dialog().getByRole('radiogroup', { name: /^취소할 재동의/ }));
      expect(
        choices.getAllByRole('radio').map((radio) => (radio as HTMLInputElement).value),
      ).toEqual(['3', '2']);
      expect(choices.queryByRole('radio', { checked: true })).toBeNull();
      expect(choices.getByText(/^버전 2\(.+ 동의\)로 되돌립니다\.$/)).toBeDefined();
      expect(
        choices.getByText(/^버전 3에 한 동의도 함께 취소하고, 버전 1\(.+ 동의\)로 되돌립니다\.$/),
      ).toBeDefined();
      expect(
        dialog().getByText(/가입할 때 한 동의\(버전 1\)는 여기서 취소하지 않습니다/),
      ).toBeDefined();

      const submit = () => {
        fireEvent.click(dialog().getByRole('button', { name: '약관 재동의 취소' }));
      };
      fireEvent.click(dialog().getByRole('radio', { name: '회원 본인' }));
      fireEvent.change(dialog().getByLabelText(/^확인한 방법/, { selector: 'textarea' }), {
        target: { value: '이메일 회신' },
      });
      submit();
      expect(dialog().getByText('취소할 재동의를 선택해 주세요.')).toBeDefined();
      expect(document.activeElement).toBe(choices.getByRole('radio', { name: /^버전 3/ }));
      expect(backend.count(CANCEL)).toBe(0);
      fireEvent.click(choices.getByRole('radio', { name: /^버전 2/ }));
      submit();
      await actionFinished(/전에 동의한 버전 1로 되돌렸습니다\./);
      expect(backend.bodyOf(CANCEL)).toEqual({
        version: 3,
        agreedVersion: 3,
        termsVersion: 2,
        requestedBy: 'MEMBER',
        verification: '이메일 회신',
      });
    });

    it('확인한 방법에 신분증의 번호가 있어 서버가 거절하면(400) 그 칸에 오류를 보이고 적은 글을 남긴다', async () => {
      const refusal = '번호를 삭제하고 방법만 입력해 주세요.';
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, reagreed()),
        [OPTIONS]: signupOptions,
        [CANCEL]: () =>
          json(400, {
            status: 400,
            code: 'validation',
            errors: [{ field: 'verification', message: refusal }],
          }),
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      fireEvent.click(openButton());
      fireEvent.click(dialog().getByRole('radio', { name: '회원 본인' }));
      const verification = dialog().getByLabelText<HTMLTextAreaElement>(/^확인한 방법/, {
        selector: 'textarea',
      });
      fireEvent.change(verification, { target: { value: '신분증으로 확인' } });
      fireEvent.click(dialog().getByRole('button', { name: '약관 재동의 취소' }));

      expect(await dialog().findByText(refusal)).toBeDefined();
      expect(verification.getAttribute('aria-invalid')).toBe('true');
      expect(document.activeElement).toBe(verification);
      expect(verification.value).toBe('신분증으로 확인');
      expect(backend.count(GET)).toBe(1);
    });

    it('다른 사람이 먼저 취소했으면(409) 대화상자를 닫고 최신 내용을 다시 불러온다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, backend.count(GET) === 1 ? reagreed() : cancelled()),
        [OPTIONS]: signupOptions,
        [CANCEL]: () => problem(409, 'conflict'),
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      fireEvent.click(openButton());
      fireEvent.click(dialog().getByRole('radio', { name: '회원 본인' }));
      fireEvent.change(dialog().getByLabelText(/^확인한 방법/, { selector: 'textarea' }), {
        target: { value: '이메일 회신' },
      });
      fireEvent.click(dialog().getByRole('button', { name: '약관 재동의 취소' }));

      expect((await failure()).getByText(/detail of conflict/)).toBeDefined();
      expect(backend.count(GET)).toBe(2);
      expect(screen.queryByRole('button', { name: '약관 재동의 취소' })).toBeNull();
    });

    it('이메일 주소가 이전 값으로 돌아간 회원이면 메일 대신 직접 알리라고 안내한다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [GET]: () => json(200, reagreed({ identityCheck: true })),
        [OPTIONS]: signupOptions,
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      fireEvent.click(openButton());
      expect(dialog().getByText(/취소한 사실을 직접 알려 주세요/)).toBeDefined();
      expect(dialog().queryByText(/회원의 이메일로 전달됩니다/)).toBeNull();
    });

    it.each([
      { name: '다시 동의한 적이 없으면', me: admin(), terms: cancelled() },
      { name: '수정 권한이 없으면', me: admin({}, ['VIEW']), terms: reagreed() },
    ])('$name 버튼이 없다', async ({ me: viewer, terms }) => {
      const backend = createBackend({
        [ME]: () => json(200, viewer),
        [GET]: () => json(200, terms),
        [OPTIONS]: signupOptions,
      });
      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      expect(screen.queryByRole('button', { name: '약관 재동의 취소' })).toBeNull();
    });
  });

  it('조치 대화상자에 쓰던 사유가 있으면 떠나기 전에 묻고, 비우거나 닫으면 묻지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/1': () =>
        json(200, detail({ id: 1, nickname: '김회원', status: 'ACTIVE', extensions: {} })),
      [OPTIONS]: signupOptions,
    });
    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');
    fireEvent.click(screen.getByRole('button', { name: '이용 정지' }));
    const reason = dialog().getByLabelText(/^사유/, { selector: 'textarea' });
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(reason, { target: { value: '도배' } });
    expect(asksBeforeUnload()).toBe(true);
    // 대화상자를 열어 둔 채 뒤로 가기나 링크로 떠나는 때
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드', hidden: true }));
    expect(
      dialog().getByLabelText<HTMLTextAreaElement>(/^사유/, { selector: 'textarea' }).value,
    ).toBe('도배');
    fireEvent.change(reason, { target: { value: '' } });
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(reason, { target: { value: '도배' } });
    fireEvent.click(dialog().getByRole('button', { name: '취소' }));
    fireEvent.click(dialog().getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(asksBeforeUnload()).toBe(false);
  });

  it('조치의 사유를 입력하다 닫으면 묻는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/1': () =>
        json(200, detail({ id: 1, nickname: '김회원', status: 'ACTIVE', extensions: {} })),
      [OPTIONS]: signupOptions,
    });
    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');
    await expectCloseGuarded({
      name: '이용 정지',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '이용 정지' }));
      },
      field: (scope) => scope.getByLabelText(/^사유/, { selector: 'textarea' }),
      value: '도배',
    });
  });

  it('강제 탈퇴: 글의 처리에는 기본 선택이 없고, 고르지 않으면 보내지 않는다. 끝나면 목록으로 간다', async () => {
    const DELETE = 'DELETE /api/admin/members/1';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/1': () =>
        json(200, detail({ id: 1, nickname: '김회원', status: 'ACTIVE', extensions: {} })),
      [OPTIONS]: signupOptions,
      [DELETE]: () => empty(),
      'GET /api/admin/members?page=1&size=20': () => json(200, page([])),
      'GET /api/admin/members/stats': stats,
    });

    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');
    fireEvent.click(screen.getByRole('button', { name: '강제 탈퇴' }));

    expect(dialog().queryByRole('radio', { checked: true })).toBeNull();
    // 남기기를 고르는 순간에 뒤따를 일을 알린다
    expect(
      dialog()
        .getByRole('radio', { name: /^남깁니다/ })
        .getAttribute('aria-describedby'),
    ).not.toBeNull();
    expect(dialog().getByText(/정보주체 요구 화면에서 관리자가 판단해/)).toBeDefined();
    fireEvent.change(dialog().getByLabelText(/^사유/, { selector: 'input, textarea' }), {
      target: { value: '본인 요청' },
    });
    fireEvent.click(dialog().getByRole('button', { name: '강제 탈퇴' }));
    expect(
      dialog().getByText('이 회원이 작성한 글과 댓글을 남길지 삭제할지 선택해 주세요.'),
    ).toBeDefined();
    expect(backend.count(DELETE)).toBe(0);
    fireEvent.click(dialog().getByRole('radio', { name: /모두 삭제합니다/ }));
    fireEvent.click(dialog().getByRole('button', { name: '강제 탈퇴' }));

    // 정지하지 않은 회원: 약관의 해지 절차를 알리고, 기다리지 않는 사유와 회원에게 알릴 사유를 꼭 받는다
    expect(dialog().getByText(/^이 회원은 정지된 상태가 아닙니다\..*30일 동안/)).toBeDefined();
    const early = dialog().getByLabelText(/^기간이 지나기 전에 처리하는 사유/, {
      selector: 'textarea',
    });
    const memberNotice = dialog().getByLabelText(/^회원에게 알릴 사유/, { selector: 'textarea' });
    expect([early.getAttribute('aria-invalid'), memberNotice.getAttribute('aria-invalid')]).toEqual(
      ['true', 'true'],
    );
    expect(document.activeElement).toBe(early);
    expect(backend.count(DELETE)).toBe(0);
    fireEvent.change(early, { target: { value: '회원이 탈퇴를 요청함' } });
    fireEvent.change(memberNotice, { target: { value: '요청하신 대로 탈퇴 처리했습니다.' } });
    fireEvent.click(dialog().getByRole('button', { name: '강제 탈퇴' }));

    await heading('회원 관리');
    expect(backend.bodyOf(DELETE)).toEqual({
      reason: '본인 요청',
      contentChoice: 'DELETE',
      memberNotice: '요청하신 대로 탈퇴 처리했습니다.',
      earlyReason: '회원이 탈퇴를 요청함',
    });
    expect(
      (await notice()).getByText('김회원 님을 탈퇴시키고 계정 정보를 삭제했습니다.'),
    ).toBeDefined();
  });

  it.each([
    {
      suspendedDays: 29,
      passed: false,
      text: /정지했습니다\. 29일이 지났습니다\. 초안 작성/,
    },
    { suspendedDays: 30, passed: true, text: /정지했습니다\. 30일이 지났습니다\.$/ },
  ])(
    '강제 탈퇴: 정지한 지 $suspendedDays일이면 날수를 보이고, 기간이 지나기 전에만 기다리지 않는 사유를 묻는다',
    async ({ suspendedDays, passed, text }) => {
      const DELETE = 'DELETE /api/admin/members/1';
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/members/1': () =>
          json(
            200,
            detail({
              id: 1,
              nickname: '김회원',
              status: 'SUSPENDED',
              extensions: {},
              suspendedAt: '2026-11-20T00:00:00Z',
              termination: { periodDays: 30, suspendedDays, passed },
            }),
          ),
        [OPTIONS]: signupOptions,
        [DELETE]: () => empty(),
        'GET /api/admin/members?page=1&size=20': () => json(200, page([])),
        'GET /api/admin/members/stats': stats,
      });

      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      fireEvent.click(screen.getByRole('button', { name: '강제 탈퇴' }));
      expect(dialog().getByText(text)).toBeDefined();
      const early = dialog().queryByLabelText(/^기간이 지나기 전에 처리하는 사유/, {
        selector: 'textarea',
      });
      expect(early === null).toBe(passed);
      if (!passed) return;
      fireEvent.click(dialog().getByRole('radio', { name: /모두 삭제합니다/ }));
      fireEvent.change(dialog().getByLabelText(/^사유/, { selector: 'textarea' }), {
        target: { value: '약관 위반' },
      });
      fireEvent.change(dialog().getByLabelText(/^회원에게 알릴 사유/, { selector: 'textarea' }), {
        target: { value: '이용약관 제13조에 따라 해지합니다.' },
      });
      fireEvent.click(dialog().getByRole('button', { name: '강제 탈퇴' }));
      await heading('회원 관리');
      expect(backend.bodyOf(DELETE)).toEqual({
        reason: '약관 위반',
        contentChoice: 'DELETE',
        memberNotice: '이용약관 제13조에 따라 해지합니다.',
      });
    },
  );

  it.each([true, false])(
    '복원 뒤 이메일이 돌아가 정지된 계정(identityCheck %s)에만 본인 확인 뒤 정지를 풀라고 안내한다',
    async (identityCheck) => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/members/1': () =>
          json(
            200,
            detail({
              id: 1,
              nickname: '김회원',
              status: 'SUSPENDED',
              extensions: {},
              suspendedAt: '2026-11-20T00:00:00Z',
              identityCheck,
              termination: { periodDays: 30, suspendedDays: 1, passed: false },
            }),
          ),
        [OPTIONS]: signupOptions,
      });

      mountApp(backend.client, '/members/1?tab=actions', member);
      await heading('회원: 김회원');
      expect(screen.queryAllByText(/본인임을 확인한 뒤 정지를 해제해 주세요/)).toHaveLength(
        identityCheck ? 1 : 0,
      );
    },
  );

  it('강제 탈퇴: 대화상자를 연 사이 기간이 지났으면(400) 다시 읽어 묻는 칸을 맞추고, 적은 글은 남긴다', async () => {
    const GET = 'GET /api/admin/members/1';
    const DELETE = 'DELETE /api/admin/members/1';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [GET]: () => {
        const passed = backend.count(GET) > 1;
        return json(
          200,
          detail({
            id: 1,
            nickname: '김회원',
            status: 'SUSPENDED',
            extensions: {},
            suspendedAt: '2026-11-20T00:00:00Z',
            termination: { periodDays: 30, suspendedDays: passed ? 30 : 29, passed },
          }),
        );
      },
      [OPTIONS]: signupOptions,
      [DELETE]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'earlyReason', message: '사유가 필요하지 않습니다.' }],
        }),
    });

    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');
    fireEvent.click(screen.getByRole('button', { name: '강제 탈퇴' }));
    fireEvent.click(dialog().getByRole('radio', { name: /모두 삭제합니다/ }));
    for (const label of [/^사유/, /^회원에게 알릴 사유/, /^기간이 지나기 전에 처리하는 사유/]) {
      fireEvent.change(dialog().getByLabelText(label, { selector: 'textarea' }), {
        target: { value: '적은 글' },
      });
    }
    fireEvent.click(dialog().getByRole('button', { name: '강제 탈퇴' }));

    await waitFor(() => {
      expect(screen.queryByLabelText(/^기간이 지나기 전에 처리하는 사유/)).toBeNull();
    });
    expect(screen.getByLabelText(/^회원에게 알릴 사유/, { selector: 'textarea' })).toHaveProperty(
      'value',
      '적은 글',
    );
  });

  it('정지 중인 회원: 이의의 결과를 알리는 방법과 정지 사유가 있는 감사 로그로 잇고, 해제하면 이메일이 간다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, { ...admin(), superAdmin: true }),
      'GET /api/admin/members/1': () =>
        json(200, detail({ id: 1, nickname: '김회원', status: 'SUSPENDED', extensions: {} })),
      [OPTIONS]: signupOptions,
    });
    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');

    expect(screen.getByText(/이의를 받아들이지 않으면 그 결과를 .*직접 알려 주세요/)).toBeDefined();
    expect(
      screen
        .getByRole('link', { name: '감사 로그에서 정지한 사유 보기' })
        .getAttribute('href')
        ?.replace(/^.*\/audit-logs/, ''),
    ).toBe('?targetType=member&targetId=1&action=member.suspend');
    fireEvent.click(screen.getByRole('button', { name: '정지 해제' }));
    expect(
      dialog().getByText(/다시 로그인할 수 있다는 이메일이 회원에게 전달됩니다/),
    ).toBeDefined();
  });

  it('본인 확인이 필요한 정지: 해제해도 이메일이 가지 않으니 직접 알리라고 한다. 최고관리자가 아니면 감사 로그의 링크가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/1': () =>
        json(
          200,
          detail({
            id: 1,
            nickname: '김회원',
            status: 'SUSPENDED',
            identityCheck: true,
            extensions: {},
          }),
        ),
      [OPTIONS]: signupOptions,
    });
    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');

    expect(screen.queryByRole('link', { name: '감사 로그에서 정지한 사유 보기' })).toBeNull();
    expect(screen.getByText(/최고관리자에게 확인을 요청해 주세요/)).toBeDefined();
    expect(screen.queryByText(/이의를 받아들이지 않으면/)).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '정지 해제' }));
    expect(dialog().getByText(/이메일을 보내지 않습니다\. .*직접 알려 주세요/)).toBeDefined();
  });

  it('메일 발송 한도 초기화: 사유가 없으면 보내지 않고, 보내면 주소와 사유가 가고 알린다', async () => {
    const RESET = 'POST /api/admin/members/mail-limits/reset';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [STATS]: stats,
      'GET /api/admin/members?page=1&size=20': () => json(200, page([])),
      [RESET]: () => empty(),
    });

    mountApp(backend.client, '/members', member);
    await screen.findByRole('button', { name: '이메일 발송 한도 초기화' });
    const section = openDialog('이메일 발송 한도 초기화');
    fireEvent.change(section.getByLabelText(/이메일/, { selector: 'input, textarea' }), {
      target: { value: 'try@example.com' },
    });
    fireEvent.click(section.getByRole('button', { name: '이 주소의 발송 한도 초기화' }));
    expect(await section.findByText('사유를 입력해 주세요.')).toBeDefined();
    expect(backend.count(RESET)).toBe(0);

    fireEvent.change(section.getByLabelText(/사유/), { target: { value: '전화로 본인 확인' } });
    fireEvent.click(section.getByRole('button', { name: '이 주소의 발송 한도 초기화' }));

    expect(
      await actionFinished('try@example.com의 이메일 발송 한도를 초기화했습니다.'),
    ).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(backend.bodyOf(RESET)).toEqual({ email: 'try@example.com', reason: '전화로 본인 확인' });
  });

  it('메일 발송 한도 초기화는 회원 메뉴의 UPDATE가 있어야 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin({}, ['VIEW'])),
      [STATS]: stats,
      'GET /api/admin/members?page=1&size=20': () => json(200, page([])),
    });

    mountApp(backend.client, '/members', member);
    await heading('회원 관리');

    expect(screen.queryByRole('button', { name: '이메일 발송 한도 초기화' })).toBeNull();
  });

  it('권한: 조회만 있으면 조치 구역이 없고, 초대 화면에 보내기 폼이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin({}, ['VIEW'])),
      'GET /api/admin/members/1': () =>
        json(200, detail({ id: 1, nickname: '김회원', status: 'ACTIVE', extensions: {} })),
      [OPTIONS]: signupOptions,
    });

    mountApp(backend.client, '/members/1?tab=actions', member);
    await heading('회원: 김회원');

    expect(screen.queryByRole('region', { name: '조치' })).toBeNull();
    expect(screen.queryByRole('button', { name: '강제 탈퇴' })).toBeNull();
  });

  it('초대: 가입 방식이 초대가 아니면(409) 서버의 글을 대화상자 안에 보이고, 취소는 확인을 거친다', async () => {
    const INVITES = 'GET /api/admin/members/invites';
    const SEND = 'POST /api/admin/members/invites';
    const CANCEL = 'DELETE /api/admin/members/invites/7';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [INVITES]: () =>
        json(200, [
          {
            id: 7,
            maskedEmail: 'gu***@example.com',
            locale: 'ko',
            createdAt: '2026-11-20T00:00:00Z',
            expiresAt: '2026-11-27T00:00:00Z',
          },
        ]),
      [SEND]: () => problem(409, 'conflict'),
      [CANCEL]: refusedFirst(() => empty()),
      [OPTIONS]: () => json(200, { signupMode: 'INVITE', consents: [], extensions: [] }),
    });

    mountApp(backend.client, '/members/invites', member);
    await heading('회원 초대');

    await screen.findByRole('button', { name: '초대 보내기' });
    const form = openDialog('초대 보내기');
    fireEvent.click(form.getByRole('button', { name: '초대 이메일 보내기' }));
    expect(screen.getByLabelText(/^이메일(?! 언어)/).getAttribute('aria-invalid')).toBe('true');
    fireEvent.change(screen.getByLabelText(/^이메일(?! 언어)/), {
      target: { value: 'new@example.com' },
    });
    chooseOption(screen.getByRole('combobox', { name: '이메일 언어' }), 'en');
    fireEvent.click(screen.getByRole('button', { name: '초대 이메일 보내기' }));
    expect(await form.findByText('detail of conflict')).toBeDefined();
    expect(backend.bodyOf(SEND)).toEqual({ email: 'new@example.com', locale: 'en' });
    fireEvent.click(form.getByRole('button', { name: '취소' }));
    fireEvent.click(form.getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(screen.queryByRole('dialog')).toBeNull();

    fireEvent.click(await screen.findByRole('button', { name: 'gu***@example.com 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '초대 취소' }));
    // 가린 이메일이 같은 다른 초대와 구분하게 보낸 때를 함께 알린다
    expect(screen.getByRole('alertdialog').textContent).toMatch(/2026.+11.+20.+gu\*\*\*@/);
    expect(
      within(screen.getByRole('alertdialog'))
        .getAllByRole('button')
        .map((button) => button.textContent),
    ).toEqual(['닫기', '초대 취소']);
    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: '초대 취소' }),
    );
    await retryInDialog('초대 취소');
    expect((await notice()).getByText('gu***@example.com의 초대를 취소했습니다.')).toBeDefined();
    expect(backend.count(CANCEL)).toBe(2);
  });
});

describe('초대 화면과 가입 방식', () => {
  const INVITES = 'GET /api/admin/members/invites';
  const invites = () =>
    json(200, [
      {
        id: 7,
        maskedEmail: 'gu***@example.com',
        locale: 'ko',
        createdAt: '2026-11-20T00:00:00Z',
        expiresAt: '2026-11-27T00:00:00Z',
      },
    ]);

  it('가입 방식이 초대가 아니면 [초대 보내기] 대신 보낼 수 없는 까닭을 알리고, 앞서 보낸 초대는 그대로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [INVITES]: invites,
      [OPTIONS]: signupOptions,
    });

    mountApp(backend.client, '/members/invites', member);
    await heading('회원 초대');

    expect(
      await screen.findByText(
        /이 사이트의 가입 방식은 초대가 아니어서 초대 이메일을 보낼 수 없습니다\./,
      ),
    ).toBeDefined();
    expect(screen.queryByRole('button', { name: '초대 보내기' })).toBeNull();
    expect(screen.queryByRole('textbox')).toBeNull();
    expect(screen.getByText('gu***@example.com')).toBeDefined();
  });

  it('이메일 언어는 언어 코드가 아니라 언어의 이름으로 고른다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [INVITES]: invites,
      [OPTIONS]: () => json(200, { signupMode: 'INVITE', consents: [], extensions: [] }),
    });

    mountApp(backend.client, '/members/invites', member);
    await screen.findByRole('button', { name: '초대 보내기' });
    const select = openDialog('초대 보내기').getByRole('combobox', { name: '이메일 언어' });
    fireEvent.click(select);

    expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
      '한국어',
      '영어',
    ]);
  });
});

describe('신고 처리', () => {
  /** [조치 입력]을 눌러 조치 대화상자를 연다 */
  const openHandle = () => {
    fireEvent.click(screen.getByRole('button', { name: '조치 입력' }));
    return within(screen.getByRole('dialog', { name: '조치' }));
  };

  const report = (overrides: Partial<AdminReport> = {}): AdminReport => ({
    id: 4,
    targetType: 'member-post',
    targetTypeName: '회원 글',
    targetTitle: '견본 글의 제목',
    targetTitleHidden: null,
    targetPreview: null,
    targetId: 12,
    reason: 'RIGHTS_INFRINGEMENT',
    detail: '제 사진입니다.',
    reporter: 'MEMBER',
    status: 'OPEN',
    autoBlocked: false,
    autoBlockSkipped: null,
    measureUntil: null,
    handledByName: null,
    handledAt: null,
    handleNote: null,
    createdAt: '2026-11-27T00:00:00Z',
    maxMeasureDays: 30,
    illegalKinds: [],
    illegalFilming: false,
    illegalMarkedAt: null,
    agencyName: null,
    agencyChannel: null,
    location: null,
    measureStartedAt: null,
    measureLimit: null,
    formal: false,
    formalWithoutReview: false,
    reporterContact: false,
    review: null,
    notice: null,
    deletion: null,
    investigatorReport: null,
    authorHideNotice: null,
    authorReleaseNotice: null,
    applicantNoticeRequired: false,
    applicantNotice: null,
    alertOnReceiptReason: null,
    objectionStatus: null,
    objection: null,
    confirmNotIllegal: null,
    legalRequestId: null,
    blockedByOther: false,
    targetVisible: null,
    history: [],
    version: 0,
    ...overrides,
  });

  it('지금 상태에서 할 수 있는 조치만 고르게 한다', () => {
    expect(reportActions(report({ status: 'OPEN' }), true)).toEqual([
      'TEMPORARY_BLOCK',
      'REMOVE',
      'DISMISS',
      'REVIEW_REQUEST',
    ]);
    expect(reportActions(report({ status: 'BLOCKED' }), true)).toEqual([
      'RESTORE',
      'TEMPORARY_BLOCK',
      'REMOVE',
      'REVIEW_REQUEST',
    ]);
    expect(reportActions(report({ status: 'REMOVED' }), true)).toEqual([]);
    expect(reportActions(report({ status: 'DISMISSED' }), true)).toEqual([]);
    expect(reportActions(report({ status: 'RESTORED' }), true)).toEqual([]);
  });

  it.each([
    {
      name: '알렸으면 알렸다고 보인다',
      over: { status: 'BLOCKED', authorHideNotice: 'SENT' } as const,
      shown: ['글을 숨김 처리한 사실을 작성자에게 이메일로 알렸습니다.'],
    },
    {
      name: '주소가 없으면 알리지 못했다고 보인다',
      over: {
        status: 'RESTORED',
        authorHideNotice: 'NO_ADDRESS',
        authorReleaseNotice: 'NO_ADDRESS',
      } as const,
      shown: [
        '작성자의 이메일 주소가 없어 글을 숨김 처리한 사실을 알리지 못했습니다.',
        '작성자의 이메일 주소가 없어 해제한 사실을 알리지 못했습니다.',
      ],
    },
    {
      name: '알리지 않았으면 이유와 함께 보인다',
      over: {
        status: 'RESTORED',
        authorHideNotice: 'NOT_SENT',
        authorReleaseNotice: 'NOT_SENT',
      } as const,
      shown: [/이미 숨김 처리되어 있던 글이거나/, /글을 숨김 처리한 사실을 알린 적이 없거나/],
    },
  ])('가리거나 해제한 사실을 작성자에게: $name', async ({ over, shown }) => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report(over)),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    expect(screen.getByText('작성자에게 알림')).toBeDefined();
    for (const text of shown) {
      expect(screen.getByText(text)).toBeDefined();
    }
  });

  it('가리지 않은 신고에는 작성자에게 알림 줄이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report()),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    expect(screen.queryByText('작성자에게 알림')).toBeNull();
  });

  it('기관 요청이 만든 신고 행은 조치 대신 안내와 그 요청의 링크를 보인다', async () => {
    const legal = report({ status: 'BLOCKED', legalRequestId: 9 });
    expect(reportActions(legal, true)).toEqual([]);
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, legal),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText(/이 화면에서는 풀거나 삭제할 수 없고/)).toBeDefined();
    expect(screen.getByRole('link', { name: '기관 요청 9번 열기' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '조치 저장' })).toBeNull();
    expect(screen.queryByRole('radio', { name: '숨김 처리 해제' })).toBeNull();
  });

  it('법적 안내가 늦게 와도 조치 버튼을 밀지 않게 구역의 첫 응답이 모두 온 뒤 한 번에 보인다', async () => {
    const NOTICES = 'GET /api/admin/legal-profile/notices';
    // 정식 신고서면 법적 안내(임시조치 의무)가 신고 내용 구역 끝, 조치 폼 위에 붙는다
    const notices = heldRoute(() =>
      json(200, {
        sensitive: false,
        provider: true,
        childProtectionReporter: false,
      }),
    );
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ formal: true, reporterContact: true })),
      [NOTICES]: notices.route,
    });
    mountApp(backend.client, '/reports/4', moderation);
    await waitFor(() => {
      expect(backend.count(NOTICES)).toBeGreaterThan(0);
    });
    // 안내의 응답을 붙잡은 동안 조치 버튼은 그려졌지만 감춰져 있고, 불러오는 중만 보인다
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '조치 입력', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '조치 입력' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      notices.release();
      await Promise.resolve();
    });
    await heading('신고: 회원 글 12번');
    // 버튼이 보일 때 위의 안내는 이미 그려져 있다
    expect(screen.getByRole('button', { name: '조치 입력' })).toBeDefined();
    expect(screen.getByText('임시조치는 이 사이트 운영 주체의 법적 의무입니다.')).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it.each([
    [
      '비회원이 연락처 없이 낸 신고',
      {},
      /^신고한 사람이 연락처를 남기지 않아 신고한 사람에게는 이메일로 알릴 수 없습니다\..* 이메일 주소가 없는 작성자에게는 알릴 수 없습니다\./,
      {
        임시조치: '작성자에게 이메일로 알립니다.',
        삭제: '작성자에게 이메일로 알립니다.',
        '조치하지 않음': '작성자에게는 신고가 있었다는 사실을 알리지 않습니다.',
      },
    ],
    [
      '연락처를 남긴 신고',
      { reporterContact: true },
      /^이메일로 알리는 사람은 조치마다 다르며/,
      {
        임시조치: '작성자와 신고한 사람에게 이메일로 알립니다.',
        삭제: '작성자와 신고한 사람에게 이메일로 알립니다.',
        '조치하지 않음':
          '신고한 사람에게만 이메일로 알리고, 작성자에게는 신고가 있었다는 사실을 알리지 않습니다.',
      },
    ],
    [
      '가린 글(다시 공개는 알린 작성자에게만)',
      { reporterContact: true, status: 'BLOCKED' as const },
      /^이메일로 알리는 사람은 조치마다 다르며/,
      {
        '임시조치 해제':
          '신고한 사람에게 이메일로 알립니다. 작성자에게는 글을 숨김 처리했을 때 이메일로 알린 경우에만 다시 공개한 사실을 이메일로 알립니다.',
      },
    ],
  ])('조치마다 실제로 이메일로 알리는 사람만 적는다: %s', async (_name, patch, common, told) => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ reporter: 'GUEST', ...patch })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    openHandle();
    expect(screen.getByText(common)).toBeDefined();
    for (const [action, who] of Object.entries(told)) {
      const radio = screen.getByRole('radio', { name: action });
      const help = document.getElementById(radio.getAttribute('aria-describedby') ?? '');
      expect(help?.textContent.endsWith(` ${who}`)).toBe(true);
    }
  });

  it('처리해 버전이 바뀌어 상세를 새로 만들어도 다시 감추지 않는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report()),
      [HANDLE]: () =>
        json(200, report({ status: 'REMOVED', version: 1, handledAt: '2026-11-28T00:00:00Z' })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const loading = watchLoading();

    openHandle();
    fireEvent.click(screen.getByRole('radio', { name: /^삭제/ }));
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '확인함' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog', { name: '게시물 삭제' })).getByRole('button', {
        name: '게시물 삭제',
      }),
    );
    await waitFor(() => {
      expect(screen.getByRole('region', { name: '처리 기록' })).toBeDefined();
    });
    // 새 버전의 상세(`key={version}`)가 그려지는 동안 불러오는 중으로 바뀌지 않았다: 문서가 짧아져 스크롤이 잘리지 않는다
    expect(loading.stop()).toBe(false);
    expect(screen.getByRole('heading', { level: 1, name: '신고: 회원 글 12번' })).toBeDefined();
  });

  it('보관 햇수가 늦게 와도 설명이 늘어 필터 폼을 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const RETENTION = 'GET /api/admin/reports/retention';
    const retention = heldRoute(() => json(200, { years: 3, illegalFilmingYears: 3 }));
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports?page=1&size=20': () =>
        json(200, { items: [report()], page: 1, size: 20, totalItems: 1, totalPages: 1 }),
      [RETENTION]: retention.route,
    });
    mountApp(backend.client, '/reports', moderation);
    await waitFor(() => {
      expect(backend.count(RETENTION)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '적용', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '적용' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      retention.release();
      await Promise.resolve();
    });
    await heading('신고 처리');
    expect(screen.getByRole('button', { name: '적용' })).toBeDefined();
    expect(screen.getByText(/3년이 지나면 자동으로 파기됩니다/)).toBeDefined();
  });

  it('다른 신고나 기관 요청이 같은 글을 막고 있으면 해제해도 가려진 채라고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(200, report({ status: 'RESTORED', blockedByOther: true })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText(/다른 신고나 기관 요청이 같은 글을 아직 차단하고 있어/)).toBeDefined();
  });

  it('불법촬영물 사유는 임시조치 대신 심의 요청을 고르고, 심의 중에는 결과 적기와 삭제만 고른다', () => {
    const illegal = {
      reason: 'ILLEGAL_FILMING' as const,
      illegalFilming: true,
      illegalKinds: ['NONCONSENSUAL_FILMING' as const],
    };
    expect(reportActions(report({ ...illegal, status: 'BLOCKED' }), true)).toEqual([
      'REMOVE',
      'REVIEW_REQUEST',
      'RESTORE',
    ]);
    expect(
      reportActions(
        report({
          ...illegal,
          status: 'BLOCKED',
          review: { requestedOn: '2026-11-28', repliedOn: null, result: null, reason: null },
        }),
        true,
      ),
    ).toEqual(['REVIEW_RESULT', 'REMOVE']);
    expect(reportActions(report({ ...illegal, status: 'OPEN' }), true)).toEqual([
      'BLOCK',
      'REVIEW_REQUEST',
      'REMOVE',
      'DISMISS',
    ]);
  });

  it('심의를 요청할 수 없는 사이트에서는 심의 요청이 빠지고 직접 정한다. 이미 심의 중인 신고는 결과를 적어 마칠 수 있다', () => {
    const illegal = { reason: 'ILLEGAL_FILMING' as const, illegalFilming: true };
    expect(reportActions(report({ status: 'OPEN' }), false)).toEqual([
      'TEMPORARY_BLOCK',
      'REMOVE',
      'DISMISS',
    ]);
    expect(reportActions(report({ status: 'BLOCKED' }), false)).toEqual([
      'RESTORE',
      'TEMPORARY_BLOCK',
      'REMOVE',
    ]);
    // 접수하면서 가리지 않은 불법촬영물 신고(상한을 넘은 신고 등)는 판단할 때까지 가려 둘 수 있다
    expect(reportActions(report({ ...illegal, status: 'OPEN' }), false)).toEqual([
      'BLOCK',
      'REMOVE',
      'DISMISS',
    ]);
    expect(reportActions(report({ ...illegal, status: 'BLOCKED' }), false)).toEqual([
      'REMOVE',
      'RESTORE',
    ]);
    const pending = { requestedOn: '2026-11-28', repliedOn: null, result: null, reason: null };
    expect(
      reportActions(report({ ...illegal, status: 'BLOCKED', review: pending }), false),
    ).toEqual(['REVIEW_RESULT', 'REMOVE']);
  });

  /** 사이트의 판단. 심의 요청은 부가통신사업자만 한다 */
  const legalNotices = (illegalFilmingReview: boolean) => () =>
    json(200, {
      sensitive: false,
      provider: false,
      childProtectionReporter: false,
      preventiveMeasureDuty: false,
      illegalFilmingReview,
    });
  const NOTICES = 'GET /api/admin/legal-profile/notices';
  const filming = (overrides: Partial<AdminReport> = {}) =>
    report({
      reason: 'ILLEGAL_FILMING',
      illegalFilming: true,
      illegalKinds: ['NONCONSENSUAL_FILMING'],
      status: 'BLOCKED',
      ...overrides,
    });
  const pendingReview = {
    requestedOn: '2026-11-28',
    repliedOn: null,
    result: null,
    reason: null,
  };

  it('심의를 요청할 수 없는 사이트의 불법촬영물 신고는 직접 확인해 정하라고 안내하고 심의를 말하지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, filming()),
      [NOTICES]: legalNotices(false),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    await waitFor(() => {
      expect(backend.count(NOTICES)).toBeGreaterThan(0);
    });
    const section = within(screen.getByRole('region', { name: '조치' }));
    expect(section.getByText(/글을 직접 확인해 불법촬영물등이면 바로 삭제합니다/)).toBeDefined();
    expect(section.getByText(/계속 숨김 상태로 둔 채 더 확인해 주세요/)).toBeDefined();
    const form = openHandle();
    expect(form.getAllByRole('radio').map((radio) => radio.getAttribute('value'))).toEqual([
      'REMOVE',
      'RESTORE',
    ]);
    expect(screen.getByRole('dialog', { name: '조치' }).textContent).not.toContain('심의');
    expect(screen.getByRole('region', { name: '조치', hidden: true }).textContent).not.toContain(
      '심의',
    );
  });

  it('답이 바뀌기 전에 심의를 요청한 신고는 결과를 입력해 마칠 수 있다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, filming({ review: pendingReview })),
      [NOTICES]: legalNotices(false),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(
      await screen.findByText(/이미 요청한 심의의 결과는 받는 대로 입력해 처리를 마칠 수 있습니다/),
    ).toBeDefined();
    expect(openHandle().getByRole('radio', { name: /^심의 결과 입력/ })).toBeDefined();
  });

  it('심의 요청을 고르면 준비할 것과 위원회의 요청 화면을 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, filming()),
      [NOTICES]: legalNotices(true),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    fireEvent.click(await openHandle().findByRole('radio', { name: /^심의 요청함/ }));
    expect(screen.getByText(/글의 주소와 글 화면을 캡처한 파일을 준비해 주세요/)).toBeDefined();
    expect(
      screen.getByRole('link', { name: /^디지털성범죄정보 심의요청/ }).getAttribute('href'),
    ).toBe('https://report.kocsc.or.kr/report/digitalSexualAssaultCp');
    expect(screen.queryByText(/신고서의 정보를 위원회에 보내지 않는다고 안내했습니다/)).toBeNull();
  });

  it('위원회에 보내지 않는다는 안내를 받고 낸 정식 신고면, 심의 요청을 고를 때 신고인의 정보를 보내지 말라고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(200, filming({ formal: true, formalWithoutReview: true, reporterContact: true })),
      [NOTICES]: legalNotices(true),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    fireEvent.click(await openHandle().findByRole('radio', { name: /^심의 요청함/ }));
    expect(
      screen.getByText(/신고인의 이름, 연락처, 생년월일을 위원회에 보내지 마세요/),
    ).toBeDefined();
  });

  it('접수하면서 가리지 않은 불법촬영물 신고는 판단할 때까지 가린다: 되돌릴 수 있어 확인을 거치지 않는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, filming({ status: 'OPEN' })),
      [NOTICES]: legalNotices(false),
      [HANDLE]: () =>
        json(
          200,
          filming({
            version: 1,
            handledByName: '김관리',
            handledAt: '2026-11-30T00:00:00Z',
            handleNote: '확인 중',
          }),
        ),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    openHandle();
    fireEvent.click(screen.getByRole('radio', { name: /^판단할 때까지 숨김 처리/ }));
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '확인 중' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    expect(await screen.findByText(/^글을 숨김 처리했습니다/)).toBeDefined();
    expect(backend.bodyOf(HANDLE)).toEqual({ action: 'BLOCK', note: '확인 중', version: 0 });
  });

  it('위원회가 심의하지 않았으면 알려 온 사유를 꼭 받아 보내고, 글은 지우지 않으므로 확인을 거치지 않는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const reason = '글을 확인할 수 있는 자료가 없음';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, filming({ review: pendingReview })),
      [NOTICES]: legalNotices(true),
      [HANDLE]: () =>
        json(
          200,
          filming({
            version: 1,
            handledByName: '김관리',
            handledAt: '2026-11-30T00:00:00Z',
            handleNote: '통보받음',
            review: { ...pendingReview, repliedOn: '2026-11-30', result: 'NOT_REVIEWED', reason },
          }),
        ),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    openHandle();
    fireEvent.click(screen.getByRole('radio', { name: /^심의 결과 입력/ }));
    fireEvent.click(screen.getByRole('radio', { name: /^심의하지 않음/ }));
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '통보받음' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    const field = screen.getByRole('textbox', { name: /^심의하지 않은 사유/ });
    expect(screen.getByText('위원회가 알려 온 사유를 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(field);
    expect(backend.count(HANDLE)).toBe(0);

    fireEvent.change(field, { target: { value: reason } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    await waitFor(() => {
      expect(backend.count(HANDLE)).toBe(1);
    });
    expect(backend.bodyOf(HANDLE)).toMatchObject({
      action: 'REVIEW_RESULT',
      reviewResult: 'NOT_REVIEWED',
      reviewReason: reason,
    });
    expect(await screen.findByText(/심의하지 않는다는 통보와 사유를 기록했습니다/)).toBeDefined();
    const review = within(screen.getByRole('region', { name: '심의' }));
    expect(review.getByText(reason)).toBeDefined();
    // 결과를 받은 뒤에는 심의를 다시 요청하라고 안내하지 않는다
    expect(screen.getByText(/판단이 어려우면 서둘러 해제하지 말고/)).toBeDefined();
    expect(screen.queryByText(/심의를 요청하고 그동안 숨김 처리를 유지해 주세요/)).toBeNull();
  });

  it('"보존 중인 신고만"을 골라 적용하면 삭제 요청으로 내용을 잠가 둔 신고만 다시 불러오고 "보존 중"으로 표시한다', async () => {
    const HELD_LIST = 'GET /api/admin/reports?page=1&size=20&held=true';
    const deletion = { requestedAt: '2026-11-20T00:00:00Z', cause: 'CONTENT_PURGE' as const };
    const list = (items: AdminReport[]) =>
      json(200, { items, page: 1, size: 20, totalItems: items.length, totalPages: 1 });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports?page=1&size=20': () => list([report(), report({ id: 5, deletion })]),
      [HELD_LIST]: () => list([report({ id: 5, deletion })]),
    });

    mountApp(backend.client, '/reports', moderation);
    await heading('신고 처리');
    expect(screen.getAllByText('보존 중')).toHaveLength(1);
    fireEvent.click(
      screen.getByRole('checkbox', { name: '삭제 요청으로 내용을 보존 중인 신고만' }),
    );
    fireEvent.click(screen.getByRole('button', { name: '적용' }));

    await waitFor(() => {
      expect(backend.count(HELD_LIST)).toBe(1);
    });
    await waitFor(() => {
      expect(screen.getAllByRole('rowheader')).toHaveLength(1);
    });
  });

  describe('결과 통지 기한을 넘긴 신고', () => {
    const formalNotice = (overrides: Partial<NonNullable<AdminReport['notice']>> = {}) => ({
      dueOn: '2026-12-01',
      extendedUntil: null,
      extensionReason: null,
      notifiedAt: null,
      extensionLimited: false,
      overdue: true,
      overdueDays: 3,
      ...overrides,
    });
    const formalReport = (notice: NonNullable<AdminReport['notice']>, id = 4) =>
      report({
        id,
        reason: 'ILLEGAL_FILMING',
        illegalFilming: true,
        illegalKinds: ['NONCONSENSUAL_FILMING'],
        status: 'BLOCKED',
        formal: true,
        notice,
      });
    const list = (items: AdminReport[]) =>
      json(200, { items, page: 1, size: 20, totalItems: items.length, totalPages: 1 });

    it('사전조치의무사업자의 사이트는 목록의 상태 칸에 "법정 기한을 넘김"을 넘긴 날수·기한 날짜와 함께 글로 보인다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports?page=1&size=20': () =>
          list([formalReport(formalNotice({ extensionLimited: true }))]),
      });

      mountApp(backend.client, '/reports', moderation);
      await heading('신고 처리');

      const cell = screen.getByRole('cell', { name: /법정 기한을 넘김/ });
      expect(cell.textContent).toMatch(
        /법정 기한을 넘김: 3일 지남\(결과 통지 기한 2026\. 12\. 1\.\)/,
      );
    });

    it('사전조치의무사업자가 아니거나 모르는 사이트는 "법정"을 빼고 "기한을 넘김"으로 보인다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports?page=1&size=20': () => list([formalReport(formalNotice())]),
      });

      mountApp(backend.client, '/reports', moderation);
      await heading('신고 처리');

      expect(screen.getByText(/^기한을 넘김: 3일 지남/)).toBeDefined();
      expect(screen.queryByText(/법정 기한을 넘김/)).toBeNull();
    });

    it('연장한 기한을 넘겼으면 연장한 날을 기한으로 보인다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports/4': () =>
          json(
            200,
            formalReport(
              formalNotice({
                extendedUntil: '2026-12-08',
                extensionReason: '심의 회신을 기다림',
                extensionLimited: true,
                overdueDays: 1,
              }),
            ),
          ),
      });

      mountApp(backend.client, '/reports/4', moderation);
      await heading('신고: 회원 글 12번');

      const section = within(screen.getByRole('region', { name: '처리 결과 통지' }));
      expect(
        section.getByText(/법정 기한을 넘김: 1일 지남\(결과 통지 기한 2026\. 12\. 8\.\)/),
      ).toBeDefined();
    });

    it('기한을 넘기지 않았거나 이미 결과를 알렸으면 상세 화면에 표시하지 않는다', async () => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports/4': () =>
          json(
            200,
            formalReport(
              formalNotice({ notifiedAt: '2026-12-04T01:00:00Z', overdue: false, overdueDays: 0 }),
            ),
          ),
      });

      mountApp(backend.client, '/reports/4', moderation);
      await heading('신고: 회원 글 12번');

      expect(screen.queryByText(/기한을 넘김/)).toBeNull();
    });

    it('"기한을 넘긴 신고만"을 골라 적용하면 서버에 overdue=true로 다시 묻는다(브라우저 시계로 거르지 않는다)', async () => {
      const OVERDUE_LIST = 'GET /api/admin/reports?page=1&size=20&overdue=true';
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports?page=1&size=20': () =>
          list([report(), formalReport(formalNotice(), 5)]),
        [OVERDUE_LIST]: () => list([formalReport(formalNotice(), 5)]),
      });

      mountApp(backend.client, '/reports', moderation);
      await heading('신고 처리');
      fireEvent.click(screen.getByRole('checkbox', { name: '결과 통지 기한을 넘긴 신고만' }));
      fireEvent.click(screen.getByRole('button', { name: '적용' }));

      await waitFor(() => {
        expect(backend.count(OVERDUE_LIST)).toBe(1);
      });
      await waitFor(() => {
        expect(screen.getAllByRole('rowheader')).toHaveLength(1);
      });
    });
  });

  it('개인 요청을 고르면 기관 이름 칸이 사라지고 개인 요청의 경로만 고르며, 요청인 정보를 적지 말라는 안내가 보인다', async () => {
    const AGENCY = 'POST /api/admin/reports/agency';
    const SEARCH = `GET /api/admin/reports/targets/comment?q=${encodeURIComponent('손님')}&page=1&size=20`;
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/target-types': () => json(200, ['comment', 'member-post']),
      'GET /api/admin/type-names': () => json(200, { comment: '댓글', 'member-post': '회원 글' }),
      [AGENCY]: () => json(201, report({ reporter: 'PERSONAL', agencyChannel: 'INQUIRY' })),
      [SEARCH]: () =>
        json(
          200,
          foundPage([
            {
              type: 'comment',
              id: 31,
              label: '견본 댓글',
              author: '손님31',
              date: '2026-12-01',
              status: '공개',
              detail: null,
              publicPath: '/notice/3#comments',
            },
          ]),
        ),
      'GET /api/admin/reports/4': () =>
        json(200, report({ reporter: 'PERSONAL', agencyChannel: 'INQUIRY' })),
    });
    mountApp(backend.client, '/reports/agency', moderation);
    await heading('요청 등록·직접 조치');
    expect(screen.getByLabelText(/^요청한 기관·단체/)).toBeDefined();
    expect(screen.queryByRole('radio', { name: '1:1 문의' })).toBeNull();

    fireEvent.click(screen.getByRole('radio', { name: '개인 요청(피해자 등)' }));
    expect(screen.queryByLabelText(/^요청한 기관·단체/)).toBeNull();
    expect(screen.queryByRole('radio', { name: /^공문/ })).toBeNull();
    expect(
      screen.getByText(
        /이 화면에는 본인의 동의를 받은 기록이 없으므로 요청한 사람의 이름·연락처는 입력하지 마세요/,
      ),
    ).toBeDefined();

    await waitFor(() => {
      expect(
        optionsOf(screen.getByRole('combobox', { name: /^글 종류/ })).map(
          (option) => option.textContent,
        ),
      ).toContain('댓글');
    });
    chooseOption(screen.getByRole('combobox', { name: /^글 종류/ }), 'comment');
    // 게시물은 번호를 적지 않고 대화상자의 표에서 찾아 고른다. 대화상자의 검색은 이 폼을 제출하지 않는다
    const dialog = await openPicker('댓글 찾기');
    searchPicker(dialog, '손님');
    const table = within(await dialog.findByRole('table', { name: /댓글 검색 결과/ }));
    expect(table.getAllByRole('columnheader').map((each) => each.textContent)).toEqual([
      '선택',
      '내용',
      '작성자',
      '작성일',
      '상태',
      '공개 화면',
    ]);
    expect(
      table.getByRole('link', { name: '견본 댓글 (31번) 열기 (새 창)' }).getAttribute('href'),
    ).toBe('/notice/3#comments');
    fireEvent.click(table.getByRole('radio', { name: '견본 댓글 (31번) 선택' }));
    fireEvent.click(dialog.getByRole('button', { name: '선택' }));
    expect(backend.count(AGENCY)).toBe(0);
    fireEvent.click(screen.getByRole('radio', { name: '1:1 문의' }));
    fireEvent.click(screen.getByRole('checkbox', { name: /뜻에 반해 퍼뜨린 촬영물/ }));
    fireEvent.click(screen.getByRole('button', { name: '등록하고 숨김 처리하기' }));

    await waitFor(() => {
      expect(backend.count(AGENCY)).toBe(1);
    });
    expect(backend.bodyOf(AGENCY)).toEqual({
      requestKind: 'PERSONAL',
      targetType: 'comment',
      targetId: 31,
      channel: 'INQUIRY',
      illegalKinds: ['NONCONSENSUAL_DISTRIBUTION'],
    });
  });

  describe('운영자의 직접 조치', () => {
    const OPERATOR = 'POST /api/admin/reports/operator';
    const SEARCH = `GET /api/admin/reports/targets/member-post?q=${encodeURIComponent('견본')}&page=1&size=20`;
    const registration = (overrides: Record<string, unknown> = {}) => ({
      termsInForce: true,
      maxMeasureDays: 30,
      alertOnReceiptTypes: [],
      alertRecipients: true,
      ...overrides,
    });

    /** 직접 조치를 선택하고 회원 글 12번을 고른다 */
    const openOperator = async (view: Record<string, unknown>) => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        [NOTICES]: legalNotices(true),
        'GET /api/admin/reports/target-types': () => json(200, ['member-post']),
        'GET /api/admin/type-names': () => json(200, { 'member-post': '회원 글' }),
        'GET /api/admin/reports/registration': () => json(200, view),
        [SEARCH]: () =>
          json(
            200,
            foundPage([
              {
                type: 'member-post',
                id: 12,
                label: '견본 글',
                author: '회원',
                date: '2026-12-01',
                status: '공개',
                detail: null,
                publicPath: null,
              },
            ]),
          ),
        [OPERATOR]: () => json(201, report({ reporter: 'OPERATOR', status: 'REMOVED' })),
        'GET /api/admin/reports/4': () =>
          json(200, report({ reporter: 'OPERATOR', status: 'REMOVED' })),
      });
      mountApp(backend.client, '/reports/agency', moderation);
      await heading('요청 등록·직접 조치');
      fireEvent.click(screen.getByRole('radio', { name: /직접 조치/ }));
      const type = screen.getByRole('combobox', { name: /^글 종류/ });
      await waitFor(() => {
        expect(optionsOf(type).map((option) => option.textContent)).toContain('회원 글');
      });
      chooseOption(type, 'member-post');
      await pickFrom('회원 글 찾기', '견본', ['견본 글 (12번)']);
      return backend;
    };
    const submit = () => {
      fireEvent.click(screen.getByRole('button', { name: '조치하기' }));
    };

    it('삭제는 확인을 거쳐 사유와 처리 사유를 보내고, 신고한 사람에 관한 것은 묻지 않는다', async () => {
      const backend = await openOperator(registration());
      expect(screen.queryByRole('radio', { name: '1:1 문의' })).toBeNull();
      fireEvent.click(screen.getByRole('radio', { name: '광고·도배' }));
      fireEvent.click(screen.getByRole('radio', { name: '삭제' }));
      fireEvent.change(screen.getByRole('textbox', { name: /^판단한 이유/ }), {
        target: { value: '광고 글임을 확인함' },
      });
      submit();
      const confirm = within(await screen.findByRole('alertdialog'));
      expect(backend.count(OPERATOR)).toBe(0);
      fireEvent.click(confirm.getByRole('button', { name: /삭제/ }));

      await waitFor(() => {
        expect(backend.count(OPERATOR)).toBe(1);
      });
      expect(backend.bodyOf(OPERATOR)).toEqual({
        targetType: 'member-post',
        targetId: 12,
        reason: 'SPAM',
        action: 'REMOVE',
        note: '광고 글임을 확인함',
      });
    });

    it('이용약관이 없으면 알리고, 서비스 단위 전체가 숨겨지는 종류는 확인을 거친다', async () => {
      const backend = await openOperator(
        registration({
          termsInForce: false,
          alertOnReceiptTypes: [{ type: 'member-post', name: '회원 글', reason: '전체가 숨겨짐' }],
        }),
      );
      expect(screen.getByText(/이용약관/, { selector: 'main *' })).toBeDefined();
      fireEvent.click(screen.getByRole('radio', { name: '광고·도배' }));
      fireEvent.click(screen.getByRole('radio', { name: '임시조치' }));
      fireEvent.change(screen.getByLabelText(/^임시조치 기간/), { target: { value: '7' } });
      fireEvent.change(screen.getByRole('textbox', { name: /^판단한 이유/ }), {
        target: { value: '확인하는 동안 숨김 처리함' },
      });
      submit();

      expect((await screen.findByRole('alertdialog')).textContent).toContain('회원 글');
      expect(backend.count(OPERATOR)).toBe(0);
    });
  });

  it('대신 등록한 요청을 처리할 때는 요청한 사람에게 결과를 알린 기록이 없으면 보내지 않는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [NOTICES]: legalNotices(true),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          report({
            reporter: 'PERSONAL',
            agencyChannel: 'PHONE',
            applicantNoticeRequired: true,
            createdAt: '2026-11-27T00:00:00Z',
          }),
        ),
      [HANDLE]: () => json(200, report({ status: 'DISMISSED', version: 1 })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const form = openHandle();
    fireEvent.click(form.getByRole('radio', { name: /^조치하지 않음/ }));
    fireEvent.change(form.getByLabelText(/^처리 사유/), { target: { value: '침해가 아님' } });
    fireEvent.click(form.getByRole('button', { name: '조치 저장' }));

    expect(form.getByText('요청한 사람에게 결과를 알렸는지 선택해 주세요.')).toBeDefined();
    expect(backend.count(HANDLE)).toBe(0);
  });

  describe('게시자의 의견', () => {
    const ANSWER = 'POST /api/admin/reports/4/objection-answer';
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const objection = {
      reportId: 4,
      body: '제가 찍은 사진입니다.',
      status: 'RECEIVED',
      result: null,
      answer: null,
      submittedAt: '2026-11-28T00:00:00Z',
      answeredAt: null,
      answeredByName: null,
    } as const;
    const objected = (overrides: Partial<AdminReport> = {}) =>
      report({
        status: 'BLOCKED',
        measureUntil: '2099-12-05T00:00:00Z',
        objectionStatus: 'RECEIVED',
        objection,
        version: 1,
        ...overrides,
      });
    const open = async (
      shown: AdminReport,
      replies: Parameters<typeof createBackend>[0] = {},
      me: AdminMe = admin(),
    ) => {
      const backend = createBackend({
        [ME]: () => json(200, me),
        [NOTICES]: legalNotices(true),
        'GET /api/admin/reports/4': () => json(200, shown),
        ...replies,
      });
      mountApp(backend.client, '/reports/4', moderation);
      await heading('신고: 회원 글 12번');
      return backend;
    };
    const section = () => within(screen.getByRole('region', { name: '게시자의 의견' }));

    it('조치를 유지하고 회신하면 버전과 함께 보내고, 결과를 그 구역에 표시한다', async () => {
      const backend = await open(objected(), {
        [ANSWER]: () =>
          json(
            200,
            objected({
              objectionStatus: 'ANSWERED',
              objection: {
                ...objection,
                status: 'ANSWERED',
                result: 'KEPT',
                answer: '확인했습니다.',
                answeredAt: '2026-11-29T00:00:00Z',
                answeredByName: '김관리',
              },
              version: 2,
            }),
          ),
      });
      expect(section().getByText('제가 찍은 사진입니다.')).toBeDefined();
      fireEvent.click(section().getByRole('button', { name: '조치를 유지하고 회신' }));
      const dialog = within(screen.getByRole('dialog', { name: '게시자의 의견에 회신' }));
      expect(dialog.getByText(/신고한 사람이 누구인지, 신고 내용을 적지 마세요/)).toBeDefined();
      fireEvent.click(dialog.getByRole('button', { name: '회신 보내기' }));
      expect(dialog.getByText('게시자에게 보낼 회신을 입력해 주세요.')).toBeDefined();
      expect(backend.count(ANSWER)).toBe(0);
      fireEvent.change(dialog.getByRole('textbox'), { target: { value: '확인했습니다.' } });
      fireEvent.click(dialog.getByRole('button', { name: '회신 보내기' }));

      expect(await screen.findByText('게시자에게 회신을 보냈습니다.')).toBeDefined();
      expect(backend.bodyOf(ANSWER)).toEqual({ answer: '확인했습니다.', version: 1 });
      expect(section().getByText('조치 유지')).toBeDefined();
      expect(section().queryByRole('button')).toBeNull();
    });

    it('의견에 회신하지 않은 채 해제하려면 회신이 필요하고, 처리 사유와 따로 보낸다', async () => {
      const backend = await open(objected(), {
        [HANDLE]: () => json(200, objected({ status: 'RESTORED', version: 2 })),
      });
      const form = openHandle();
      fireEvent.click(form.getByRole('radio', { name: /^임시조치 해제/ }));
      fireEvent.change(form.getByLabelText(/^처리 사유/), { target: { value: '침해가 아님' } });
      fireEvent.click(form.getByRole('button', { name: '조치 저장' }));
      expect(form.getByText('게시자에게 보낼 회신을 입력해 주세요.')).toBeDefined();
      expect(backend.count(HANDLE)).toBe(0);
      fireEvent.change(form.getByLabelText(/^게시자에게 보낼 회신/), {
        target: { value: '다시 공개합니다.' },
      });
      fireEvent.click(form.getByRole('button', { name: '조치 저장' }));

      await waitFor(() => {
        expect(backend.count(HANDLE)).toBe(1);
      });
      expect(backend.bodyOf(HANDLE)).toMatchObject({
        action: 'RESTORE',
        note: '침해가 아님',
        objectionAnswer: '다시 공개합니다.',
      });
    });

    it('같은 글의 다른 신고에 연결된 의견이면 회신 대신 그 신고로 가는 링크를 둔다', async () => {
      await open(objected({ objectionStatus: null, objection: { ...objection, reportId: 9 } }));

      expect(section().queryByRole('button')).toBeNull();
      expect(section().getByRole('link', { name: '신고 9 열기' }).getAttribute('href')).toMatch(
        /\/reports\/9$/,
      );
    });

    it('조회 권한만 있으면 의견을 볼 수 있지만 회신 버튼은 없다', async () => {
      await open(objected(), {}, admin({ permissions: ['reports:VIEW'] }));

      expect(section().getByText('제가 찍은 사진입니다.')).toBeDefined();
      expect(section().queryByRole('button')).toBeNull();
    });
  });

  it.each([
    ['MEMBER_LIMIT', /^회원 한 명의 불법촬영물 등 신고로 하루에 바로 숨김 처리되는 글의 수를 넘어/],
    ['GUEST_LIMIT', /^비회원의 불법촬영물 등 신고로 바로 숨김 처리되는 글의 수/],
    ['REVIEWED_BEFORE', /^관리자가 전에 확인해 조치하지 않았거나 숨김 처리를 해제한 글이라/],
  ] as const)(
    '접수하면서 가리지 않은 신고의 상세는 이유(%s)와 글이 보이는 상태임을 알린다',
    async (autoBlockSkipped, reason) => {
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports/4': () =>
          json(
            200,
            report({
              reason: 'ILLEGAL_FILMING',
              illegalFilming: true,
              illegalKinds: ['NONCONSENSUAL_FILMING'],
              autoBlockSkipped,
              targetVisible: true,
            }),
          ),
      });
      mountApp(backend.client, '/reports/4', moderation);
      await heading('신고: 회원 글 12번');

      expect(screen.getByText(reason).textContent).toContain('글이 지금 다른 사람에게 표시됩니다.');
    },
  );

  it('불법촬영물 사유의 차단을 풀 때는 "불법촬영물이 아님" 확인이 없으면 보내지 않는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          report({
            reason: 'ILLEGAL_FILMING',
            illegalFilming: true,
            illegalKinds: ['NONCONSENSUAL_FILMING'],
            status: 'BLOCKED',
            autoBlocked: true,
          }),
        ),
      [HANDLE]: () => json(200, report({ status: 'RESTORED', version: 1 })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText(/신고인 정보가 없다는 것은 해제 사유가 아닙니다/)).toBeDefined();

    openHandle();
    fireEvent.click(screen.getByRole('radio', { name: /^숨김 처리 해제/ }));
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '확인함' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    expect(
      await screen.findByText('글을 직접 확인했고 불법촬영물이 아니라고 판단했는지 체크해 주세요.'),
    ).toBeDefined();
    expect(backend.count(HANDLE)).toBe(0);

    fireEvent.click(screen.getByRole('checkbox', { name: /불법촬영물이 아니라고 판단했습니다/ }));
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    await waitFor(() => {
      expect(backend.count(HANDLE)).toBe(1);
    });
    expect(backend.bodyOf(HANDLE)).toEqual({
      action: 'RESTORE',
      confirmedNotIllegal: true,
      note: '확인함',
      version: 0,
    });
  });

  it('신고의무 기관이 성착취물 신고를 삭제할 때는 수사기관에 신고한 날과 기관이 없으면 보내지 않는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          report({
            reason: 'ILLEGAL_FILMING',
            illegalFilming: true,
            illegalKinds: ['CHILD_SEXUAL_EXPLOITATION'],
            status: 'BLOCKED',
            autoBlocked: true,
          }),
        ),
      'GET /api/admin/legal-profile/notices': () =>
        json(200, {
          sensitive: false,
          provider: false,
          childProtectionReporter: true,
          illegalFilmingReview: true,
        }),
      [HANDLE]: () => json(200, report({ status: 'REMOVED', version: 1 })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(await screen.findByText('「전기통신사업법」 제22조의5 ①')).toBeDefined();

    // 신고 내용 구역의 법적 안내도 같은 글을 보인다(구역의 응답이 모두 온 뒤 화면이 보인다): 조치 대화상자 안에서 찾는다
    const form = openHandle();
    fireEvent.click(form.getByRole('radio', { name: /^삭제/ }));
    expect(
      form.getByText(
        /^이 사이트의 운영 주체는 직무상 알게 된 아동·청소년대상 성범죄를 수사기관에 신고해야 하는 기관·시설·단체입니다/,
      ),
    ).toBeDefined();
    expect(form.getByText('「아동·청소년의 성보호에 관한 법률」 제34조 ②')).toBeDefined();
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '확인함' } });
    // 신고한 날은 오늘이 채워져 있다
    const reportedOn = screen.getByLabelText<HTMLInputElement>(/^수사기관에 신고한 날/);
    expect(reportedOn.value).toBe(reportedOn.max);
    expect(reportedOn.value).not.toBe('');
    fireEvent.change(reportedOn, { target: { value: '' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    expect(
      await screen.findByText('수사기관에 신고한 날을 오늘이거나 그 전의 날로 입력해 주세요.'),
    ).toBeDefined();
    expect(backend.count(HANDLE)).toBe(0);

    fireEvent.change(screen.getByLabelText(/^수사기관에 신고한 날/), {
      target: { value: '2026-11-30' },
    });
    fireEvent.change(screen.getByLabelText(/^신고한 수사기관/), {
      target: { value: '가상경찰서 여성청소년과' },
    });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog', { name: '게시물 삭제' })).getByRole('button', {
        name: '게시물 삭제',
      }),
    );
    await waitFor(() => {
      expect(backend.count(HANDLE)).toBe(1);
    });
    expect(backend.bodyOf(HANDLE)).toEqual({
      action: 'REMOVE',
      investigatorReportedOn: '2026-11-30',
      investigatorAgency: '가상경찰서 여성청소년과',
      note: '확인함',
      version: 0,
    });
  });

  it('다른 사유의 신고를 불법촬영물등으로 표시해 지울 때 종류를 꼭 고르고, 성착취물을 고르면 수사기관 신고 기록을 받는다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ reason: 'SPAM' })),
      'GET /api/admin/legal-profile/notices': () =>
        json(200, {
          sensitive: false,
          provider: false,
          childProtectionReporter: true,
          preventiveMeasureDuty: false,
        }),
      [HANDLE]: () => json(200, report({ status: 'REMOVED', version: 1 })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    openHandle();
    fireEvent.click(screen.getByRole('radio', { name: /^삭제/ }));
    expect(screen.queryByRole('group', { name: '불법촬영물등으로 표시' })).toBeNull();
    fireEvent.click(screen.getByRole('checkbox', { name: /이 글은 불법촬영물등입니다/ }));
    const group = within(screen.getByRole('group', { name: '불법촬영물등으로 표시' }));
    expect(
      group.getByText('표시는 되돌릴 수 없습니다. 제출하기 전에 다시 확인해 주세요.'),
    ).toBeDefined();
    // 사전조치의무사업자가 아닌 사이트에는 3년 보관 문구가 없다
    expect(group.queryByText(/적어도 3년 동안 보관합니다/)).toBeNull();
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '확인함' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    expect(await screen.findByText('불법촬영물등의 종류를 하나 이상 선택해 주세요.')).toBeDefined();
    expect(screen.queryByRole('group', { name: '수사기관 신고 기록' })).toBeNull();

    fireEvent.click(group.getByRole('checkbox', { name: '아동·청소년성착취물' }));
    expect(screen.getByRole('group', { name: '수사기관 신고 기록' })).toBeDefined();
    fireEvent.change(screen.getByLabelText(/^수사기관에 신고한 날/), {
      target: { value: '2026-11-30' },
    });
    fireEvent.change(screen.getByLabelText(/^신고한 수사기관/), {
      target: { value: '가상경찰서 여성청소년과' },
    });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog', { name: '게시물 삭제' })).getByRole('button', {
        name: '게시물 삭제',
      }),
    );
    await waitFor(() => {
      expect(backend.count(HANDLE)).toBe(1);
    });
    expect(backend.bodyOf(HANDLE)).toEqual({
      action: 'REMOVE',
      illegalKinds: ['CHILD_SEXUAL_EXPLOITATION'],
      investigatorReportedOn: '2026-11-30',
      investigatorAgency: '가상경찰서 여성청소년과',
      note: '확인함',
      version: 0,
    });
  });

  it('사전조치의무사업자 사이트에서 다른 사유의 신고로 심의를 요청하면 표시를 함께 하고 3년 보관을 알린다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ reason: 'ABUSE' })),
      'GET /api/admin/legal-profile/notices': () =>
        json(200, {
          sensitive: false,
          provider: false,
          childProtectionReporter: false,
          preventiveMeasureDuty: true,
          illegalFilmingReview: true,
        }),
      [HANDLE]: () => json(200, report({ status: 'BLOCKED', version: 1 })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    fireEvent.click(
      await openHandle().findByRole('radio', { name: /^불법촬영물등으로 의심되어 심의 요청함/ }),
    );
    const group = within(screen.getByRole('group', { name: '불법촬영물등으로 표시' }));
    expect(group.getByText(/적어도 3년 동안 보관합니다/)).toBeDefined();
    fireEvent.click(
      group.getByRole('checkbox', {
        name: /^불법촬영물: 성적 욕망이나 수치심을 일으킬 수 있는 몸을 찍히는/,
      }),
    );
    fireEvent.change(screen.getByLabelText(/^처리 사유/), { target: { value: '판단 어려움' } });
    fireEvent.click(screen.getByRole('button', { name: '조치 저장' }));
    await waitFor(() => {
      expect(backend.count(HANDLE)).toBe(1);
    });
    expect(backend.bodyOf(HANDLE)).toMatchObject({
      action: 'REVIEW_REQUEST',
      illegalKinds: ['NONCONSENSUAL_FILMING'],
      note: '판단 어려움',
    });
  });

  it('유통 위치는 공개 화면에서 그 글을 여는 링크(새 창)로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(200, report({ location: 'https://example.org/member-posts/12' })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText('https://example.org/member-posts/12')).toBeDefined();
    const link = screen.getByRole('link', { name: /^공개 화면에서 보기/ });
    expect(link.getAttribute('href')).toBe('https://example.org/member-posts/12');
    expect(link.getAttribute('target')).toBe('_blank');
  });

  it.each([
    { name: '삭제한 글', overrides: { status: 'REMOVED' } },
    { name: '가린 글', overrides: { status: 'BLOCKED' } },
    {
      name: '작성자가 지워 보존 중인 글',
      overrides: { deletion: { requestedAt: '2026-11-28T00:00:00Z', cause: 'AUTHOR' } },
    },
    { name: '다른 요청으로 가려진 글', overrides: { status: 'RESTORED', blockedByOther: true } },
    { name: '다른 사유로 가려진 글', overrides: { status: 'RESTORED', targetVisible: false } },
  ] satisfies { name: string; overrides: Partial<AdminReport> }[])(
    '$name의 유통 위치는 열 수 없는 링크 대신 볼 수 없다고 알린다',
    async ({ overrides }) => {
      const location = 'https://example.org/member-posts/12';
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports/4': () => json(200, report({ location, ...overrides })),
      });
      mountApp(backend.client, '/reports/4', moderation);
      await heading('신고: 회원 글 12번');
      expect(screen.getByText(location)).toBeDefined();
      expect(screen.queryByRole('link', { name: /^공개 화면에서 보기/ })).toBeNull();
      expect(
        screen.getByText('삭제했거나 숨김 처리된 글이라 공개 화면에서는 볼 수 없습니다.'),
      ).toBeDefined();
    },
  );

  it('저작권 게시중단이 만든 신고는 신고인을 "기관·단체"가 아니라 권리주장자로 보인다', async () => {
    const claimed = report({
      status: 'BLOCKED',
      reporter: 'AGENCY',
      agencyName: COPYRIGHT_CLAIMANT,
      legalRequestId: 9,
    });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, claimed),
      'GET /api/admin/reports?page=1&size=20': () =>
        json(200, {
          items: [claimed, report({ id: 5, reporter: 'AGENCY', agencyName: '가상상담소' })],
          page: 1,
          size: 20,
          totalItems: 2,
          totalPages: 1,
        }),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText('권리주장자(저작권 중단 요청)')).toBeDefined();
    expect(screen.queryByText(/기관·단체/)).toBeNull();

    unmountAll();
    mountApp(backend.client, '/reports', moderation);
    await heading('신고 처리');
    const table = within(screen.getByRole('table', { name: /신고/ }));
    expect(table.getByText('권리주장자(저작권 중단 요청)')).toBeDefined();
    // 그 밖의 기관 요청은 그대로다
    expect(table.getAllByText('기관·단체')).toHaveLength(1);
  });

  it('후보자의 요청이 만든 신고는 신고인을 "기관·단체"가 아니라 후보자로 보인다', async () => {
    const claimed = report({
      status: 'BLOCKED',
      reporter: 'AGENCY',
      agencyName: ELECTION_CANDIDATE,
      legalRequestId: 9,
    });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, claimed),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText('후보자(선거 관련 삭제 요청)')).toBeDefined();
    expect(screen.queryByText(/기관·단체|election-candidate/)).toBeNull();
  });

  it('유통 위치가 웹 주소가 아니면 링크로 만들지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ location: 'javascript:alert(1)' })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.queryByRole('link', { name: /^공개 화면에서 보기/ })).toBeNull();
  });

  it('처리 중 불법촬영물등으로 표시한 신고는 상세에 접수 사유와 확인을 글자로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          report({
            reason: 'SPAM',
            illegalFilming: true,
            illegalMarkedAt: '2026-11-28T01:00:00Z',
            illegalKinds: ['NONCONSENSUAL_FILMING'],
            status: 'REMOVED',
          }),
        ),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.getByText('접수 사유')).toBeDefined();
    expect(screen.getByText(/^처리 중 불법촬영물등으로 확인함\(/)).toBeDefined();
  });

  it('사전조치의무사업자가 아닌 사이트는 이미 늘린 결과 통지 기한도 다시 늘릴 수 있고, 경고를 보이며 늘린 예정일보다 늦은 날만 받는다', async () => {
    const EXTEND = 'POST /api/admin/reports/4/notice-extension';
    const extended = report({
      reason: 'ILLEGAL_FILMING',
      illegalFilming: true,
      illegalKinds: ['NONCONSENSUAL_FILMING'],
      status: 'BLOCKED',
      formal: true,
      notice: {
        dueOn: '2026-12-11',
        extendedUntil: '2026-12-25',
        extensionReason: '심의 회신을 기다림',
        notifiedAt: null,
        extensionLimited: false,
        overdue: false,
        overdueDays: 0,
      },
    });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, extended),
      [EXTEND]: () => json(200, { ...extended, version: 1 }),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const open = screen.getByRole('button', { name: '기한 연장하고 알리기' });
    fireEvent.click(open);
    const extend = within(screen.getByRole('dialog', { name: '처리 결과 통지 기한 연장' }));
    const submit = extend.getByRole('button', { name: '기한 연장하고 알리기' });
    expect(extend.getByText(/이미 한 번 연장했습니다/)).toBeDefined();

    fireEvent.change(screen.getByLabelText(/^새 처리 완료 예정일/), {
      target: { value: '2026-12-20' },
    });
    fireEvent.click(submit);
    expect(await screen.findByText('현재 기한보다 늦은 날을 선택해 주세요.')).toBeDefined();
    expect(screen.getByText('연장 사유를 입력해 주세요.')).toBeDefined();
    fireEvent.change(screen.getByLabelText(/^연장 사유/), { target: { value: '다시' } });
    expect(backend.count(EXTEND)).toBe(0);

    fireEvent.change(screen.getByLabelText(/^새 처리 완료 예정일/), {
      target: { value: '2027-01-08' },
    });
    fireEvent.click(submit);
    await waitFor(() => {
      expect(backend.count(EXTEND)).toBe(1);
    });
    expect(backend.bodyOf(EXTEND)).toEqual({ until: '2027-01-08', reason: '다시', version: 0 });
    // 대화상자가 닫힌다: 초점은 그 구역의 제목으로, 결과는 그 아래에
    await waitFor(() => {
      const section = within(screen.getByRole('region', { name: '처리 결과 통지' }));
      expect(section.getByText('기한을 연장하고 신고인에게 알렸습니다.')).toBeDefined();
    });
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 결과 통지' }));
  });

  it('사전조치의무사업자의 사이트는 한 번 늘린 결과 통지 기한을 다시 늘리는 입력 대신 고시의 한 차례 제한을 그 자리에서 보인다', async () => {
    const EXTEND = 'POST /api/admin/reports/4/notice-extension';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          report({
            reason: 'ILLEGAL_FILMING',
            illegalFilming: true,
            illegalKinds: ['NONCONSENSUAL_FILMING'],
            status: 'BLOCKED',
            formal: true,
            notice: {
              dueOn: '2026-12-11',
              extendedUntil: '2026-12-25',
              extensionReason: '심의 회신을 기다림',
              notifiedAt: null,
              extensionLimited: true,
              overdue: false,
              overdueDays: 0,
            },
          }),
        ),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    const section = within(screen.getByRole('region', { name: '처리 결과 통지' }));
    expect(section.getByText(/^이미 한 번 연장해 더 연장할 수 없습니다/)).toBeDefined();
    expect(
      section.getByText('「불법촬영물등 유통방지를 위한 기술적·관리적 조치 기준」 제5조 ③'),
    ).toBeDefined();
    expect(section.queryByLabelText(/^새 처리 완료 예정일/)).toBeNull();
    expect(section.queryByRole('button', { name: '기한 연장하고 알리기' })).toBeNull();
    expect(section.queryByText(/이미 한 번 연장했습니다/)).toBeNull();
    expect(backend.count(EXTEND)).toBe(0);
  });

  it('사전조치의무사업자의 사이트도 아직 늘리지 않은 결과 통지 기한은 한 번 늘릴 수 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          report({
            reason: 'ILLEGAL_FILMING',
            illegalFilming: true,
            illegalKinds: ['NONCONSENSUAL_FILMING'],
            status: 'BLOCKED',
            formal: true,
            notice: {
              dueOn: '2026-12-11',
              extendedUntil: null,
              extensionReason: null,
              notifiedAt: null,
              extensionLimited: true,
              overdue: false,
              overdueDays: 0,
            },
          }),
        ),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    expect(screen.getByRole('button', { name: '기한 연장하고 알리기' })).toBeDefined();
    expect(screen.queryByText(/더 연장할 수 없습니다/)).toBeNull();
  });

  it('임시조치는 1~30일의 기간과 처리 내용을 받아 읽었던 버전과 함께 보낸다', async () => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [NOTICES]: legalNotices(true),
      'GET /api/admin/reports/4': () => json(200, report()),
      [HANDLE]: () =>
        json(
          200,
          report({
            status: 'BLOCKED',
            measureUntil: '2026-12-05T00:00:00Z',
            handledByName: '김관리',
            handledAt: '2026-11-28T00:00:00Z',
            handleNote: '확인하는 동안 가립니다.',
            version: 1,
          }),
        ),
    });

    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');

    const form = openHandle();
    await form.findByRole('radio', { name: /심의 요청함/ });
    expect(form.getAllByRole('radio').map((radio) => radio.getAttribute('value'))).toEqual([
      'TEMPORARY_BLOCK',
      'REMOVE',
      'DISMISS',
      'REVIEW_REQUEST',
    ]);
    fireEvent.click(form.getByRole('button', { name: '조치 저장' }));
    expect(form.getByText('어떤 조치를 할지 선택해 주세요.')).toBeDefined();
    // 빈 필수 칸은 한 번에 모두 표시하고 초점은 처음 것으로 간다
    expect(form.getByText('처리 사유를 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(form.getAllByRole('radio')[0]);
    fireEvent.click(form.getByRole('radio', { name: /^임시조치/ }));
    fireEvent.change(form.getByLabelText(/^임시조치 기간/, { selector: 'input, textarea' }), {
      target: { value: '45' },
    });
    fireEvent.click(form.getByRole('button', { name: '조치 저장' }));
    expect(form.getByText('임시조치 기간은 1부터 30까지의 숫자로 입력해 주세요.')).toBeDefined();
    expect(form.getByText('처리 사유를 입력해 주세요.')).toBeDefined();
    expect(backend.count(HANDLE)).toBe(0);
    fireEvent.change(form.getByLabelText(/^임시조치 기간/, { selector: 'input, textarea' }), {
      target: { value: '7' },
    });
    fireEvent.change(form.getByLabelText(/^처리 사유/), {
      target: { value: '확인하는 동안 가립니다.' },
    });
    fireEvent.click(form.getByRole('button', { name: '조치 저장' }));

    // 결과는 초점이 간 "처리 기록"의 제목 아래에 보인다. 본문 맨 위의 알림 영역에는 또 내지 않는다
    const handled = within(await screen.findByRole('region', { name: '처리 기록' }));
    expect((await handled.findByText('임시조치했습니다. 글이 숨김 처리되었습니다.')).role).toBe(
      'status',
    );
    expect(screen.queryByRole('region', { name: '알림' })).toBeNull();
    expect(backend.bodyOf(HANDLE)).toEqual({
      action: 'TEMPORARY_BLOCK',
      days: 7,
      note: '확인하는 동안 가립니다.',
      version: 0,
    });
    // 되돌릴 수 있는 조치라 확인을 거치지 않았고, 대화상자가 닫히면 초점이 처리 기록에 있다
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 기록' }));
    // 막은 글은 풀거나, 기간을 다시 정하거나, 지울 수 있다
    expect(
      openHandle()
        .getAllByRole('radio')
        .map((radio) => radio.getAttribute('value')),
    ).toEqual(['RESTORE', 'TEMPORARY_BLOCK', 'REMOVE', 'REVIEW_REQUEST']);
  });

  it.each([
    { name: '조치하지 않음', status: 'OPEN', action: 'DISMISS' },
    { name: '임시조치 해제', status: 'BLOCKED', action: 'RESTORE' },
  ] as const)('$name은 확인을 거치지 않고 저장한다', async ({ name, status, action }) => {
    const HANDLE = 'POST /api/admin/reports/4/handle';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ status })),
      [HANDLE]: () => json(200, report({ status: 'DISMISSED', version: 1 })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const form = openHandle();
    fireEvent.click(form.getByRole('radio', { name: new RegExp(`^${name}`) }));
    fireEvent.change(form.getByLabelText(/^처리 사유/), { target: { value: '확인함' } });
    fireEvent.click(form.getByRole('button', { name: '조치 저장' }));
    await waitFor(() => {
      expect(backend.count(HANDLE)).toBe(1);
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(backend.bodyOf(HANDLE)).toMatchObject({ action });
  });

  it.each([
    { name: '삭제', overrides: {}, choose: [/^삭제/], body: { action: 'REMOVE' } },
    {
      name: '심의 결과 "해당"',
      overrides: {
        reason: 'ILLEGAL_FILMING',
        illegalFilming: true,
        illegalKinds: ['NONCONSENSUAL_FILMING'],
        status: 'BLOCKED',
        review: { requestedOn: '2026-11-27', repliedOn: null, result: null, reason: null },
      } satisfies Partial<AdminReport>,
      choose: [/^심의 결과 입력/, /^해당/],
      body: { action: 'REVIEW_RESULT', reviewResult: 'APPLICABLE' },
    },
  ])(
    '$name은 글을 지우므로 확인한 뒤에 보낸다: 취소하면 보내지 않고 입력이 남고, 칸 오류면 닫고 그 칸으로 간다',
    async ({ overrides, choose, body }) => {
      const HANDLE = 'POST /api/admin/reports/4/handle';
      let refuse = true;
      const backend = createBackend({
        [ME]: () => json(200, admin()),
        'GET /api/admin/reports/4': () => json(200, report(overrides)),
        [HANDLE]: () => {
          if (refuse) {
            refuse = false;
            return problem(400, 'validation', {
              errors: [{ field: 'note', message: '사유가 너무 짧습니다.' }],
            });
          }
          return json(
            200,
            report({
              ...overrides,
              status: 'REMOVED',
              handledAt: '2026-11-28T00:00:00Z',
              version: 1,
            }),
          );
        },
      });
      mountApp(backend.client, '/reports/4', moderation);
      await heading('신고: 회원 글 12번');
      const form = openHandle();
      for (const name of choose) fireEvent.click(form.getByRole('radio', { name }));
      // 확인하는 동안 조치 대화상자를 거두므로 칸은 그때마다 다시 찾는다
      const note = () => screen.getByLabelText<HTMLTextAreaElement>(/^처리 사유/);
      const save = () => screen.getByRole('button', { name: '조치 저장' });
      fireEvent.change(note(), { target: { value: '확인함' } });
      fireEvent.click(save());
      const asked = within(await screen.findByRole('alertdialog', { name: '게시물 삭제' }));
      expect(asked.getByText(/삭제한 게시물은 복구할 수 없습니다/)).toBeDefined();
      fireEvent.click(asked.getByRole('button', { name: '취소' }));
      expect(screen.queryByRole('alertdialog')).toBeNull();
      expect(backend.count(HANDLE)).toBe(0);
      expect(note().value).toBe('확인함');
      await waitFor(() => {
        expect(document.activeElement).toBe(save());
      });

      const confirm = async () => {
        fireEvent.click(save());
        fireEvent.click(
          within(await screen.findByRole('alertdialog', { name: '게시물 삭제' })).getByRole(
            'button',
            {
              name: '게시물 삭제',
            },
          ),
        );
      };
      await confirm();
      expect(await screen.findByText('사유가 너무 짧습니다.')).toBeDefined();
      expect(screen.queryByRole('alertdialog')).toBeNull();
      await waitFor(() => {
        expect(document.activeElement).toBe(note());
      });

      await confirm();
      await waitFor(() => {
        expect(document.activeElement).toBe(screen.getByRole('heading', { name: '처리 기록' }));
      });
      expect(backend.count(HANDLE)).toBe(2);
      expect(backend.bodyOf(HANDLE)).toMatchObject({ ...body, note: '확인함' });
      expect(screen.queryByRole('alertdialog')).toBeNull();
    },
  );

  it('여러 번 처리한 신고는 앞의 처리도 순서대로 보인다. 한 번뿐이면 표를 두지 않는다', async () => {
    const first = {
      action: 'TEMPORARY_BLOCK',
      result: 'BLOCKED',
      note: '확인하는 동안 가립니다.',
      handledByName: '김관리',
      handledAt: '2026-11-28T00:00:00Z',
    } as const;
    const second = {
      action: 'RESTORE',
      result: 'RESTORED',
      note: null,
      handledByName: null,
      handledAt: '2026-12-01T00:00:00Z',
    } as const;
    const handled = {
      status: 'RESTORED',
      handledAt: '2026-12-01T00:00:00Z',
      handledByName: null,
      handleNote: null,
    } as const;
    let history: AdminReport['history'] = [first, second];
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () => json(200, report({ ...handled, history })),
    });
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const table = within(screen.getByRole('table', { name: /처리 이력/ }));
    const rows = table.getAllByRole('row').slice(1);
    expect(rows).toHaveLength(2);
    expect(rows[0]?.textContent).toContain('임시조치');
    expect(rows[0]?.textContent).toContain('김관리');
    expect(rows[0]?.textContent).toContain('확인하는 동안 가립니다.');
    expect(rows[1]?.textContent).toContain('임시조치 해제');
    expect(rows[1]?.textContent).toContain('자동 처리');

    unmountAll();
    history = [first];
    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    expect(screen.queryByRole('table', { name: /처리 이력/ })).toBeNull();
  });

  it('다른 사람이 먼저 처리했으면(409) 쓰던 사유를 남기고 알린다. [최신 내용 다시 불러오기]를 누르면 끝난 신고라 대화상자가 닫힌다', async () => {
    const GET = 'GET /api/admin/reports/4';
    let handled = false;
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [GET]: () => json(200, handled ? report({ status: 'DISMISSED', version: 1 }) : report()),
      'POST /api/admin/reports/4/handle': () => {
        handled = true;
        return problem(409, 'conflict');
      },
    });

    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const form = openHandle();
    fireEvent.click(form.getByRole('radio', { name: /^삭제/ }));
    fireEvent.change(form.getByLabelText(/^처리 사유/), { target: { value: '권리침해' } });
    fireEvent.click(form.getByRole('button', { name: '조치 저장' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog', { name: '게시물 삭제' })).getByRole('button', {
        name: '게시물 삭제',
      }),
    );

    // 쓰던 내용을 남긴 채 대화상자 안에 왜 저장할 수 없는지 알린다
    const kept = within(await screen.findByRole('dialog', { name: '조치' }));
    expect(await kept.findByText(/detail of conflict/)).toBeDefined();
    expect(
      await kept.findByText(/다른 관리자가 이 신고의 처리를 끝냈습니다.*저장할 수 없습니다/),
    ).toBeDefined();
    expect(backend.count(GET)).toBe(2);
    expect(kept.getByLabelText<HTMLTextAreaElement>(/^처리 사유/).value).toBe('권리침해');
    expect(kept.getByRole<HTMLInputElement>('radio', { name: /^삭제/ }).checked).toBe(true);

    fireEvent.click(screen.getByRole('button', { name: '최신 내용 다시 불러오기' }));
    await waitFor(() => {
      expect(screen.queryByRole('region', { name: '조치' })).toBeNull();
    });
    expect(screen.getByText(/처리가 끝난 신고입니다/)).toBeDefined();
    expect(screen.queryByText(/다른 관리자가 이 신고의 처리를/)).toBeNull();
    expect(screen.queryByRole('button', { name: '최신 내용 다시 불러오기' })).toBeNull();
    expect(document.activeElement).not.toBe(document.body);
  });

  it('작성자가 삭제를 요청한 신고는 요청 시각과 잠가 둔 내용을 보이고, 처리가 끝난 신고에서는 내용을 부르지 않는다', async () => {
    const HELD = 'GET /api/admin/reports/4/held-content';
    const deletion = {
      requestedAt: '2026-11-28T00:00:00Z',
      cause: 'AUTHOR' as const,
    };
    let closed = false;
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/reports/4': () =>
        json(
          200,
          closed
            ? report({ status: 'DISMISSED', version: 2, deletion })
            : report({ version: 1, deletion }),
        ),
      [HELD]: () =>
        json(200, {
          reportId: 4,
          author: '글쓴이',
          title: null,
          body: '지워 달라고 한 글',
          files: [],
          context: { type: 'notice', id: 3, title: '원본 글 제목', body: '원본 글 본문' },
        }),
    });

    mountApp(backend.client, '/reports/4', moderation);
    await heading('신고: 회원 글 12번');
    const section = within(screen.getByRole('region', { name: '삭제 요청' }));
    expect(section.getByText(/작성자가 이 글의 삭제를 요청했습니다/)).toBeDefined();
    expect(await section.findByText('지워 달라고 한 글')).toBeDefined();
    expect(section.getByText('글쓴이')).toBeDefined();
    // 댓글의 신고면 원본 글의 제목과 본문도 보인다
    expect(section.getByText('원본 글 제목')).toBeDefined();
    expect(section.getByText('원본 글 본문')).toBeDefined();
    cleanup();

    closed = true;
    mountApp(backend.client, '/reports/4', moderation);
    expect(await screen.findByText(/신고 처리가 끝나 잠가 둔 내용을 삭제했습니다/)).toBeDefined();
    expect(backend.count(HELD)).toBe(1);
  });
});

describe('유출 사고의 회원 메일 통지', () => {
  const INCIDENT = 'GET /api/admin/privacy-incidents/9';
  const PREVIEW = 'POST /api/admin/privacy-incidents/9/member-notices/preview';
  const SEND = 'POST /api/admin/privacy-incidents/9/member-notices';
  const PATH = '/privacy-incidents/9/member-notices';
  const incident: PrivacyIncident = {
    id: 9,
    title: '회원 명부 파일 오발송',
    kind: 'BREACH',
    knownAt: '2026-11-27T01:00:00Z',
    knownHow: '받은 사람이 알려 왔습니다.',
    breachConfirmedAt: null,
    occurredNote: null,
    affectedGroups: ['MEMBERS'],
    subjectEstimate: 5,
    sensitiveOrUnique: 'NO',
    externalIntrusion: 'NO',
    reportStatus: 'PENDING',
    reportedAt: null,
    reportNote: null,
    intrusionReportStatus: null,
    intrusionReportedAt: null,
    intrusionReportNote: null,
    intrusionIncidentId: null,
    mitigation: null,
    lateReason: null,
    status: 'OPEN',
    closedAt: null,
    createdByName: '김관리',
    createdAt: '2026-11-27T02:00:00Z',
    updatedByName: null,
    updatedAt: null,
    version: 1,
    notices: [],
    noticeDeadline: '2026-11-30T01:00:00Z',
    breachNoticeDeadline: null,
    reportDeadline: '2026-11-30T01:00:00Z',
    intrusionReportDeadline: '2026-11-28T01:00:00Z',
    reportRequired: false,
    tally: tallyOf(5, []),
    untoldFailedMails: 0,
  };
  /** 통지문을 작성한 사고 */
  const written = () => {
    const drafts = noticeDrafts(() => incident);
    drafts.write();
    return drafts;
  };
  const previewOf = (drafts: ReturnType<typeof noticeDrafts>, count = 5) =>
    json(200, {
      recipientCount: count,
      postingMinimum: 'P30D',
      notice: drafts.channel('MEMBERS', count),
    });

  it('게시 기간(ISO 8601 기간)을 수로 읽는다', () => {
    expect(periodAmount('PT72H')).toEqual({ unit: 'hours', amount: 72 });
    expect(periodAmount('P30D')).toEqual({ unit: 'days', amount: 30 });
    expect(periodAmount('P1M')).toBeNull();
  });

  const sentNotice: PrivacyIncident['notices'][number] = {
    id: 1,
    kind: 'POSSIBILITY',
    channel: 'member-mail',
    audience: '모든 회원',
    recipientCount: 5,
    unknownContactCount: null,
    people: { firstNoticed: 5, firstBreachNoticed: 0 },
    mail: { pending: 5, sent: 0, failed: 0 },
    purpose: null,
    variant: 'ALL',
    contents: {
      ko: { subject: '[데모] 개인정보 유출 가능성을 알려 드립니다', text: '이메일 주소' },
    },
    contentHash: '0'.repeat(64),
    manualMethod: null,
    postingLocation: null,
    postingFrom: null,
    postingUntil: null,
    sentAt: '2026-11-28T00:00:00Z',
    createdByName: '김관리',
  };

  it('최고관리자가 아니면 화면 대신 "접근 권한 없음"을 그린다', async () => {
    const backend = createBackend({ [ME]: () => json(200, admin()) });

    mountApp(backend.client, PATH, member);

    await heading('접근 권한이 없습니다');
    expect(backend.count(INCIDENT)).toBe(0);
    expect(backend.count(PREVIEW)).toBe(0);
  });

  it('미리 보기는 대상 수와 게시 안내를 보이고, 보내기는 확인 칸을 체크해야 나간다', async () => {
    const drafts = written();
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [INCIDENT]: () => json(200, incident),
      ...drafts.routes,
      [PREVIEW]: () => previewOf(drafts),
      [SEND]: () =>
        json(200, {
          ...incident,
          notices: [sentNotice],
        }),
    });

    mountApp(backend.client, PATH, member);
    await heading('회원에게 이메일 통지');
    // 위쪽 링크는 어느 사고로 돌아가는지 이름으로 보인다
    expect(
      screen.getByRole('link', { name: '회원 명부 파일 오발송으로 돌아가기' }).getAttribute('href'),
    ).toMatch(/\/privacy-incidents\/9$/);
    // 대상은 기본값 없이 시작한다
    expect(screen.getAllByRole('radio').some((radio) => (radio as HTMLInputElement).checked)).toBe(
      false,
    );

    // 아무것도 고르지 않고 보내면 대상 칸으로 돌아간다
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    expect(document.activeElement).toBe(screen.getByRole('radio', { name: /^모든 회원/ }));
    expect(backend.count(PREVIEW)).toBe(0);

    fireEvent.click(screen.getByRole('radio', { name: /^모든 회원/ }));
    fireEvent.click(screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' }));
    const shown = within(await screen.findByRole('group', { name: '받는 사람 수' }));
    expect(await shown.findByText('받는 사람은 5명입니다.')).toBeDefined();
    // 이메일로 알릴 방법이 없는 사람을 위해 홈페이지에 30일 이상 함께 게시하라고 안내한다 (시행령 제39조 ③)
    expect(shown.getByText(/회원이 아니거나.*30일 이상 게시하고/)).toBeDefined();
    expect(backend.bodyOf(PREVIEW)).toEqual({ scope: 'ALL' });

    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));

    // 바로 보내지 않는다: 대상 수를 다시 묻고 확인 대화상자를 띄운다
    const confirm = within(await screen.findByRole('alertdialog'));
    expect(confirm.getByText('회원 5명에게 유출 통지의 이메일을 전송합니다.')).toBeDefined();
    expect(confirm.getByText('전송한 이메일은 되돌릴 수 없습니다.')).toBeDefined();
    expect(backend.count(PREVIEW)).toBe(2);
    fireEvent.click(confirm.getByRole('button', { name: '5명에게 전송' }));
    expect(confirm.getByText('보내려면 위 내용을 확인하고 체크해 주세요.')).toBeDefined();
    expect(backend.count(SEND)).toBe(0);
    fireEvent.click(confirm.getByRole('checkbox'));
    fireEvent.click(confirm.getByRole('button', { name: '5명에게 전송' }));

    expect((await notice()).getByText(/5명에게 보낼 이메일의 전송을 시작했습니다/)).toBeDefined();
    expect(backend.bodyOf(SEND)).toEqual({
      target: { scope: 'ALL' },
      draftVersion: drafts.version(),
      previewHash: drafts.channel('MEMBERS', 5)?.previewHash,
      expectedCounts: [{ locale: 'ko', count: 5 }],
      version: incident.version,
    });
    expect(backend.count(SEND)).toBe(1);
    // 보낸 뒤에는 사고 상세로 돌아간다
    await waitFor(() => {
      expect(window.location.pathname).toMatch(/\/privacy-incidents\/9$/);
    });
  });

  it('다른 곳에서 먼저 보냈으면(409) 고른 대상을 남긴 채 이미 한 통지를 보이고, 다시 보내면 새 버전으로 보낸다', async () => {
    const drafts = written();
    let current = incident;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [INCIDENT]: () => json(200, current),
      ...drafts.routes,
      [PREVIEW]: () => previewOf(drafts),
      [SEND]: () => {
        current = { ...incident, version: incident.version + 1, notices: [sentNotice] };
        return problem(409, 'conflict', { detail: '다른 사람이 먼저 수정했습니다.' });
      },
    });

    mountApp(backend.client, PATH, member);
    await heading('회원에게 이메일 통지');
    expect(screen.queryByText(/이미 .*건을 알렸습니다/)).toBeNull();
    const everyone = screen.getByRole<HTMLInputElement>('radio', { name: /^모든 회원/ });
    fireEvent.click(everyone);
    const send = async () => {
      fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
      const confirm = within(await screen.findByRole('alertdialog'));
      fireEvent.click(confirm.getByRole('checkbox'));
      fireEvent.click(confirm.getByRole('button', { name: '5명에게 전송' }));
    };
    await send();

    expect(
      await screen.findByText(
        '다른 사람이 먼저 수정했습니다. 최신 내용을 다시 불러왔습니다. 확인한 뒤 다시 시도해 주세요.',
      ),
    ).toBeDefined();
    expect(screen.getByText(/이미 통지 1건을 했습니다/)).toBeDefined();
    expect(everyone.checked).toBe(true);

    await send();
    await waitFor(() => {
      expect(backend.count(SEND)).toBe(2);
    });
    expect(backend.bodyOf(SEND)).toMatchObject({ version: incident.version + 1 });
  });

  it('대상이 없으면 확인 대화상자를 띄우지 않고 알린다. 조건 없는 "조건으로 고르기"는 묻지도 않는다', async () => {
    const drafts = written();
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [INCIDENT]: () => json(200, incident),
      ...drafts.routes,
      [PREVIEW]: () => previewOf(drafts, 0),
    });

    mountApp(backend.client, PATH, member);
    await heading('회원에게 이메일 통지');
    fireEvent.click(screen.getByRole('radio', { name: /^조건으로 선택/ }));
    fireEvent.click(screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' }));
    expect(
      screen.getByText('상태를 하나 이상 선택하거나 가입 신청 날짜를 입력해 주세요.'),
    ).toBeDefined();
    expect(backend.count(PREVIEW)).toBe(0);

    fireEvent.click(screen.getByRole('checkbox', { name: '정지' }));
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));

    expect(
      await screen.findByText('선택한 조건에 맞는 받는 사람이 없습니다. 조건을 변경해 주세요.'),
    ).toBeDefined();
    expect(backend.bodyOf(PREVIEW)).toEqual({ scope: 'FILTER', statuses: ['SUSPENDED'] });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('회원을 찾아 고르면 고른 회원의 번호로 미리 본다', async () => {
    const drafts = written();
    const candidate = (id: number, label: string) => ({
      ref: `member:${String(id)}`,
      type: 'member',
      id,
      label,
      secondary: `${label}***@example.com`,
      date: '2026-11-01',
      status: '활성',
    });
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [INCIDENT]: () => json(200, incident),
      ...drafts.routes,
      [PREVIEW]: () => previewOf(drafts),
      'GET /api/admin/data-subjects/kinds?context=breach': () =>
        json(200, {
          items: [{ type: 'member', label: '회원', canGroup: true, groupFields: [] }],
        }),
      'GET /api/admin/data-subjects/search?context=breach&type=member&q=%EA%B9%80%ED%9A%8C&page=1&size=20':
        () => json(200, foundPage([candidate(4, '김회원'), candidate(3, '김회계')])),
    });

    mountApp(backend.client, PATH, member);
    await heading('회원에게 이메일 통지');
    fireEvent.click(screen.getByRole('radio', { name: /^회원을 찾아 선택/ }));
    // 고르지 않고 미리 보면 찾기 버튼으로 돌아간다
    fireEvent.click(screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' }));
    expect(await screen.findByText('보낼 회원을 한 명 이상 찾아서 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(await screen.findByRole('button', { name: '회원 찾기' }));

    await pickFrom('회원 찾기', '김회', ['김회원', '김회계']);
    expect(screen.getByText('선택한 사람 2명')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '받는 사람 수와 이메일 확인' }));

    await waitFor(() => {
      expect(backend.bodyOf(PREVIEW)).toEqual({ scope: 'MEMBERS', memberIds: [4, 3] });
    });
  });

  it('종결한 사고에는 보내는 칸을 보이지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      ...written().routes,
      [INCIDENT]: () => json(200, { ...incident, status: 'CLOSED' }),
    });

    mountApp(backend.client, PATH, member);
    await heading('회원에게 이메일 통지');
    expect(screen.getByText('종결한 사고입니다')).toBeDefined();
    expect(screen.queryByRole('button', { name: '통지 보내기' })).toBeNull();
  });
});

describe('회원에게 이용·제공 내역 통지', () => {
  const PREVIEW = 'GET /api/admin/usage-notices/member-mail';
  const SEND = 'POST /api/admin/usage-notices/member-mail';
  const MAIL = 'POST /api/admin/usage-notices/member-mail/preview-mail';
  const TEST_SEND = 'POST /api/admin/usage-notices/member-mail/test-send';
  /** 입력한 내용으로 서버가 만든 이메일 */
  const mails = (body: unknown) => {
    const { items } = body as { items: { purposes: string; provisions: string } };
    const text = `${items.purposes}\n${items.provisions}`;
    return {
      mail: [
        {
          locale: 'ko',
          preview: { from: '데모 <a@example.org>', subject: '[데모] 이용 내역', text, hash: text },
        },
      ],
      previewHash: `hash of ${text}`,
    };
  };
  const PATH = '/privacy/usage-notices/member-mail';
  const preview = (overrides: Record<string, unknown> = {}) => ({
    target: true,
    recipientCount: 5,
    refusedCount: 1,
    policyVersion: 3,
    items: { purposes: '회원 관리: 이메일, 이름', provisions: '제공하지 않습니다.', more: null },
    provisionReview: {
      from: '2025-12-10',
      to: '2026-12-10',
      groups: [
        {
          key: 'basis:A18_2:10',
          basisArticle: 'A18_2',
          basisItem: 10,
          recipientId: null,
          rowCount: 2,
          recipients: ['시험시 보건소'],
          candidate: null,
        },
        {
          key: 'basis:WARRANT:',
          basisArticle: 'WARRANT',
          basisItem: null,
          recipientId: null,
          rowCount: 1,
          recipients: ['시험경찰서'],
          candidate: 'INVESTIGATION',
        },
        {
          key: 'recipient:2',
          basisArticle: 'A17_1_2',
          basisItem: 2,
          recipientId: 2,
          rowCount: 0,
          recipients: ['시험시 자원봉사센터'],
          candidate: 'LEGAL_DUTY',
        },
      ],
    },
    lastNotice: null,
    ...overrides,
  });
  const sentNotice = {
    id: 7,
    recordedAt: '2026-12-10T00:00:00Z',
    noticedOn: '2026-12-10',
    method: 'EMAIL',
    channel: 'member-mail',
    recipientCount: 4,
    mail: { pending: 0, sent: 4, failed: 0 },
    summary: '회원 이메일로 4명에게 보냄',
    recordedById: 2,
    recordedByName: '박담당',
    recordedByRole: '최고관리자',
  };

  it('처리방침으로 채운 문안을 보이고, 비운 항목은 막으며, 확인 칸을 체크해야 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PREVIEW]: () => json(200, preview()),
      [MAIL]: (body) => json(200, mails(body)),
      [TEST_SEND]: () => new Response(null, { status: 204 }),
      [SEND]: () =>
        json(201, {
          id: 1,
          recordedAt: '2026-12-10T00:00:00Z',
          noticedOn: '2026-12-10',
          method: 'EMAIL',
          channel: 'member-mail',
          recipientCount: 5,
          mail: { pending: 5, sent: 0, failed: 0 },
          summary: '회원 이메일로 5명에게 보냄',
          recordedById: 1,
          recordedByName: '김관리',
          recordedByRole: '최고관리자',
        }),
    });
    mountApp(backend.client, PATH, member);
    await heading('회원에게 이용·제공 내역 통지');
    const purposes = screen.getByRole('textbox', { name: /^개인정보의 수집·이용 목적/ });
    const provisions = screen.getByRole('textbox', { name: /^개인정보를 제공받은 제3자/ });
    expect((purposes as HTMLTextAreaElement).value).toBe('회원 관리: 이메일, 이름');

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(provisions, { target: { value: '  ' } });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    expect(provisions.getAttribute('aria-invalid')).toBe('true');
    // 빠진 것을 한 번에 모두 알린다. 초점은 화면에서 맨 앞에 있는 것(폼 위의 점검 표)으로 간다
    expect(
      screen.getByText('모든 후보에 대해 통지에 포함했는지와 사유를 입력해 주세요.'),
    ).toBeDefined();
    expect(screen.getByText('내 정보 링크를 추가할지 선택해 주세요.')).toBeDefined();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('radiogroup', { name: /시험경찰서/ }));
    });
    fireEvent.change(provisions, { target: { value: '시험기관: 행사 운영, 이름' } });

    // 점검 표: 근거별 묶음과 계속 제공, 후보마다 넣었는지와 사유를 기본값 없이 받는다
    const table = within(screen.getByRole('table', { name: /통지 기간의 제3자 제공/ }));
    expect(table.getByText('후보: 수사기관 제공')).toBeDefined();
    expect(table.getByText('계속 제공')).toBeDefined();
    const link = screen.getByRole('radiogroup', { name: /이메일에 내 정보 링크 추가/ });
    expect(within(link).queryAllByRole('radio', { checked: true })).toHaveLength(0);
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    expect(
      await screen.findByText('모든 후보에 대해 통지에 포함했는지와 사유를 입력해 주세요.'),
    ).toBeDefined();
    expect(screen.getByText('내 정보 링크를 추가할지 선택해 주세요.')).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();

    const police = screen.getByRole('radiogroup', { name: /시험경찰서/ });
    fireEvent.click(within(police).getByRole('radio', { name: '통지에 포함하지 않음' }));
    fireEvent.change(screen.getByRole('textbox', { name: /시험경찰서의 사유/ }), {
      target: { value: '통신비밀보호법에 따른 제공' },
    });
    const volunteer = screen.getByRole('radiogroup', { name: /시험시 자원봉사센터/ });
    fireEvent.click(within(volunteer).getByRole('radio', { name: '통지에 포함함' }));
    fireEvent.change(screen.getByRole('textbox', { name: /시험시 자원봉사센터의 사유/ }), {
      target: { value: '회원이 알면 좋은 제공' },
    });
    // 꼭 있어야 하는 답이 모이기 전에는 이메일을 만들지 않고, 모이면 회원이 받을 이메일을 보인다
    expect(screen.getByText(/회원이 받을 이메일이 여기에 표시됩니다/)).toBeDefined();
    expect(backend.count(MAIL)).toBe(0);
    fireEvent.click(within(link).getByRole('radio', { name: /^추가함/ }));
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-mail-body]')?.textContent).toBe(
        '회원 관리: 이메일, 이름\n시험기관: 행사 운영, 이름',
      );
    });
    fireEvent.click(screen.getByRole('button', { name: '나에게 테스트 발송' }));
    await waitFor(() => {
      expect(backend.bodyOf(TEST_SEND)).toMatchObject({ locale: 'ko', myPageLink: true });
    });
    expect(backend.count(SEND)).toBe(0);
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));

    const dialog = await screen.findByRole('alertdialog');
    const confirm = within(dialog);
    expect(dialog.querySelector('[data-kasl-mail-body]')?.textContent).toBe(
      '회원 관리: 이메일, 이름\n시험기관: 행사 운영, 이름',
    );
    fireEvent.click(confirm.getByRole('button', { name: /에게 보내기$/ }));
    expect(confirm.getByText('이메일의 내용을 확인했다고 표시해 주세요.')).toBeDefined();
    expect(backend.count(SEND)).toBe(0);
    fireEvent.click(confirm.getByRole('checkbox'));
    fireEvent.click(confirm.getByRole('button', { name: /에게 보내기$/ }));

    await waitFor(() => {
      expect(backend.count(SEND)).toBe(1);
    });
    expect(backend.bodyOf(SEND)).toEqual({
      items: {
        purposes: '회원 관리: 이메일, 이름',
        provisions: '시험기관: 행사 운영, 이름',
        more: null,
      },
      provisionChecks: [
        { key: 'basis:WARRANT:', include: false, reason: '통신비밀보호법에 따른 제공' },
        { key: 'recipient:2', include: true, reason: '회원이 알면 좋은 제공' },
      ],
      myPageLink: true,
      previewHash: 'hash of 회원 관리: 이메일, 이름\n시험기관: 행사 운영, 이름',
      expectedRecipientCount: 5,
      lastNoticeId: null,
    });
    await waitFor(() => {
      expect(window.location.pathname).toMatch(/\/privacy\/usage-notices$/);
    });
    expect(asksBeforeUnload()).toBe(false);
  });

  it('확인한 이메일과 나갈 이메일이 다르면(409) 창을 닫고 새 미리보기를 받아 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PREVIEW]: () => json(200, preview({ provisionReview: null })),
      [MAIL]: (body) => json(200, mails(body)),
      [SEND]: () => problem(409, 'preview-stale', { detail: '아무것도 발송하지 않았습니다.' }),
    });
    mountApp(backend.client, PATH, member);
    await heading('회원에게 이용·제공 내역 통지');
    fireEvent.click(screen.getByRole('radio', { name: '추가하지 않음' }));
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    const before = backend.count(MAIL);
    fireEvent.click(confirm.getByRole('checkbox'));
    fireEvent.click(confirm.getByRole('button', { name: /에게 보내기$/ }));

    await waitFor(() => {
      expect(screen.queryByRole('alertdialog', { name: '통지 보내기' })).toBeNull();
    });
    expect(await screen.findByText(/아무것도 발송하지 않았습니다/)).toBeDefined();
    await waitFor(() => {
      expect(backend.count(MAIL)).toBeGreaterThan(before);
      expect(document.querySelector('[data-kasl-mail-preview="ready"]')).not.toBeNull();
    });
    expect(backend.count(SEND)).toBe(1);
  });

  it('응답을 받지 못해 다시 보냈는데 이미 나갔으면(409) 언제 몇 명에게 보냈는지 보이고, 새로 확인하면 다시 보낸다', async () => {
    let sent = false;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PREVIEW]: () =>
        json(200, preview({ provisionReview: null, lastNotice: sent ? sentNotice : null })),
      [MAIL]: (body) => json(200, mails(body)),
      [SEND]: (body) => {
        if ((body as { lastNoticeId: number | null }).lastNoticeId === sentNotice.id) {
          return json(201, { ...sentNotice, id: 8, recipientCount: 5 });
        }
        sent = true;
        return problem(409, 'usage-notice-already-sent', {
          detail: '받는 사람 4명에게 이미 발송했습니다.',
        });
      },
    });
    mountApp(backend.client, PATH, member);
    await heading('회원에게 이용·제공 내역 통지');
    expect(screen.getByText('회원에게 이메일로 통지를 보낸 적이 없습니다.')).toBeDefined();
    fireEvent.click(screen.getByRole('radio', { name: '추가하지 않음' }));
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    expect(confirm.queryByText(/이미 보냈습니다/)).toBeNull();
    fireEvent.click(confirm.getByRole('checkbox'));
    fireEvent.click(confirm.getByRole('button', { name: /에게 보내기$/ }));

    const failure = within(await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' }));
    expect(failure.getByText(/받는 사람 4명에게 이미 발송했습니다/)).toBeDefined();
    fireEvent.click(failure.getByRole('button', { name: '닫기' }));
    expect(
      await screen.findByText(
        /마지막 통지는 2026\. 12\. 10\..*에 관리자 박담당 님이 회원 4명에게 이메일로 보냈습니다/,
      ),
    ).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    const again = within(await screen.findByRole('alertdialog', { name: '통지 보내기' }));
    expect(again.getByText(/박담당 님이 회원 4명에게 이미 보냈습니다/)).toBeDefined();
    fireEvent.click(again.getByRole('checkbox', { name: /^앞서 보낸 통지와/ }));
    fireEvent.click(again.getByRole('button', { name: /에게 보내기$/ }));
    await waitFor(() => {
      expect(window.location.pathname).toMatch(/\/privacy\/usage-notices$/);
    });
    expect(backend.count(SEND)).toBe(2);
  });

  it('확인한 받는 사람 수가 바뀌었으면(409) 창을 닫고 새 수를 보인다', async () => {
    let recipientCount = 5;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PREVIEW]: () => json(200, preview({ provisionReview: null, recipientCount })),
      [MAIL]: (body) => json(200, mails(body)),
      [SEND]: () => {
        recipientCount = 6;
        return problem(409, 'recipients-changed', { detail: '수가 변경되었습니다.' });
      },
    });
    mountApp(backend.client, PATH, member);
    await heading('회원에게 이용·제공 내역 통지');
    fireEvent.click(screen.getByRole('radio', { name: '추가하지 않음' }));
    fireEvent.click(screen.getByRole('button', { name: '통지 보내기' }));
    const confirm = within(await screen.findByRole('alertdialog'));
    fireEvent.click(confirm.getByRole('checkbox'));
    fireEvent.click(confirm.getByRole('button', { name: /에게 보내기$/ }));

    expect(await screen.findByText(/받는 사람의 수가 변경되어 이메일이 전송되지/)).toBeDefined();
    expect(await screen.findByText(/모든 회원 6명에게 보냅니다/)).toBeDefined();
    expect(screen.queryByRole('alertdialog', { name: '통지 보내기' })).toBeNull();
    expect(backend.bodyOf(SEND)).toMatchObject({ expectedRecipientCount: 5 });
  });

  it('처리방침에서 항목을 찾지 못해 비운 칸을 "채웠습니다"라고 하지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PREVIEW]: () =>
        json(200, preview({ items: { purposes: null, provisions: null, more: null } })),
    });
    mountApp(backend.client, PATH, member);
    await heading('회원에게 이용·제공 내역 통지');
    expect(screen.queryByText(/채웠습니다/)).toBeNull();
  });

  it('통지 대상으로 답하지 않았으면 보내기 칸 대신 통지 화면에서 먼저 답하라고 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [PREVIEW]: () => json(200, preview({ target: false })),
    });
    mountApp(backend.client, PATH, member);
    await heading('회원에게 이용·제공 내역 통지');
    expect(screen.getByText('통지 대상으로 답하지 않았습니다')).toBeDefined();
    expect(screen.queryByRole('button', { name: '통지 보내기' })).toBeNull();
  });
});

describe('회원 상세의 통지 거부 대리 입력', () => {
  const STATE = 'GET /api/admin/members/2/usage-notice';
  const CHOOSE = 'POST /api/admin/members/2/usage-notice';
  const state = (overrides: Record<string, unknown> = {}) => ({
    memberId: 2,
    applies: true,
    refusedAt: null,
    method: null,
    receivedOn: null,
    ...overrides,
  });
  const usageRegion = async () =>
    within(await screen.findByRole('region', { name: '개인정보 이용·제공 내역 통지' }));

  it('받은 방법을 고르지 않으면 보내지 않고, 고르면 방법과 받은 날을 함께 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () => json(200, detail({ status: 'ACTIVE' })),
      [OPTIONS]: signupOptions,
      [STATE]: () => json(200, state()),
      [CHOOSE]: () =>
        json(
          200,
          state({ refusedAt: '2026-12-10T01:00:00Z', method: 'PHONE', receivedOn: '2026-12-09' }),
        ),
    });
    mountApp(backend.client, '/members/2?tab=consents', member);
    await heading('회원: 이대기');
    const section = await usageRegion();
    expect(section.getByText('받는 중')).toBeDefined();

    fireEvent.click(section.getByRole('button', { name: '받은 거부 기록' }));
    expect(
      dialog().getByText(/정보주체가 거부 의사를 표시한 방법과 날을 기록해 둡니다/),
    ).toBeDefined();
    // 받은 날도 비우면 두 칸을 한 번에 알리고 초점은 첫 칸으로 간다
    fireEvent.change(dialog().getByLabelText(/^받은 날/), { target: { value: '' } });
    fireEvent.click(dialog().getByRole('button', { name: '받은 거부 기록' }));
    expect(dialog().getByText('받은 방법을 선택해 주세요.')).toBeDefined();
    expect(
      dialog()
        .getByLabelText(/^받은 날/)
        .getAttribute('aria-invalid'),
    ).toBe('true');
    expect(document.activeElement).toBe(dialog().getAllByRole('radio')[0]);
    expect(backend.count(CHOOSE)).toBe(0);

    fireEvent.click(dialog().getByRole('radio', { name: '기타' }));
    fireEvent.click(dialog().getByRole('button', { name: '받은 거부 기록' }));
    expect(dialog().getByText('기타를 선택했으면 어떤 방법인지 입력해 주세요.')).toBeDefined();
    expect(backend.count(CHOOSE)).toBe(0);

    fireEvent.click(dialog().getByRole('radio', { name: '전화' }));
    fireEvent.change(dialog().getByLabelText(/^받은 날/), { target: { value: '2026-12-09' } });
    fireEvent.click(dialog().getByRole('button', { name: '받은 거부 기록' }));

    await waitFor(() => {
      expect(backend.count(CHOOSE)).toBe(1);
    });
    expect(backend.bodyOf(CHOOSE)).toEqual({
      refuse: true,
      method: 'PHONE',
      methodNote: null,
      receivedOn: '2026-12-09',
    });
    expect(await section.findByText(/^받지 않음\(.*전화로 받아 관리자가 기록함/)).toBeDefined();
    // 결과는 누른 버튼 아래에 보인다
    expect((await actionFinished(/./)).closest('section')).toBe(
      screen.getByRole('region', { name: '개인정보 이용·제공 내역 통지' }),
    );
    expect(section.getByRole('button', { name: '다시 받겠다는 뜻 기록' })).toBeDefined();
  });

  it('받은 거부를 기록하다 닫으면 묻는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () => json(200, detail({ status: 'ACTIVE' })),
      [OPTIONS]: signupOptions,
      [STATE]: () => json(200, state()),
    });
    mountApp(backend.client, '/members/2?tab=consents', member);
    await heading('회원: 이대기');
    const section = await usageRegion();
    await expectCloseGuarded({
      name: /거부/,
      open: () => {
        fireEvent.click(section.getByRole('button', { name: '받은 거부 기록' }));
      },
      field: (scope) => scope.getByRole('radio', { name: '전화' }),
    });
  });

  it('사이트가 통지 대상이 아니면 구역을 그리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/members/2': () => json(200, detail({ status: 'ACTIVE' })),
      [OPTIONS]: signupOptions,
      [STATE]: () => json(200, state({ applies: false })),
    });
    mountApp(backend.client, '/members/2?tab=consents', member);
    await heading('회원: 이대기');
    await waitFor(() => {
      expect(backend.count(STATE)).toBe(1);
    });
    expect(screen.queryByRole('region', { name: '개인정보 이용·제공 내역 통지' })).toBeNull();
  });

  it('보기 권한만 있으면 상태만 보이고 적는 버튼이 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin({}, ['VIEW'])),
      'GET /api/admin/members/2': () => json(200, detail({ status: 'ACTIVE' })),
      [OPTIONS]: signupOptions,
      [STATE]: () => json(200, state({ refusedAt: '2026-12-10T01:00:00Z', method: 'MAIL_LINK' })),
    });
    mountApp(backend.client, '/members/2?tab=consents', member);
    await heading('회원: 이대기');
    const section = await usageRegion();
    expect(section.getByText(/회원이 통지 이메일의 링크로 선택함/)).toBeDefined();
    // 안내 문단의 [관련 법령] 버튼 말고는 버튼이 없다
    expect(
      section
        .queryAllByRole('button')
        .filter((button) => !/의 관련 법령$/u.test(button.getAttribute('aria-label') ?? '')),
    ).toEqual([]);
  });
});
