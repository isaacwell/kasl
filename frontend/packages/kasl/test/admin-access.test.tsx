// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { IpAccessStatusView, IpRuleView } from '../src/api/types.ts';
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
  refusedFirst,
  retryInDialog,
  openDialog,
  escapeToOpener,
} from './admin-fixtures.tsx';
import { chooseOption } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

const security = (overrides: Parameters<typeof me>[0] = {}) =>
  me({ superAdminFeatures: [{ key: 'security-settings', label: 'IP 접근 제어' }], ...overrides });
const STATUS = 'GET /api/admin/access-rules/status';
const LIST = 'GET /api/admin/access-rules?page=1&size=20';
const ADD = 'POST /api/admin/access-rules';
const DOMESTIC = 'PUT /api/admin/access-rules/domestic-only';
const REMOVE = 'DELETE /api/admin/access-rules/3';

const status = (overrides: Partial<IpAccessStatusView> = {}): IpAccessStatusView => ({
  currentIp: '203.0.113.10',
  currentIpDomestic: true,
  domesticOnly: true,
  domesticOnlyEnforced: true,
  allowOnlyRules: 0,
  allowOnlyEndsAt: null,
  krList: {
    configured: true,
    available: true,
    ipv4Ranges: 1842,
    ipv6Ranges: 196,
    loadedAt: '2026-11-26T15:30:00Z',
    fileModifiedAt: '2026-11-26T15:00:00Z',
    problem: null,
    lastUpdate: null,
  },
  ...overrides,
});
const rule = (overrides: Partial<IpRuleView> = {}): IpRuleView => ({
  id: 3,
  kind: 'BLOCK',
  range: '198.51.100.77',
  scope: 'ADMIN',
  expiresAt: null,
  expired: false,
  reason: '로그인 시도 반복',
  createdBy: 1,
  createdAt: '2026-11-25T01:00:00Z',
  ...overrides,
});
const page = (items: IpRuleView[]) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages: 1,
});
const routes = () => ({
  [ME]: () => json(200, security()),
  [STATUS]: () => json(200, status()),
  [LIST]: () => json(200, page([rule()])),
});
const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
const addForm = () => openDialog('규칙 추가');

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

