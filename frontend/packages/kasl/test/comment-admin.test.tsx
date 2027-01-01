// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdminMe } from '../src/api/types.ts';
import { type AdminComment, createCommentAdmin } from '../src/comment/admin/index.ts';
import {
  ME,
  actionFinished,
  asksBeforeUnload,
  createBackend,
  empty,
  heading,
  heldRoute,
  json,
  leavingIsAsked,
  loadingShown,
  me,
  mountApp,
  problem,
  refusedFirst,
  retryInDialog,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { chooseOption } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

/*
 * 댓글 모듈의 관리자 화면: 승인 대기, 일괄 처리, 상세의 처리·답글·방문자 막기, 설정·금지어.
 * 키보드·초점·axe는 데모 사이트의 E2E가 가짜 서버로 본다. 여기서는 화면이 보내는 요청과 검사를 본다.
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

const module = createCommentAdmin();

const admin = (
  actions: readonly ('VIEW' | 'UPDATE' | 'DELETE')[] = ['VIEW', 'UPDATE', 'DELETE'],
): AdminMe =>
  me({
    superAdmin: false,
    superAdminFeatures: [],
    permissions: [
      ...actions.map((action) => `comments:${action}` as const),
      'comment-settings:VIEW',
      'comment-settings:UPDATE',
    ],
    menus: [
      {
        key: 'comments',
        label: '댓글 관리',
        group: 'CONTENT',
        zone: 'CORE',
        order: 300,
        personalData: false,
        actions: [...actions],
      },
      {
        key: 'comment-settings',
        label: '댓글 설정',
        group: 'CONTENT',
        zone: 'CORE',
        order: 310,
        personalData: false,
        actions: ['VIEW', 'UPDATE'],
      },
    ],
  });

const comment = (overrides: Partial<AdminComment> = {}): AdminComment => ({
  id: 11,
  ownerType: 'board-post',
  ownerId: 7,
  title: '글 (테스트)',
  publicPath: '/boards/free/7',
  parentId: null,
  authorKind: 'GUEST',
  authorName: '손님',
  body: '광고 https://spam.example',
  status: 'PENDING',
  publicState: 'PENDING',
  reportBlocked: false,
  reportRemoved: false,
  underReport: false,
  flagReasons: ['banned-word'],
  flagWord: '광고',
  sameVisitorCount: 2,
  visitorKnown: true,
  createdAt: '2026-12-01T00:00:00Z',
  editedAt: null,
  threadClosed: false,
  version: 0,
  purgeCheck: 'FREE',
  editBlockedByReport: false,
  pendingReportId: null,
  ...overrides,
});

/** 운영자 답글(고칠 수 있는 댓글) */
const adminReply = (overrides: Partial<AdminComment> = {}): AdminComment =>
  comment({
    parentId: 10,
    authorKind: 'ADMIN',
    authorName: null,
    body: '답변드립니다',
    status: 'PUBLISHED',
    publicState: 'PUBLISHED',
    flagReasons: [],
    flagWord: null,
    visitorKnown: false,
    version: 2,
    ...overrides,
  });

/** 신고 조회 권한도 있는 관리자 */
const adminWithReports = (): AdminMe => {
  const base = admin();
  return { ...base, permissions: [...base.permissions, 'reports:VIEW'] };
};

const page = <Item,>(items: Item[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});

const notice = async () => within(await screen.findByRole('region', { name: '알림' }));

const COMMENTS_STATUS = 'GET /api/admin/comments/guest-status';
const SETTINGS_STATUS = 'GET /api/admin/comment-settings/guest-status';
const BLOCKED = /비회원 댓글을 활성화했지만, .* 지금은 비회원 댓글을 받지 않습니다/;

const PRIVACY_BLOCKED =
  /개인정보\(닉네임, 접속 정보 등\)를 다루는 개인정보 처리방침이 시행 중이 아니라/;

describe('이용약관이나 처리방침 때문에 막힌 비회원 댓글', () => {
  const open = async (
    path: string,
    title: string,
    blocked: boolean,
    superAdmin: boolean,
    guestsOnly = false,
    blockedByPrivacy = false,
  ) => {
    const backend = createBackend({
      [ME]: () => json(200, { ...admin(), superAdmin }),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () => json(200, page([])),
      'GET /api/admin/comment-settings': () => json(200, []),
      'GET /api/admin/comment-settings/banned-words': () => json(200, []),
      'GET /api/admin/comment-settings/blocks': () => json(200, []),
      [COMMENTS_STATUS]: () => json(200, { blockedByTerms: blocked, blockedByPrivacy, guestsOnly }),
      [SETTINGS_STATUS]: () => json(200, { blockedByTerms: blocked, blockedByPrivacy, guestsOnly }),
    });
    mountApp(backend.client, path, module);
    await heading(title);
  };

  it.each([
    ['/comments', '댓글 관리'],
    ['/comment-settings', '댓글 설정'],
  ])(
    '%s: 막혀 있으면 까닭과 풀 방법을 알리고, 링크는 최고관리자에게만 둔다',
    async (path, title) => {
      await open(path, title, true, true);
      expect(screen.getByText(BLOCKED)).toBeDefined();
      expect(screen.getByRole('link', { name: '이용약관으로 가기' }).getAttribute('href')).toBe(
        '/manage-7f3a/terms-documents',
      );
      unmountAll();

      // 회원이 없는 사이트의 약관에는 비회원 댓글의 조항이 따로 없다
      await open(path, title, true, true, true);
      expect(screen.getByText(BLOCKED).textContent).toContain(
        '최고관리자가 이용약관을 시행하면 받습니다.',
      );
      unmountAll();

      await open(path, title, true, false);
      expect(screen.getByText(BLOCKED)).toBeDefined();
      expect(screen.queryByRole('link', { name: '이용약관으로 가기' })).toBeNull();
      unmountAll();

      await open(path, title, false, true);
      expect(screen.queryByText(BLOCKED)).toBeNull();
      expect(screen.queryByText(PRIVACY_BLOCKED)).toBeNull();
    },
  );

  it.each([
    ['/comments', '댓글 관리'],
    ['/comment-settings', '댓글 설정'],
  ])(
    '%s: 처리방침이 비회원 댓글을 다루지 않으면 약관과 따로 알리고, 링크는 최고관리자에게만 둔다',
    async (path, title) => {
      const link = () => screen.queryByRole('link', { name: '개인정보 처리방침으로 가기' });
      await open(path, title, false, true, false, true);
      expect(screen.getAllByText(BLOCKED)).toHaveLength(1);
      expect(screen.getByText(PRIVACY_BLOCKED)).toBeDefined();
      expect(link()?.getAttribute('href')).toBe('/manage-7f3a/policy-documents');
      unmountAll();

      await open(path, title, true, false, false, true);
      expect(screen.getAllByText(BLOCKED)).toHaveLength(2);
      expect(link()).toBeNull();
    },
  );
});

describe('댓글 관리', () => {
  it('목록: 처음에는 승인 대기를 보이고, 걸린 까닭과 금지어를 글로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () => json(200, page([comment()])),
    });

    mountApp(backend.client, '/comments', module);
    await heading('댓글 관리');

    const table = within(await screen.findByRole('table'));
    expect(table.getByText('금지어 "광고"')).toBeDefined();
    expect(table.getByText('승인 대기')).toBeDefined();
    expect(
      table.getByRole('link', { name: '광고 https://spam.example' }).getAttribute('href'),
    ).toContain('/comments/11');
  });

  it('일괄 처리: 고른 댓글을 한 번에 승인하고 건마다의 결과를 알린다', async () => {
    const BULK = 'POST /api/admin/comments/bulk';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () =>
        json(200, page([comment(), comment({ id: 12, body: '두 번째' })])),
      [BULK]: () =>
        json(200, [
          { id: 11, ok: true, error: null },
          { id: 12, ok: false, error: 'conflict' },
        ]),
    });

    mountApp(backend.client, '/comments', module);
    await screen.findByRole('table');

    // 고르지 않으면 누를 버튼이 없고 무엇을 할지 안내한다
    const bar = within(screen.getByRole('group', { name: '선택한 댓글 처리' }));
    expect(bar.getByText('처리할 댓글을 표에서 선택해 주세요.')).toBeDefined();
    expect(bar.queryAllByRole('button')).toEqual([]);

    for (const box of screen.getAllByRole('checkbox').slice(1)) fireEvent.click(box);
    expect(bar.getByText('댓글 2개 선택함')).toBeDefined();
    // 승인 대기 댓글에 할 수 없는 숨김 해제는 없다
    expect(bar.getAllByRole('button').map((button) => button.textContent)).toEqual([
      '승인',
      '숨김',
      '삭제',
    ]);
    // 승인은 사유를 묻지 않는다
    fireEvent.click(bar.getByRole('button', { name: '승인' }));

    expect(
      within(
        await screen.findByRole('alertdialog', { name: '일부 댓글을 처리하지 못했습니다' }),
      ).getByText(/^댓글 1건을 승인했습니다\. 1건은 처리하지 못했습니다\./),
    ).toBeDefined();
    expect(backend.bodyOf(BULK)).toEqual({ ids: [11, 12], action: 'APPROVE' });
  });

  it('일괄 숨김: 사유를 고르지 않으면 보내지 않고 칸으로 초점이 가며, 고르면 사유와 함께 보낸다', async () => {
    const BULK = 'POST /api/admin/comments/bulk';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () => json(200, page([comment()])),
      [BULK]: () => json(200, [{ id: 11, ok: true, error: null }]),
    });
    mountApp(backend.client, '/comments', module);
    await screen.findByRole('table');
    for (const box of screen.getAllByRole('checkbox').slice(1)) fireEvent.click(box);
    fireEvent.click(screen.getByRole('button', { name: '숨김' }));

    const dialog = within(await screen.findByRole('dialog', { name: '댓글 숨김' }));
    const reason = dialog.getByRole('combobox', { name: '사유(필수)' });
    expect(reason.textContent).toBe('선택');
    fireEvent.click(dialog.getByRole('button', { name: '숨김' }));
    expect(await dialog.findByText('사유를 선택해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(reason);
    expect(backend.count(BULK)).toBe(0);

    chooseOption(reason, 'OFF_TOPIC');
    fireEvent.click(dialog.getByRole('button', { name: '숨김' }));
    expect(await (await notice()).findByText('댓글 1건을 숨겼습니다.')).toBeDefined();
    expect(backend.bodyOf(BULK)).toEqual({ ids: [11], action: 'HIDE', reason: 'OFF_TOPIC' });
  });

  it('일괄 삭제: 무엇을 했는지 결과로 알리고, 하나도 되지 않았으면 했다고 하지 않는다', async () => {
    const BULK = 'POST /api/admin/comments/bulk';
    let ok = true;
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () => json(200, page([comment()])),
      [BULK]: () => json(200, [{ id: 11, ok, error: ok ? null : 'conflict' }]),
    });
    mountApp(backend.client, '/comments', module);
    await screen.findByRole('table');
    const remove = async () => {
      for (const box of screen.getAllByRole('checkbox').slice(1)) fireEvent.click(box);
      fireEvent.click(screen.getByRole('button', { name: '삭제' }));
      const dialog = within(await screen.findByRole('dialog', { name: '댓글 삭제' }));
      chooseOption(dialog.getByRole('combobox', { name: '사유(필수)' }), 'OFF_TOPIC');
      fireEvent.click(dialog.getByRole('button', { name: '삭제' }));
    };

    await remove();
    expect(await (await notice()).findByText('댓글 1건을 삭제했습니다.')).toBeDefined();

    ok = false;
    await remove();
    const failure = await screen.findByRole('alertdialog', {
      name: '일부 댓글을 처리하지 못했습니다',
    });
    expect(failure.textContent).toContain('1건은 처리하지 못했습니다.');
    expect(failure.textContent).not.toContain('삭제했습니다');
  });

  it('일괄 처리: 상태가 맞지 않는 댓글은 보내지 않고, 누르기 전과 뒤에 그 수를 알린다', async () => {
    const BULK = 'POST /api/admin/comments/bulk';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () =>
        json(200, page([comment(), comment({ id: 12, body: '두 번째', status: 'HIDDEN' })])),
      [BULK]: () => json(200, [{ id: 11, ok: true, error: null }]),
    });
    mountApp(backend.client, '/comments', module);
    await screen.findByRole('table');
    for (const box of screen.getAllByRole('checkbox').slice(1)) fireEvent.click(box);
    const bar = within(screen.getByRole('group', { name: '선택한 댓글 처리' }));
    expect(bar.getByRole('button', { name: '숨김 해제' })).toBeDefined();
    fireEvent.click(bar.getByRole('button', { name: '숨김' }));

    const dialog = within(await screen.findByRole('dialog', { name: '댓글 숨김' }));
    expect(dialog.getByText(/선택한 댓글 1건을/).textContent).toContain(
      '1건은 현재 상태에서 숨길 수 없어 처리하지 않습니다.',
    );
    chooseOption(dialog.getByRole('combobox', { name: '사유(필수)' }), 'OFF_TOPIC');
    fireEvent.click(dialog.getByRole('button', { name: '숨김' }));
    expect(
      within(
        await screen.findByRole('alertdialog', { name: '일부 댓글을 처리하지 못했습니다' }),
      ).getByText(/^댓글 1건을 숨겼습니다\. 1건은 처리하지 못했습니다\./),
    ).toBeDefined();
    expect(backend.bodyOf(BULK)).toEqual({ ids: [11], action: 'HIDE', reason: 'OFF_TOPIC' });
  });

  it('일괄 처리: 신고로 조치한 댓글만 고르면 버튼 대신 어디에서 처리하는지 알리고, 삭제 권한이 없으면 삭제가 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () =>
        json(200, page([comment({ reportBlocked: true }), comment({ id: 12, body: '두 번째' })])),
    });
    mountApp(backend.client, '/comments', module);
    await screen.findByRole('table');
    const bar = within(screen.getByRole('group', { name: '선택한 댓글 처리' }));
    fireEvent.click(screen.getAllByRole('checkbox')[1]!);
    expect(bar.queryAllByRole('button')).toEqual([]);
    expect(bar.getByText(/신고 메뉴에서 처리합니다/)).toBeDefined();

    fireEvent.click(screen.getAllByRole('checkbox')[2]!);
    expect(bar.getAllByRole('button').map((button) => button.textContent)).toEqual([
      '승인',
      '숨김',
    ]);
  });

  it('상세: 숨김은 사유를 받고 글쓴이에게 메일로 전달된다고 알린다. 운영자 답글이면 메일을 보내지 않는다고 알린다', async () => {
    const ACT = 'POST /api/admin/comments/11/actions';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments/11': () => json(200, comment({ status: 'PUBLISHED', version: 3 })),
      'GET /api/admin/comments/12': () => json(200, adminReply({ id: 12 })),
      [ACT]: () => json(200, comment({ status: 'HIDDEN', version: 4 })),
    });
    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');
    // 목록과 대상 찾기가 댓글 번호로도 찾는다고 안내하므로 번호를 여기에서 보인다
    expect(screen.getByText('댓글 번호').nextElementSibling?.textContent).toBe('11');
    fireEvent.click(screen.getByRole('button', { name: '숨김' }));
    const dialog = within(await screen.findByRole('dialog', { name: '댓글 숨김' }));
    expect(
      dialog.getByText(/^선택한 사유는 기록에 남고, 작성자에게 이메일로 전달됩니다\./),
    ).toBeDefined();
    chooseOption(dialog.getByRole('combobox', { name: '사유(필수)' }), 'OTHER');
    expect(dialog.getByRole('combobox', { name: '사유(필수)' }).textContent).toBe(
      '그 밖의 금지 행위(도용·사칭, 불법 정보, 운영 방해 등)',
    );
    fireEvent.click(dialog.getByRole('button', { name: '숨김' }));
    expect(await (await notice()).findByText('댓글을 숨겼습니다.')).toBeDefined();
    expect(backend.bodyOf(ACT)).toEqual({ action: 'HIDE', version: 3, reason: 'OTHER' });

    unmountAll();
    cleanup();
    mountApp(backend.client, '/comments/12', module);
    await heading('댓글 상세');
    fireEvent.click(screen.getByRole('button', { name: '삭제' }));
    expect(
      within(await screen.findByRole('dialog', { name: '댓글 삭제' })).getByText(
        /운영자가 작성한 답글이라 이메일은 보내지 않습니다/,
      ),
    ).toBeDefined();
  });

  it('상세: 숨기거나 삭제한 댓글은 처리 사유가 있는 감사 로그로 잇고, 최고관리자가 아니면 확인을 요청하라고 한다', async () => {
    const DETAIL = 'GET /api/admin/comments/11';
    const reply = () =>
      json(200, comment({ status: 'DELETED', publicState: 'DELETED', visitorKnown: false }));
    const backend = createBackend({
      [ME]: () => json(200, { ...admin(), superAdmin: true }),
      [DETAIL]: reply,
    });
    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');
    expect(
      screen
        .getByRole('link', { name: '감사 로그에서 처리 사유 보기' })
        .getAttribute('href')
        ?.replace(/^.*\/audit-logs/, ''),
    ).toBe('?targetType=comment&targetId=11');
    // 방금 삭제해 식별 정보가 없는 것일 수도 있다: 보관 기간이 지났다고 단정하지 않는다
    expect(screen.getByText(/식별할 정보가 남아 있지 않아 차단할 수 없습니다/)).toBeDefined();
    cleanup();

    mountApp(
      createBackend({ [ME]: () => json(200, admin()), [DETAIL]: reply }).client,
      '/comments/11',
      module,
    );
    await heading('댓글 상세');
    expect(screen.queryByRole('link', { name: '감사 로그에서 처리 사유 보기' })).toBeNull();
    expect(screen.getByText(/최고관리자에게 확인을 요청해 주세요/)).toBeDefined();
  });

  it('상세: 승인은 읽었던 버전을 보내고, 삭제 권한이 없으면 [삭제]가 없다', async () => {
    const ACT = 'POST /api/admin/comments/11/actions';
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      'GET /api/admin/comments/11': () => json(200, comment({ version: 3 })),
      [ACT]: () => json(200, comment({ status: 'PUBLISHED', version: 4 })),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    expect(screen.queryByRole('button', { name: '삭제' })).toBeNull();
    expect(screen.getByRole('link', { name: '2건 보기' }).getAttribute('href')).toContain(
      'sameVisitorOf=11',
    );
    fireEvent.click(screen.getByRole('button', { name: '승인' }));

    expect(await (await notice()).findByText('댓글을 승인했습니다.')).toBeDefined();
    expect(backend.bodyOf(ACT)).toEqual({ action: 'APPROVE', version: 3 });
  });

  it('상세: [숨김]과 [삭제]를 함께 고를 수 있으면 둘의 차이(되돌릴 수 있는지)를 버튼 아래에 적는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE', 'DELETE'])),
      'GET /api/admin/comments/11': () => json(200, comment({ status: 'PUBLISHED' })),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    expect(screen.getByRole('button', { name: '숨김' })).toBeDefined();
    expect(screen.getByRole('button', { name: '삭제' })).toBeDefined();
    expect(
      screen.getByText(
        '숨김은 방문자에게 표시되지 않게만 하고 [숨김 해제]로 되돌릴 수 있습니다. 삭제는 내용을 삭제하며 되돌릴 수 없습니다. 댓글을 숨긴 사실을 이메일로 알린 작성자에게는 숨김을 해제해 다시 공개한 사실도 이메일로 알립니다.',
      ),
    ).toBeDefined();
  });

  it('상세: 근거가 "기타"인 보류가 덮는 댓글은 까닭을 받아 함께 보낸다', async () => {
    const ACT = 'POST /api/admin/comments/11/actions';
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE', 'DELETE'])),
      'GET /api/admin/comments/11': () =>
        json(200, comment({ purgeCheck: 'REASON_REQUIRED', version: 2 })),
      [ACT]: refusedFirst(() => json(200, comment({ status: 'DELETED', version: 3 }))),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');
    fireEvent.click(screen.getByRole('button', { name: '삭제' }));

    const dialog = within(screen.getByRole('dialog'));
    chooseOption(dialog.getByRole('combobox', { name: '사유(필수)' }), 'RIGHTS');
    // 보류된 댓글을 지우는 이유는 따로 받는다
    fireEvent.click(dialog.getByRole('button', { name: '삭제' }));
    expect(document.activeElement).toBe(dialog.getByRole('textbox'));
    fireEvent.change(dialog.getByRole('textbox'), { target: { value: '분쟁이 끝남' } });
    fireEvent.click(dialog.getByRole('button', { name: '삭제' }));
    await retryInDialog('댓글 삭제', '삭제');

    expect(await (await notice()).findByText('댓글을 삭제했습니다.')).toBeDefined();
    expect(backend.bodyOf(ACT)).toEqual({
      action: 'DELETE',
      version: 2,
      reason: 'RIGHTS',
      holdReason: '분쟁이 끝남',
    });
  });

  it('상세: 보류된 댓글을 삭제하는 이유를 입력하다 닫으면 묻고, 사유 하나만 선택하는 창은 묻지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE', 'DELETE'])),
      'GET /api/admin/comments/11': () =>
        json(200, comment({ status: 'PUBLISHED', purgeCheck: 'REASON_REQUIRED', version: 2 })),
    });
    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');
    await expectCloseGuarded({
      name: '댓글 삭제',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '삭제' }));
      },
      field: (dialog) => dialog.getByRole('textbox'),
      value: '분쟁이 끝남',
    });

    fireEvent.click(screen.getByRole('button', { name: '숨김' }));
    const hide = within(await screen.findByRole('dialog', { name: '댓글 숨김' }));
    chooseOption(hide.getByRole('combobox', { name: '사유(필수)' }), 'OTHER');
    fireEvent.click(hide.getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('상세: 방문자 막기의 기한을 검사하고, 맞으면 기한과 까닭을 보낸다', async () => {
    const BLOCK = 'POST /api/admin/comments/11/block-visitor';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments/11': () => json(200, comment()),
      [BLOCK]: () =>
        json(201, {
          id: 1,
          until: '2026-12-08T00:00:00Z',
          reason: '도배',
          createdAt: '2026-12-01T00:00:00Z',
        }),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    const days = screen.getByRole('textbox', { name: /차단 기간/ });
    fireEvent.change(days, { target: { value: '31' } });
    fireEvent.click(screen.getByRole('button', { name: '차단' }));
    expect(
      await screen.findByText('차단 기간은 1부터 30 사이의 숫자로 입력해 주세요.'),
    ).toBeDefined();
    expect(backend.count(BLOCK)).toBe(0);

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(days, { target: { value: '7' } });
    fireEvent.change(screen.getByRole('textbox', { name: /사유/ }), { target: { value: '도배' } });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '차단' }));
    expect(await (await notice()).findByText(/방문자를 .*까지 차단했습니다/)).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(BLOCK)).toEqual({ days: 7, reason: '도배' });
  });

  it('상세: 운영자 답글은 원 댓글이 공개일 때만 달 수 있다', async () => {
    const REPLY = 'POST /api/admin/comments/11/reply';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments/11': () => json(200, comment({ status: 'PUBLISHED' })),
      [REPLY]: () => json(201, { id: 20, status: 'PUBLISHED', comment: null, version: 0 }),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    fireEvent.change(screen.getByRole('textbox', { name: /^답글/ }), {
      target: { value: '확인했습니다' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '답글 달기' }));
    expect(await actionFinished('답글을 달았습니다.')).toBeDefined();
    expect(asksBeforeUnload()).toBe(false);
    expect(backend.bodyOf(REPLY)).toEqual({ body: '확인했습니다' });
  });

  it('상세: 운영자 답글을 고치면 읽었던 버전과 새 본문을 보낸다', async () => {
    const EDIT = 'PUT /api/admin/comments/11';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments/11': () => json(200, adminReply()),
      [EDIT]: () => json(200, adminReply({ body: '고친 답변', version: 3 })),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByRole('textbox', { name: /^답글/ }), {
      target: { value: '고친 답변' },
    });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '수정한 답글 저장' }));
    expect(await actionFinished('답글을 수정했습니다.')).toBeDefined();
    await waitFor(() => {
      expect(asksBeforeUnload()).toBe(false);
    });
    expect(backend.bodyOf(EDIT)).toEqual({ body: '고친 답변', version: 2 });
  });

  it('상세: 처리 중인 신고가 있는 답글은 누르기 전에 막혔다고 알리고 신고 상세로 잇는다', async () => {
    const EDIT = 'PUT /api/admin/comments/11';
    const backend = createBackend({
      [ME]: () => json(200, adminWithReports()),
      'GET /api/admin/comments/11': () =>
        json(200, adminReply({ underReport: true, editBlockedByReport: true, pendingReportId: 5 })),
      [EDIT]: () => json(200, adminReply()),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    expect(screen.getByText(/처리 중인 신고가 있어 수정할 수 없습니다/)).toBeDefined();
    expect(screen.getByRole('link', { name: '이 신고 보기' }).getAttribute('href')).toContain(
      '/reports/5',
    );
    const save = screen.getByRole('button', { name: '수정한 답글 저장' });
    expect(save.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(save);
    expect(backend.count(EDIT)).toBe(0);
  });

  it('상세: 신고 조회 권한이 없으면 막힌 까닭만 보이고 신고 링크는 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments/11': () =>
        json(200, adminReply({ underReport: true, editBlockedByReport: true, pendingReportId: 5 })),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    expect(screen.getByText(/처리 중인 신고가 있어 수정할 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('link', { name: '이 신고 보기' })).toBeNull();
  });

  it('상세: 저장하는 사이에 신고가 들어와 409가 오면 같은 안내로 바뀐다', async () => {
    const EDIT = 'PUT /api/admin/comments/11';
    const backend = createBackend({
      [ME]: () => json(200, adminWithReports()),
      'GET /api/admin/comments/11': () => json(200, adminReply()),
      [EDIT]: () => problem(409, 'under-report', { reportId: 8 }),
    });

    mountApp(backend.client, '/comments/11', module);
    await heading('댓글 상세');

    fireEvent.change(screen.getByRole('textbox', { name: /^답글/ }), {
      target: { value: '고친 답변' },
    });
    fireEvent.click(screen.getByRole('button', { name: '수정한 답글 저장' }));

    const link = await screen.findByRole('link', { name: '이 신고 보기' });
    expect(link.getAttribute('href')).toContain('/reports/8');
    expect(screen.getByText(/처리 중인 신고가 있어 수정할 수 없습니다/)).toBeDefined();
    expect(
      screen.getByRole('button', { name: '수정한 답글 저장' }).getAttribute('aria-disabled'),
    ).toBe('true');
  });

  it('글별 댓글: [댓글 닫기]는 방식과 이유(필수)를 받아 보내고, 결과를 상태 줄과 글로 보인다', async () => {
    const THREAD = 'GET /api/admin/comments/threads/board-post/7';
    const CLOSE = 'PUT /api/admin/comments/threads/board-post/7/closed';
    const open = {
      ownerType: 'board-post',
      ownerId: 7,
      closed: false,
      mode: 'OPEN',
      reason: null,
      closedAt: null,
      publicCount: 1,
      accepting: true,
    };
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      [THREAD]: () => json(200, open),
      'GET /api/admin/comments?page=1&size=20&type=board-post&id=7': () =>
        json(200, page([comment({ status: 'PUBLISHED' })])),
      [CLOSE]: () =>
        json(200, {
          ...open,
          closed: true,
          mode: 'HIDE_ALL',
          reason: '분쟁 중',
          closedAt: '2026-12-01T00:00:00Z',
        }),
    });

    mountApp(backend.client, '/comments/threads/board-post/7', module);
    expect(await screen.findByText('작성할 수 있음')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '댓글 작성 차단' }));
    const dialog = within(await screen.findByRole('dialog', { name: '이 글의 댓글 작성 차단' }));
    // 이유 없이 누르면 보내지 않는다
    fireEvent.click(dialog.getByRole('button', { name: '댓글 작성 차단' }));
    expect(await dialog.findByText('차단하는 이유를 입력해 주세요.')).toBeDefined();
    expect(backend.count(CLOSE)).toBe(0);

    fireEvent.click(dialog.getByRole('radio', { name: '기존 댓글도 숨기기' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /^차단하는 이유/ }), {
      target: { value: ' 분쟁 중 ' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '댓글 작성 차단' }));

    expect(await screen.findByText(/에 댓글 작성을 차단했습니다\.$/)).toBeDefined();
    expect(backend.bodyOf(CLOSE)).toEqual({ mode: 'HIDE_ALL', reason: '분쟁 중' });
    expect(screen.getByText('새 댓글 차단, 기존 댓글 숨김')).toBeDefined();
    expect(screen.getByText('차단한 이유: 분쟁 중')).toBeDefined();
    expect(screen.getByRole('button', { name: '댓글 작성 다시 허용' })).toBeDefined();
  });

  it('글별 댓글: 차단하는 이유를 입력하다 닫으면 묻는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      'GET /api/admin/comments/threads/board-post/7': () =>
        json(200, {
          ownerType: 'board-post',
          ownerId: 7,
          closed: false,
          mode: 'OPEN',
          reason: null,
          closedAt: null,
          publicCount: 1,
          accepting: true,
        }),
      'GET /api/admin/comments?page=1&size=20&type=board-post&id=7': () => json(200, page([])),
    });
    mountApp(backend.client, '/comments/threads/board-post/7', module);
    await screen.findByText('작성할 수 있음');
    await expectCloseGuarded({
      name: '이 글의 댓글 작성 차단',
      open: () => {
        fireEvent.click(screen.getByRole('button', { name: '댓글 작성 차단' }));
      },
      field: (dialog) => dialog.getByRole('textbox', { name: /^차단하는 이유/ }),
      value: '분쟁 중',
    });
  });

  it('글별 댓글: 수정 권한이 없으면 버튼 대신 이유를 글로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'])),
      'GET /api/admin/comments/threads/board-post/7': () =>
        json(200, {
          ownerType: 'board-post',
          ownerId: 7,
          closed: true,
          mode: 'NEW_ONLY',
          reason: '토론 종료',
          closedAt: '2026-12-01T00:00:00Z',
          publicCount: 0,
          accepting: true,
        }),
      'GET /api/admin/comments?page=1&size=20&type=board-post&id=7': () => json(200, page([])),
    });

    mountApp(backend.client, '/comments/threads/board-post/7', module);
    expect(await screen.findByText('새 댓글 차단')).toBeDefined();
    expect(screen.queryByRole('button', { name: '댓글 작성 다시 허용' })).toBeNull();
    expect(
      screen.getByText(
        '댓글 작성을 차단하거나 다시 허용하려면 댓글 관리의 수정 권한이 필요합니다.',
      ),
    ).toBeDefined();
  });
});

