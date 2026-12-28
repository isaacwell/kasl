// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdminMe } from '../src/api/index.ts';
import { createCommentAdmin } from '../src/comment/admin/index.ts';
import { createMemberAdmin } from '../src/member/admin/index.ts';
import { createModerationAdmin } from '../src/moderation/admin/index.ts';
import {
  CATALOG,
  ME,
  SYSTEM_ROLE,
  createBackend,
  empty,
  heading,
  json,
  me,
  mountApp,
  refusedFirst,
  retryInDialog,
  role,
} from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 확인·사유 대화상자는 성공한 뒤에만 닫는다: 거절되면 연 채로 이유를 보이고 적은 사유를 남긴다(`retryInDialog`). 성공해 누른 버튼이
 * 사라지면 초점은 구역 제목으로 간다. 같은 규칙의 다른 화면은 그 화면의 테스트가 본다.
 */

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

const fillReason = (name: string, reason: string, confirmLabel = name) => {
  const dialog = within(screen.getByRole('dialog', { name }));
  fireEvent.change(dialog.getByRole('textbox', { name: /^사유/ }), { target: { value: reason } });
  fireEvent.click(dialog.getByRole('button', { name: confirmLabel }));
};

const withMenu = (key: string, actions: readonly string[]): AdminMe =>
  me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions: actions.map((action) => `${key}:${action}`),
    menus: [
      {
        key,
        label: key,
        group: 'ENGAGEMENT',
        zone: 'CORE',
        order: 100,
        personalData: true,
        actions: [...actions] as AdminMe['menus'][number]['actions'],
      },
    ],
  });

describe('역할 목록의 최고관리자 전용 표시', () => {
  it('거절되면 열려 있고, 표시하면 초점이 표시한 메뉴의 구역 제목으로 간다', async () => {
    const MARK = 'PUT /api/admin/roles/menus/popupzone/super-admin-only';
    const next = { ...CATALOG, unassignedMenus: [], superAdminOnlyMenus: ['popupzone'] };
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'GET /api/admin/roles': () => json(200, [SYSTEM_ROLE, role()]),
      'GET /api/admin/roles/menus': () => json(200, CATALOG),
      [MARK]: refusedFirst(() => json(200, next)),
    });
    mountApp(backend.client, '/roles');
    const button = await screen.findByRole('button', { name: /팝업존.*표시/ });
    const name = button.textContent;
    button.focus();
    fireEvent.click(button);
    fillReason(name, '혼자 쓴다', '표시');
    await retryInDialog(name, '표시');

    const title = await screen.findByRole('heading', { level: 2, name: '최고관리자 전용 메뉴' });
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    expect(screen.queryByRole('dialog')).toBeNull();
  });
});

describe('회원 상세의 조치', () => {
  const member = createMemberAdmin();
  const detail = (overrides: Record<string, unknown> = {}) => ({
    id: 2,
    email: 'lee@example.com',
    nickname: '이회원',
    locale: 'ko',
    status: 'ACTIVE',
    statusChangedAt: '2026-10-01T00:00:00Z',
    lockedUntil: null,
    emailVerifiedAt: '2026-10-01T00:01:00Z',
    createdAt: '2026-10-01T00:00:00Z',
    lastLoginAt: null,
    policyVersion: '2',
    terms: {
      agreedVersion: 1,
      agreedAt: '2026-10-01T00:00:00Z',
      agreementRequired: false,
      previousAgreements: [],
      upcomingAdverse: null,
      currentVersion: 1,
    },
    dormantNoticeAt: null,
    consents: [],
    extensions: {},
    version: 3,
    guardian: null,
    purgeCheck: 'FREE',
    approvalExpiresAt: null,
    guardianConsentAvailable: true,
    guardianDeadlineMinutes: 7200,
    suspendedAt: null,
    identityCheck: false,
    twoStepEnabledAt: null,
    termination: { periodDays: 30, suspendedDays: null, passed: false },
    ...overrides,
  });

  it('정지가 거절되면 적은 사유와 함께 열려 있고, 정지하면 초점이 그 자리의 해제 버튼에 남는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, withMenu('members', ['VIEW', 'UPDATE', 'DELETE'])),
      'GET /api/admin/members/2': () => json(200, detail()),
      'POST /api/admin/members/2/suspend': refusedFirst(() =>
        json(200, detail({ status: 'SUSPENDED', version: 4 })),
      ),
    });
    mountApp(backend.client, '/members/2?tab=actions', member);
    await heading('회원: 이회원');
    const button = screen.getByRole('button', { name: '이용 정지' });
    button.focus();
    fireEvent.click(button);
    fireEvent.change(screen.getByLabelText(/^회원에게 알릴 사유/, { selector: 'textarea' }), {
      target: { value: '이용약관을 어겼습니다.' },
    });
    fillReason('이용 정지', '이용 수칙 위반');
    await retryInDialog('이용 정지');

    const resume = await screen.findByRole('button', { name: '정지 해제' });
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(document.activeElement).toBe(resume);
  });

  it('가입을 승인해 [가입 승인]이 사라지면 초점이 조치 구역의 제목으로 간다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, withMenu('members', ['VIEW', 'UPDATE', 'DELETE'])),
      'GET /api/admin/members/2': () => json(200, detail({ status: 'APPROVAL_PENDING' })),
      'POST /api/admin/members/2/approve': refusedFirst(() => json(200, detail({ version: 4 }))),
    });
    mountApp(backend.client, '/members/2?tab=actions', member);
    await heading('회원: 이회원');
    const button = screen.getByRole('button', { name: '가입 승인' });
    const section = button.closest('section') as HTMLElement;
    button.focus();
    fireEvent.click(button);
    fireEvent.click(
      within(screen.getByRole('dialog', { name: '가입 승인' })).getByRole('button', {
        name: '가입 승인',
      }),
    );
    await retryInDialog('가입 승인');

    await screen.findByRole('button', { name: '이용 정지' });
    await waitFor(() => {
      expect(document.activeElement).toBe(within(section).getByRole('heading', { level: 2 }));
    });
  });
});