describe('IP 접근 제어', () => {
  it('지금 상태(접속한 IP, 국내만, 국내 IP 목록)와 규칙 목록을 보인다', async () => {
    const backend = createBackend(routes());

    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');

    const state = within(screen.getByRole('region', { name: '현재 상태' }));
    expect(state.getByText('203.0.113.10 (국내)')).toBeDefined();
    expect(state.getByText('사용', { exact: true })).toBeDefined();
    expect(state.getByText(/IPv4 대역 1842개, IPv6 대역 196개/)).toBeDefined();
    const table = within(await screen.findByRole('table', { name: /IP 규칙/ }));
    const row = within(
      table.getByRole('rowheader', { name: '198.51.100.77' }).closest('tr') as HTMLElement,
    );
    expect(
      row
        .getAllByRole('cell')
        .map((cell) => cell.textContent)
        .slice(0, 4),
    ).toEqual(['종류차단', '적용 범위관리자 화면', '만료만료 없음', '사유로그인 시도 반복']);
  });

  it('규칙 목록이 늦게 와도 표가 늘어 아래를 밀지 않게 모두 온 뒤 한 번에 보인다', async () => {
    const list = heldRoute(() => json(200, page([rule()])));
    const backend = createBackend({ ...routes(), [LIST]: list.route });
    mountApp(backend.client, '/access-rules');
    // 규칙 목록은 상태가 온 뒤에 묻는다
    await waitFor(() => {
      expect(backend.count(LIST)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('region', { name: '규칙 목록', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('region', { name: '규칙 목록' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      list.release();
      await Promise.resolve();
    });
    await heading('IP 접근 제어');
    expect(screen.getByRole('button', { name: '규칙 추가' })).toBeDefined();
    expect(screen.getByRole('table', { name: /IP 규칙/ })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('"국내만"이 켜져 있어도 적용되지 않으면 경고를 보인다(조용히 열려 있지 않게)', async () => {
    const backend = createBackend({
      ...routes(),
      [STATUS]: () =>
        json(
          200,
          status({
            currentIpDomestic: null,
            domesticOnlyEnforced: false,
            krList: { ...status().krList, available: false, problem: 'MISSING' },
          }),
        ),
    });

    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');

    expect(screen.getByText('"국내만" 규칙이 적용되지 않고 있습니다')).toBeDefined();
    expect(screen.getByText(/목록 파일이 없습니다/)).toBeDefined();
    expect(screen.getByText('203.0.113.10 (국내인지 확인할 수 없음)')).toBeDefined();
  });

  it('규칙 추가: 예외 허용은 만료일이 없으면 보내지 않는다. 적용 범위는 차단에만 있다', async () => {
    const backend = createBackend({ ...routes(), [ADD]: () => json(201, rule({ id: 9 })) });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    const form = addForm();

    expect(form.getByRole('combobox', { name: '적용 범위' })).toBeDefined();
    chooseOption(form.getByRole('combobox', { name: '종류' }), 'ALLOW_EXCEPTION');
    expect(form.queryByRole('combobox', { name: '적용 범위' })).toBeNull();
    // 비운 채로 누르면 필수 칸을 모두 한 번에 알리고 초점은 첫 칸으로 간다
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));
    const range = form.getByRole('textbox', { name: /IP 주소나 대역/ });
    const until = form.getByLabelText(/만료일/);
    for (const field of [range, until, form.getByRole('textbox', { name: /사유/ })]) {
      expect(field.getAttribute('aria-invalid')).toBe('true');
    }
    expect(document.activeElement).toBe(range);

    fireEvent.change(range, { target: { value: '2001:db8::/48' } });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    expect(form.getByText('예외 허용의 만료일을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(until);
    expect(backend.count(ADD)).toBe(0);

    fireEvent.change(until, { target: { value: '2026-12-31' } });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), { target: { value: '출장' } });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    await waitFor(() => {
      expect(backend.bodyOf(ADD)).toEqual({
        kind: 'ALLOW_EXCEPTION',
        range: '2001:db8::/48',
        scope: 'ADMIN',
        expiresAt: '2026-12-31T15:00:00.000Z',
        reason: '출장',
      });
    });
    // 대화상자를 닫고 같은 화면에 머무르므로 목록 위 상태 줄이 시각과 함께 알린다
    const done = await screen.findByText(/에 .*규칙 198\.51\.100\.77을 추가했습니다\.$/);
    expect(done.getAttribute('data-kasl-action-status')).toBe('done');
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByRole('region', { name: '알림' })?.textContent ?? '').not.toContain(
      '198.51.100.77을 추가했습니다',
    );
  });

  it('지금 접속한 IP가 막히는 규칙이면(409 ip-self-lockout) 저장되지 않았다는 서버의 글을 대화상자 안에 보이고 입력을 둔다', async () => {
    const backend = createBackend({ ...routes(), [ADD]: () => problem(409, 'ip-self-lockout') });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    const form = addForm();

    fireEvent.change(form.getByRole('textbox', { name: /IP 주소나 대역/ }), {
      target: { value: '203.0.113.0/24' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), { target: { value: '시험' } });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    expect(await form.findByText('detail of ip-self-lockout')).toBeDefined();
    expect(form.getByRole<HTMLInputElement>('textbox', { name: /IP 주소나 대역/ }).value).toBe(
      '203.0.113.0/24',
    );
  });

  it('저장 전 미리 보기: 저장하지 않고 지금 접속한 IP가 막히는지 묻고, 입력을 바꾸면 결과를 감춘다', async () => {
    const CHECK = 'POST /api/admin/access-rules/check';
    const backend = createBackend({
      ...routes(),
      [CHECK]: (body) =>
        json(200, {
          currentIp: '203.0.113.10',
          wouldBlock: (body as { range: string }).range === '203.0.113.0/24',
          verdict: 'BLOCKED',
        }),
    });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    const form = addForm();
    const range = form.getByRole('textbox', { name: /IP 주소나 대역/ });

    fireEvent.change(range, { target: { value: '203.0.113.0/24' } });
    fireEvent.click(form.getByRole('button', { name: '저장 전 미리 보기' }));

    expect(
      await form.findByText(/이 규칙을 추가하면 현재 접속한 IP\(203\.0\.113\.10\)가 차단됩니다/),
    ).toBeDefined();
    expect(backend.bodyOf(CHECK)).toEqual({
      change: 'ADD_RULE',
      kind: 'BLOCK',
      range: '203.0.113.0/24',
      scope: 'ADMIN',
    });
    expect(backend.count(ADD)).toBe(0);
    // 입력을 바꾸면 앞의 결과는 그 입력의 것이 아니다
    fireEvent.change(range, { target: { value: '198.51.100.0/24' } });
    expect(form.queryByText(/이 규칙을 추가하면 현재 접속한 IP/)).toBeNull();
    fireEvent.click(form.getByRole('button', { name: '저장 전 미리 보기' }));
    expect(await form.findByText(/관리자 화면에 들어올 수 있습니다/)).toBeDefined();
  });

  it('저장이 거절된 이유는 칸을 고치거나 미리 보기를 다시 하면 사라진다: 앞의 오류와 새 결과가 함께 보이지 않는다', async () => {
    const backend = createBackend({
      ...routes(),
      [ADD]: () => problem(409, 'ip-self-lockout'),
      'POST /api/admin/access-rules/check': () =>
        json(200, { currentIp: '203.0.113.10', wouldBlock: false, verdict: 'ALLOWED' }),
    });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    const form = addForm();
    const range = form.getByRole('textbox', { name: /IP 주소나 대역/ });
    const refused = async () => {
      fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));
      expect(await form.findByText('detail of ip-self-lockout')).toBeDefined();
    };
    fireEvent.change(range, { target: { value: '203.0.113.0/24' } });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), { target: { value: '시험' } });
    await refused();

    fireEvent.click(form.getByRole('button', { name: '저장 전 미리 보기' }));
    expect(await form.findByText(/관리자 화면에 들어올 수 있습니다/)).toBeDefined();
    expect(form.queryByText('detail of ip-self-lockout')).toBeNull();

    await refused();
    fireEvent.change(range, { target: { value: '198.51.100.0/24' } });
    expect(form.queryByText('detail of ip-self-lockout')).toBeNull();
  });

  it('규칙이 없어도 [규칙 추가]가 있고, 누르면 첫 칸으로, Esc로 닫으면 연 버튼으로 초점이 간다', async () => {
    const backend = createBackend({ ...routes(), [LIST]: () => json(200, page([])) });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    expect(
      screen.getByText('규칙이 없습니다. 위의 [규칙 추가]에서 추가할 수 있습니다.'),
    ).toBeDefined();

    const form = addForm();
    await waitFor(() => {
      expect(document.activeElement).toBe(form.getByRole('combobox', { name: '종류' }));
    });
    await escapeToOpener('규칙 추가');
    expect(backend.count(ADD)).toBe(0);
  });

  it('입력한 내용이 있으면 닫기 전에 묻고, 계속 입력하면 내용이 남으며, 저장하지 않고 닫으면 버린다', async () => {
    const backend = createBackend(routes());
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    const form = addForm();
    const range = form.getByRole<HTMLInputElement>('textbox', { name: /IP 주소나 대역/ });
    fireEvent.change(range, { target: { value: '198.51.100.0/24' } });
    range.focus();

    fireEvent.click(form.getByRole('button', { name: '취소' }));
    expect(
      form.getByText('저장하지 않은 내용이 있습니다. 닫으면 입력한 내용이 사라집니다.'),
    ).toBeDefined();
    const keep = form.getByRole('button', { name: '계속 입력' });
    expect(document.activeElement).toBe(keep);
    fireEvent.click(keep);
    expect(document.activeElement).toBe(range);
    expect(range.value).toBe('198.51.100.0/24');

    // Esc로 물은 뒤 다시 Esc를 눌러도 입력한 내용을 버리지 않는다
    fireEvent.keyDown(range, { key: 'Escape' });
    fireEvent.keyDown(form.getByRole('button', { name: '계속 입력' }), { key: 'Escape' });
    expect(range.value).toBe('198.51.100.0/24');

    fireEvent.click(form.getByRole('button', { name: '취소' }));
    fireEvent.click(form.getByRole('button', { name: '저장하지 않고 닫기' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '규칙 추가' }));
    expect(addForm().getByRole<HTMLInputElement>('textbox', { name: /IP 주소나 대역/ }).value).toBe(
      '',
    );
    expect(backend.count(ADD)).toBe(0);
  });

  it('서버의 칸 오류(range)는 그 칸 옆에 보이고 초점을 옮긴다', async () => {
    const backend = createBackend({
      ...routes(),
      [ADD]: () =>
        problem(400, 'validation', {
          errors: [{ field: 'range', message: 'IP 주소나 대역(CIDR)의 표기가 맞지 않습니다.' }],
        }),
    });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    const form = addForm();

    fireEvent.change(form.getByRole('textbox', { name: /IP 주소나 대역/ }), {
      target: { value: 'abc' },
    });
    fireEvent.change(form.getByRole('textbox', { name: /사유/ }), { target: { value: '시험' } });
    fireEvent.click(form.getByRole('button', { name: '규칙 추가' }));

    expect(await form.findByText('IP 주소나 대역(CIDR)의 표기가 맞지 않습니다.')).toBeDefined();
    expect(document.activeElement).toBe(form.getByRole('textbox', { name: /IP 주소나 대역/ }));
  });

  it('전용 허용이 모두 만료되는 시각을 상태에 보이고, 만료일을 정한 전용 허용을 추가할 때 제한이 풀린다고 알린다', async () => {
    const backend = createBackend({
      ...routes(),
      [STATUS]: () =>
        json(200, status({ allowOnlyRules: 2, allowOnlyEndsAt: '2026-12-31T15:00:00Z' })),
    });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    expect(document.querySelector('[data-kasl-allow-only="2"]')?.textContent).toMatch(
      /^2건 적용 중\(2026\. 12\. 31\.까지 적용되고 모두 만료되면 다른 IP에서도 접속할 수 있음\)$/,
    );

    fireEvent.click(screen.getByRole('button', { name: '규칙 추가' }));
    const dialog = within(await screen.findByRole('dialog', { name: '규칙 추가' }));
    chooseOption(dialog.getByLabelText(/^종류/), 'ALLOW_ONLY');
    expect(dialog.queryByText(/전용 허용이 모두 만료되면 제한이 풀려/)).toBeNull();
    fireEvent.click(dialog.getByRole('radio', { name: '만료일 정함' }));
    expect(dialog.getByText(/전용 허용이 모두 만료되면 제한이 풀려/)).toBeDefined();
  });

  it('마지막 전용 허용을 삭제하려 하면 제한이 풀린다고 먼저 알린다', async () => {
    const backend = createBackend({
      ...routes(),
      [STATUS]: () => json(200, status({ allowOnlyRules: 1 })),
      [LIST]: () => json(200, page([rule({ kind: 'ALLOW_ONLY' })])),
    });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');
    fireEvent.click(await screen.findByRole('button', { name: '전용 허용 198.51.100.77 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '규칙 삭제' }));
    const dialog = within(screen.getByRole('dialog', { name: '규칙 삭제' }));
    expect(dialog.getByText(/적용 중인 전용 허용이 이 규칙뿐입니다/)).toBeDefined();
  });

  it('규칙 삭제는 사유를 본문으로 보낸다', async () => {
    const backend = createBackend({ ...routes(), [REMOVE]: refusedFirst(() => empty()) });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');

    fireEvent.click(await screen.findByRole('button', { name: '차단 198.51.100.77 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '규칙 삭제' }));
    const dialog = within(screen.getByRole('dialog', { name: '규칙 삭제' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '차단 해제 요청' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '규칙 삭제' }));
    await retryInDialog('규칙 삭제');

    expect((await notice()).getByText('198.51.100.77 규칙을 삭제했습니다.')).toBeDefined();
    expect(backend.bodyOf(REMOVE)).toEqual({ reason: '차단 해제 요청' });
  });

  it('"국내만" 끄기는 사유를 받고, 거부되면(409) 열어 둔 대화상자에 서버의 글을 보인다', async () => {
    let lockout = true;
    const backend = createBackend({
      ...routes(),
      [DOMESTIC]: () =>
        lockout
          ? problem(409, 'ip-self-lockout')
          : json(200, status({ domesticOnly: false, domesticOnlyEnforced: false })),
    });
    mountApp(backend.client, '/access-rules');
    await heading('IP 접근 제어');

    fireEvent.click(screen.getByRole('button', { name: '국내 IP만 허용 해제' }));
    const dialog = within(screen.getByRole('dialog', { name: '국내 IP만 허용 해제' }));
    fireEvent.change(dialog.getByRole('textbox', { name: /사유/ }), {
      target: { value: '해외 행사' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '국내 IP만 허용 해제' }));
    // 저장되지 않았다: 열어 둔 대화상자 안에 이유를 보이고 입력한 사유도 남긴다
    const open = within(await screen.findByRole('dialog', { name: '국내 IP만 허용 해제' }));
    expect(await open.findByText('detail of ip-self-lockout')).toBeDefined();
    expect(open.getByRole<HTMLTextAreaElement>('textbox', { name: /사유/ }).value).toBe(
      '해외 행사',
    );
    expect(backend.bodyOf(DOMESTIC)).toEqual({ enabled: false, reason: '해외 행사' });

    lockout = false;
    fireEvent.click(open.getByRole('button', { name: '국내 IP만 허용 해제' }));
    expect(await screen.findByRole('button', { name: '국내 IP만 허용' })).toBeDefined();
    expect(
      within(screen.getByRole('region', { name: '현재 상태' })).getByText('사용하지 않음'),
    ).toBeDefined();
  });
});