describe('댓글을 받지 않는 글', () => {
  it('댓글 설정이 받지 않게 정한 글은 "쓸 수 있음" 대신 받지 않는다고 알리고, 닫기 버튼 대신 댓글 설정으로 가는 링크를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW', 'UPDATE'])),
      'GET /api/admin/comments/threads/board-post/7': () =>
        json(200, {
          ownerType: 'board-post',
          ownerId: 7,
          closed: false,
          mode: 'OPEN',
          reason: null,
          closedAt: null,
          publicCount: 0,
          accepting: false,
        }),
      'GET /api/admin/comments?page=1&size=20&type=board-post&id=7': () => json(200, page([])),
    });

    mountApp(backend.client, '/comments/threads/board-post/7', module);

    expect(await screen.findByText('받지 않음(댓글 설정)')).toBeDefined();
    expect(screen.queryByText('작성할 수 있음')).toBeNull();
    expect(screen.queryByRole('button', { name: '댓글 작성 차단' })).toBeNull();
    expect(
      screen.getByText(
        '댓글 설정에서 아무도 댓글을 작성할 수 없게 정한 글입니다. 방문자 화면에 댓글이 표시되지 않습니다.',
      ),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: '댓글 설정에서 변경' })).toBeDefined();
  });
});

describe('댓글 설정', () => {
  const settingRoutes = {
    [ME]: () => json(200, admin()),
    'GET /api/admin/comment-settings': () =>
      json(200, [
        {
          type: 'board-post',
          menu: 'board',
          scope: '*',
          scopeLabel: null,
          audience: 'BOTH',
          memberReview: 'IMMEDIATE',
          guestReview: 'APPROVAL',
          customized: false,
          defaultAudience: 'BOTH',
          version: 0,
        },
      ]),
    'GET /api/admin/comment-settings/banned-words': () => json(200, []),
    'GET /api/admin/comment-settings/blocks': () => json(200, []),
  };

  it('글 종류의 이름이 올 때까지 불러오는 중을 보이고, 표에 내부 키를 보이지 않는다', async () => {
    const names = heldRoute(() => json(200, { 'board-post': '게시판 글' }));
    const backend = createBackend({ ...settingRoutes, 'GET /api/admin/type-names': names.route });

    mountApp(backend.client, '/comment-settings', module);
    // 다른 조회는 모두 왔고 이름만 남았다
    await waitFor(() => {
      expect(backend.count(SETTINGS_STATUS)).toBe(1);
      expect(backend.count('GET /api/admin/type-names')).toBe(1);
    });
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)));
    expect(loadingShown()).toBe(true);
    expect(screen.queryByText('board-post')).toBeNull();

    await act(async () => {
      names.release();
      await Promise.resolve();
    });
    expect(await screen.findByRole('rowheader', { name: /게시판 글/ })).toBeDefined();
    expect(screen.queryByText('board-post')).toBeNull();
  });

  it('글 종류의 이름을 받지 못하면 화면은 열리고, 이름 자리에 불러오지 못했다고 알린다', async () => {
    const backend = createBackend({
      ...settingRoutes,
      'GET /api/admin/type-names': () => problem(500, 'internal'),
    });

    mountApp(backend.client, '/comment-settings', module);
    await heading('댓글 설정');
    expect(
      await screen.findByRole('rowheader', { name: /이름을 불러오지 못한 항목\(board-post\)/ }),
    ).toBeDefined();
    // 표가 나타나며 이름을 다시 물어도 화면이 불러오는 중으로 돌아가지 않는다
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)));
    expect(loadingShown()).toBe(false);
    expect(screen.getByRole('heading', { level: 1, name: '댓글 설정' })).toBeDefined();
    expect(backend.count('GET /api/admin/type-names')).toBeLessThanOrEqual(2);
  });

  it('금지어를 더하고 빈 칸은 보내지 않는다', async () => {
    const ADD = 'POST /api/admin/comment-settings/banned-words';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comment-settings': () =>
        json(200, [
          {
            type: 'board-post',
            menu: 'board',
            scope: '*',
            scopeLabel: null,
            audience: 'BOTH',
            memberReview: 'IMMEDIATE',
            guestReview: 'APPROVAL',
            customized: false,
            defaultAudience: 'BOTH',
            version: 0,
          },
        ]),
      'GET /api/admin/comment-settings/banned-words': () => json(200, []),
      'GET /api/admin/comment-settings/blocks': () => json(200, []),
      [ADD]: () => json(201, { id: 1, word: '도박', createdAt: '2026-12-01T00:00:00Z' }),
      'DELETE /api/admin/comment-settings/banned-words/1': () => empty(),
    });

    mountApp(backend.client, '/comment-settings', module);
    await heading('댓글 설정');

    expect(await screen.findByText('회원과 비회원')).toBeDefined();
    fireEvent.click(screen.getByRole('tab', { name: '금지어' }));
    fireEvent.click(screen.getByRole('button', { name: '금지어 추가' }));
    const dialog = within(await screen.findByRole('dialog', { name: '금지어 추가' }));
    fireEvent.click(dialog.getByRole('button', { name: '추가' }));
    expect(await dialog.findByText('금지어를 입력해 주세요.')).toBeDefined();
    expect(backend.count(ADD)).toBe(0);

    fireEvent.change(dialog.getByRole('textbox', { name: /금지어/ }), {
      target: { value: '도박' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '추가' }));
    expect(await actionFinished('금지어 "도박"을 추가했습니다.')).toBeDefined();
    await waitFor(() => {
      expect(backend.bodyOf(ADD)).toEqual({ word: '도박' });
    });
  });

  it('추가하지 않은 금지어나 바꾼 선택이 있으면 떠나기 전에 묻고, 버리거나 되돌리면 묻지 않는다', async () => {
    const backend = createBackend(settingRoutes);
    mountApp(backend.client, '/comment-settings?tab=words', module);
    await heading('댓글 설정');
    fireEvent.click(screen.getByRole('button', { name: '금지어 추가' }));
    const adding = within(await screen.findByRole('dialog', { name: '금지어 추가' }));
    fireEvent.change(adding.getByRole('textbox', { name: /금지어/ }), {
      target: { value: '도박' },
    });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(adding.getByRole('button', { name: '취소' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(adding.getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(asksBeforeUnload()).toBe(false);

    fireEvent.click(screen.getByRole('tab', { name: '댓글 작성과 검토 방식' }));
    fireEvent.click(screen.getByRole('button', { name: / 관리$/ }));
    fireEvent.click(screen.getByRole('menuitem', { name: '변경' }));
    const dialog = within(await screen.findByRole('dialog'));
    fireEvent.click(dialog.getByRole('radio', { name: '회원만' }));
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(dialog.getByRole('radio', { name: '회원과 비회원' }));
    expect(asksBeforeUnload()).toBe(false);
  });

  it('금지어는 주소로 그 탭을 바로 열고, 말의 일부로 검색하며 스무 개씩 나눠 보인다', async () => {
    const words = Array.from({ length: 25 }, (_, index) => ({
      id: index + 1,
      word: `금칙${String(index + 1).padStart(2, '0')}`,
      createdAt: '2026-12-01T00:00:00Z',
    }));
    const backend = createBackend({
      ...settingRoutes,
      'GET /api/admin/comment-settings/banned-words': () => json(200, words),
    });
    mountApp(backend.client, '/comment-settings?tab=words', module);
    await heading('댓글 설정');
    expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
      '댓글 작성과 검토 방식',
      '금지어',
      '차단한 방문자',
    ]);
    const rows = async () => {
      const table = within(await screen.findByRole('table', { name: /금지어 목록/ }));
      return table.getAllByRole('rowheader').map((cell) => cell.textContent);
    };
    expect(await rows()).toHaveLength(20);

    const search = screen.getByRole('search');
    fireEvent.change(within(search).getByRole('searchbox'), { target: { value: '칙25' } });
    fireEvent.submit(search);
    await waitFor(async () => {
      expect(await rows()).toEqual(['금지어금칙25']);
    });
  });

  it('회원이 없는 사이트: 회원 댓글의 열과 선택지가 없고, 비회원 댓글을 받는 곳도 차단한 방문자도 없으면 차단한 방문자 탭이 없다', async () => {
    const setting = {
      type: 'board-post',
      menu: 'board',
      scope: '*',
      scopeLabel: null,
      audience: 'OFF',
      memberReview: 'IMMEDIATE',
      guestReview: 'APPROVAL',
      customized: false,
      defaultAudience: 'OFF',
      version: 0,
      membersOnly: false,
    };
    const backend = createBackend({
      ...settingRoutes,
      'GET /api/admin/comment-settings': () => json(200, [setting]),
      [SETTINGS_STATUS]: () =>
        json(200, { blockedByTerms: false, blockedByPrivacy: false, guestsOnly: true }),
    });

    mountApp(backend.client, '/comment-settings', module);
    await heading('댓글 설정');
    expect(await screen.findByRole('columnheader', { name: '비회원 댓글' })).toBeDefined();
    expect(screen.queryByRole('columnheader', { name: '회원 댓글' })).toBeNull();
    expect(screen.getByRole('cell', { name: '해당 없음' })).toBeDefined();
    await waitFor(() => {
      expect(backend.count('GET /api/admin/comment-settings/blocks')).toBe(1);
    });
    expect(screen.queryByRole('tab', { name: '차단한 방문자' })).toBeNull();
    expect(screen.queryByRole('region', { name: '차단한 방문자', hidden: true })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: / 관리$/ }));
    fireEvent.click(screen.getByRole('menuitem', { name: '변경' }));
    const dialog = within(await screen.findByRole('dialog'));
    expect(dialog.getAllByRole('radio').map((radio) => radio.getAttribute('value'))).toEqual([
      'OFF',
      'GUESTS',
    ]);
    // 비회원 댓글을 받기로 고르면 그 검토 방식을 묻는다
    // 선택을 변경하고 닫으려 하면 묻는다
    fireEvent.click(dialog.getByRole('radio', { name: '비회원만' }));
    fireEvent.click(dialog.getByRole('button', { name: '취소' }));
    fireEvent.click(dialog.getByRole('button', { name: '계속 입력' }));
    expect(dialog.getByRole<HTMLInputElement>('radio', { name: '비회원만' }).checked).toBe(true);
    expect(dialog.getByRole('radio', { name: '승인 후 공개' })).toBeDefined();
  });

  it('변경 대화상자: 비회원이 쓸 수 있게 고를 때만 처리방침 갱신과 이용약관의 안내를 보이고, 버튼은 취소가 먼저다. 저장 결과는 표 아래에 보인다', async () => {
    const SAVE = 'PUT /api/admin/comment-settings';
    const backend = createBackend({
      [SAVE]: () => empty(),
      [ME]: () => json(200, admin()),
      'GET /api/admin/comment-settings': () =>
        json(200, [
          {
            type: 'board-post',
            menu: 'board',
            scope: '*',
            scopeLabel: null,
            audience: 'MEMBERS',
            memberReview: 'IMMEDIATE',
            guestReview: 'APPROVAL',
            customized: false,
            defaultAudience: 'MEMBERS',
            version: 0,
          },
        ]),
      'GET /api/admin/comment-settings/banned-words': () => json(200, []),
      'GET /api/admin/comment-settings/blocks': () => json(200, []),
    });

    mountApp(backend.client, '/comment-settings', module);
    await heading('댓글 설정');

    fireEvent.click(await screen.findByRole('button', { name: / 관리$/ }));
    fireEvent.click(screen.getByRole('menuitem', { name: '변경' }));
    const dialog = within(await screen.findByRole('dialog'));
    const guide =
      /개인정보 처리방침이 .*비회원에게서 받는 개인정보.* 다루는 새 버전을 시행할 때까지 비회원 댓글을 받지 않습니다/;
    const terms = /그 조항을 추가한 새 버전을 시행할 때까지 비회원 댓글을 받지 않습니다/;
    expect(dialog.queryByText(guide)).toBeNull();
    expect(dialog.queryByText(terms)).toBeNull();

    fireEvent.click(dialog.getByRole('radio', { name: '비회원만' }));
    expect(dialog.getByText(guide)).toBeDefined();
    expect(dialog.getByText(terms)).toBeDefined();
    fireEvent.click(dialog.getByRole('radio', { name: '회원과 비회원' }));
    expect(dialog.getByText(guide)).toBeDefined();
    expect(dialog.getByText(terms)).toBeDefined();
    fireEvent.click(dialog.getByRole('radio', { name: '댓글을 받지 않음' }));
    expect(dialog.queryByText(guide)).toBeNull();
    expect(dialog.queryByText(terms)).toBeNull();

    const names = dialog
      .getAllByRole('button')
      .map((button) => button.textContent.trim())
      .filter((name) => name !== '');
    expect(names.slice(-2)).toEqual(['취소', '저장']);
    fireEvent.click(dialog.getByRole('button', { name: '저장' }));
    expect(await actionFinished(/저장했습니다/)).toBeDefined();
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(backend.count(SAVE)).toBe(1);
  });
});