describe('댓글 설정', () => {
  it('금지어 삭제가 거절되면 열려 있고, 삭제하면 초점이 금지어 표의 제목으로 간다', async () => {
    const WORDS = 'GET /api/admin/comment-settings/banned-words';
    let words = [{ id: 1, word: '도박', createdAt: '2026-12-01T00:00:00Z' }];
    const backend = createBackend({
      [ME]: () => json(200, withMenu('comment-settings', ['VIEW', 'UPDATE'])),
      'GET /api/admin/comment-settings': () => json(200, []),
      [WORDS]: () => json(200, words),
      'GET /api/admin/comment-settings/blocks': () => json(200, []),
      'DELETE /api/admin/comment-settings/banned-words/1': refusedFirst(() => {
        words = [];
        return empty();
      }),
    });
    mountApp(backend.client, '/comment-settings?tab=words', createCommentAdmin());
    await heading('댓글 설정');
    const remove = await screen.findByRole('button', { name: /도박/ });
    remove.focus();
    fireEvent.click(remove);
    const item = screen.queryByRole('menuitem', { name: /삭제/ });
    if (item !== null) fireEvent.click(item);
    const dialog = screen.getByRole('alertdialog');
    const dialogName = within(dialog).getByRole('heading').textContent;
    const name = within(dialog).getAllByRole('button').at(-1)?.textContent ?? '';
    fireEvent.click(within(dialog).getByRole('button', { name }));
    await retryInDialog(dialogName, name);

    await waitFor(() => {
      expect(document.activeElement?.tagName).toBe('CAPTION');
    });
    expect(document.activeElement?.textContent).toMatch(/금지어/);
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});

describe('신고 기록 다운로드', () => {
  it('거절되면 적은 사유와 함께 열려 있고, 받은 뒤에 닫는다', async () => {
    vi.stubGlobal(
      'URL',
      Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }),
    );
    const list = { items: [], page: 1, size: 20, totalItems: 0, totalPages: 0 };
    const backend = createBackend({
      [ME]: () => json(200, withMenu('reports', ['VIEW', 'UPDATE', 'EXPORT'])),
      'GET /api/admin/reports?page=1&size=20': () => json(200, list),
    });
    const answer = refusedFirst(
      () => new Response('id\r\n', { status: 200, headers: { 'Content-Type': 'text/csv' } }),
    );
    const original = backend.client.download.bind(backend.client);
    // 주소에 오늘 날짜가 들어간다: 처음 부를 때 그 주소를 더한다
    vi.spyOn(backend.client, 'download').mockImplementation((url, ...rest) => {
      backend.routes[`GET ${url}`] ??= answer;
      return original(url, ...rest);
    });
    mountApp(backend.client, '/reports', createModerationAdmin());
    await heading('신고 처리');
    const name = '신고 기록 다운로드';
    fireEvent.click(await screen.findByRole('button', { name }));
    fillReason(name, '수사 협조');
    await retryInDialog(name);

    expect(
      await screen.findByText('illegal-filming-reports.csv 파일을 다운로드했습니다.'),
    ).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
  });
});