describe('댓글 관리의 검색', () => {
  it('내용이나 작성자로 찾고 상태와 함께 쓴다. 찾은 것이 없으면 조건을 바꿔 보라고 한다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/comments?page=1&size=20&status=PENDING': () => json(200, page([])),
      'GET /api/admin/comments?page=1&size=20&q=%EC%A3%BC%EC%B0%A8': () =>
        json(200, page([comment({ status: 'PUBLISHED', body: '주차장이 있나요?' })])),
      'GET /api/admin/comments?page=1&size=20&q=%EC%97%86%EC%9D%8C': () => json(200, page([])),
    });
    mountApp(backend.client, '/comments', module);
    await heading('댓글 관리');
    expect(await screen.findByText('승인을 기다리는 댓글이 없습니다.')).toBeDefined();

    const form = within(screen.getByRole('search', { name: '댓글 검색 조건' }));
    const box = form.getByRole<HTMLInputElement>('searchbox', { name: '검색어' });
    chooseOption(form.getByRole('combobox', { name: '상태' }), '');
    fireEvent.change(box, { target: { value: ' 주차 ' } });
    fireEvent.click(form.getByRole('button', { name: '적용' }));
    expect(await screen.findByRole('link', { name: '주차장이 있나요?' })).toBeDefined();
    expect(new URLSearchParams(window.location.search).get('q')).toBe('주차');

    fireEvent.change(box, { target: { value: '없음' } });
    fireEvent.click(form.getByRole('button', { name: '적용' }));
    expect(
      await screen.findByText('조건에 맞는 댓글이 없습니다. 상태나 검색어를 변경해 주세요.'),
    ).toBeDefined();
  });
});
