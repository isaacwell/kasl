// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { normalizeRecoveryCode } from '../src/admin/auth/RecoveryPage.tsx';
import { captureLinkToken, clearLinkToken } from '../src/admin/auth/link-token.ts';
import { type AdminNavItem, resolveNav } from '../src/admin/index.ts';
import type { AdminMe } from '../src/api/index.ts';
import {
  BASE,
  ME,
  createBackend,
  creationKey,
  credentialJson,
  empty,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
  session,
  stubPasskey,
  actionFinished,
  asksBeforeUnload,
  leavingIsAsked,
} from './admin-fixtures.tsx';
import { expectCloseGuarded } from './close-guard.ts';
import { unmountAll } from './mounted.ts';
import { expectVisibleText } from './visible-helpers.ts';

const ANONYMOUS = { [ME]: () => problem(401, 'unauthenticated') };
const PASSKEYS = 'GET /api/admin/me/passkeys';
const CODES = 'GET /api/admin/me/recovery-codes';
const passkeyList = [
  {
    id: 3,
    name: '사무실 PC',
    createdAt: '2026-01-01T00:00:00Z',
    lastUsedAt: null,
    suspended: false,
    synced: false,
    current: true,
  },
  {
    id: 4,
    name: '내 휴대폰',
    createdAt: '2026-01-02T00:00:00Z',
    lastUsedAt: null,
    suspended: false,
    synced: true,
    current: false,
  },
];
const accountRoutes = (overrides: Partial<AdminMe> = {}) => ({
  [ME]: () => json(200, me(overrides)),
  [PASSKEYS]: () => json(200, passkeyList),
  [CODES]: () =>
    json(200, {
      remaining: overrides.recoveryCodesRemaining ?? 10,
      low: (overrides.recoveryCodesRemaining ?? 10) <= 3,
    }),
});

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  Reflect.deleteProperty(navigator, 'credentials');
  clearLinkToken();
  document.body.replaceChildren();
  document.head.replaceChildren();
  document.documentElement.removeAttribute('data-kasl-print');
  window.history.replaceState(null, '', '/');
});

describe('링크의 토큰', () => {
  it('읽은 주소의 화면에만 내주고, 다른 화면으로 옮기면 버린다', () => {
    window.history.replaceState(null, '', `${BASE}/setup#tok-1`);
    expect(captureLinkToken()).toBe('tok-1');
    expect(window.location.hash).toBe('');

    window.history.replaceState(null, '', `${BASE}/recovery`);
    expect(captureLinkToken()).toBeNull();
    window.history.replaceState(null, '', `${BASE}/setup`);
    expect(captureLinkToken()).toBeNull();
  });
});

describe('이메일의 링크로 연 화면을 새로 고쳤을 때', () => {
  const reopened = () => document.querySelector('[data-kasl-link-reopen]');
  const REOPEN = /이메일의 링크로 여는 화면입니다\. .*받은 이메일의 링크를 다시 눌러 주세요/;
  /** 새로 고침: 메모리의 토큰은 없어지고 탭 저장소의 경로만 남는다 */
  const refresh = (path: string) => {
    unmountAll();
    cleanup();
    document.body.replaceChildren();
    window.sessionStorage.setItem('kasl.link-opened', `${BASE}${path}`);
  };
  afterEach(() => {
    window.sessionStorage.clear();
  });

  it('설정 화면: 쓸 수 없는 링크가 아니라 받은 링크를 다시 눌러 달라고 알린다', async () => {
    const backend = createBackend(ANONYMOUS);
    refresh('/setup');
    mountApp(backend.client, '/setup');

    await waitFor(() => {
      expect(reopened()?.textContent).toMatch(REOPEN);
    });
    expect(screen.queryByText('사용할 수 없는 링크입니다')).toBeNull();
  });

  it('설정 화면: 처음부터 링크 없이 열면 쓸 수 없는 링크라고 알린다', async () => {
    mountApp(createBackend(ANONYMOUS).client, '/setup');

    expect(await screen.findByText('사용할 수 없는 링크입니다')).toBeDefined();
    expect(reopened()).toBeNull();
  });

  it('설정 화면: 서버가 쓸 수 없다고 한 링크는 새로 고쳐도 다시 열라고 하지 않는다', async () => {
    const backend = createBackend({
      ...ANONYMOUS,
      'POST /api/admin/setup/options': () => problem(404, 'not-found'),
    });
    mountApp(backend.client, '/setup#old-token');

    expect(await screen.findByText('사용할 수 없는 링크입니다')).toBeDefined();
    await waitFor(() => {
      expect(window.sessionStorage.getItem('kasl.link-opened')).toBeNull();
    });
  });

  it('복구 화면: 입력 폼 위에 받은 링크를 다시 눌러 달라고 알리고, 처음부터 링크 없이 열면 폼만 보인다', async () => {
    mountApp(createBackend(ANONYMOUS).client, '/recovery');
    await heading('복구 코드로 로그인');
    expect(reopened()).toBeNull();

    refresh('/recovery');
    mountApp(createBackend(ANONYMOUS).client, '/recovery');
    await heading('복구 코드로 로그인');
    expect(reopened()?.textContent).toMatch(REOPEN);
    expect(screen.getByLabelText(/아이디/)).toBeDefined();
  });

  it('기기 추가 화면은 이메일의 링크가 아니므로 링크를 다시 만드는 곳을 알린다', async () => {
    refresh('/device');
    mountApp(createBackend(ANONYMOUS).client, '/device');

    expect(await screen.findByText('사용할 수 없는 링크입니다')).toBeDefined();
    expect(reopened()).toBeNull();
  });
});

describe('복구 코드로 로그인: 입력 화면', () => {
  const REQUEST = 'POST /api/admin/auth/recovery/request';
  const fill = async (username: string, code: string) => {
    await heading('복구 코드로 로그인');
    fireEvent.change(screen.getByLabelText(/아이디/), { target: { value: username } });
    fireEvent.change(screen.getByLabelText(/복구 코드/), { target: { value: code } });
    fireEvent.click(screen.getByRole('button', { name: '확인 이메일 받기' }));
  };

  it('normalizeRecoveryCode: 붙임표·공백·대소문자를 가리지 않는다', () => {
    expect(normalizeRecoveryCode(' abcd-efgh jklm ')).toBe('ABCDEFGHJKLM');
  });

  it('형식 안내가 있고, 보내면 계정이 있든 없든 "메일을 확인하세요"를 보인다', async () => {
    const backend = createBackend({ ...ANONYMOUS, [REQUEST]: () => empty() });
    mountApp(backend.client, '/recovery');

    await fill(' manager ', 'abcd-efgh-jklm');

    const sent = await screen.findByRole('heading', { name: '이메일을 확인하세요' });
    await waitFor(() => {
      expect(document.activeElement).toBe(sent);
    });
    expect(backend.bodyOf(REQUEST)).toEqual({ username: 'manager', code: 'abcd-efgh-jklm' });
    expect(screen.getByText(/10분 동안 사용할 수 있는 확인 링크/)).toBeDefined();
  });

  it('코드 칸은 XXXX-XXXX-XXXX 형식을 안내하고 붙여넣기를 막지 않는다', async () => {
    const backend = createBackend(ANONYMOUS);
    mountApp(backend.client, '/recovery');
    await heading('복구 코드로 로그인');

    const code = screen.getByLabelText<HTMLInputElement>(/복구 코드/);
    const pasted = fireEvent.paste(code, { clipboardData: { getData: () => 'ABCD-EFGH-JKLM' } });

    expect(pasted).toBe(true);
    expect(screen.getByText(/XXXX-XXXX-XXXX 형식의 12자리/)).toBeDefined();
    expect(code.getAttribute('aria-describedby')).not.toBeNull();
  });

  it('비었거나 길이가 맞지 않으면 보내지 않고 칸 옆에 알린다', async () => {
    const backend = createBackend(ANONYMOUS);
    mountApp(backend.client, '/recovery');

    await fill('', 'ABCD');

    expect(screen.getByText('아이디를 입력해 주세요.')).toBeDefined();
    expect(screen.getByText(/복구 코드는 12자리입니다/)).toBeDefined();
    expect(document.activeElement).toBe(screen.getByLabelText(/아이디/));
    expect(backend.count(REQUEST)).toBe(0);
  });

  it('메일 장애(503)면 다른 관리자에게 요청하라고 알린다', async () => {
    const backend = createBackend({
      ...ANONYMOUS,
      [REQUEST]: () => problem(503, 'recovery-mail-unavailable'),
    });
    mountApp(backend.client, '/recovery');

    await fill('manager', 'ABCD-EFGH-JKLM');

    expect((await within(screen.getByRole('main')).findByRole('alert')).textContent).toContain(
      '지금은 복구 이메일을 보낼 수 없습니다.',
    );
    expect(screen.queryByText('이메일을 확인하세요')).toBeNull();
  });

  it('너무 많이 틀렸으면(429) 기다릴 시간을 알린다', async () => {
    const backend = createBackend({
      ...ANONYMOUS,
      [REQUEST]: () => problem(429, 'rate-limited', {}, { 'Retry-After': '1800' }),
    });
    mountApp(backend.client, '/recovery');

    await fill('manager', 'ABCD-EFGH-JKLM');

    expect((await within(screen.getByRole('main')).findByRole('alert')).textContent).toContain(
      '30분 뒤 다시 시도해 주세요.',
    );
  });
});

describe('복구 코드로 로그인: 확인 링크로 연 화면', () => {
  const CONFIRM = 'POST /api/admin/auth/recovery/confirm';
  const OPTIONS = 'POST /api/admin/auth/recovery/options';
  const REGISTER = 'POST /api/admin/auth/recovery/register';
  const sessionBody = {
    account: { username: 'manager', displayName: '김관리' },
    expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
    expiresInSeconds: 900,
    extensionsLeft: 10,
  };
  const options = {
    account: sessionBody.account,
    kind: 'RECOVERY_CONFIRM',
    emailRequired: false,
    publicKey: creationKey,
  };
  /** 등록 응답에 한 번만 실리는 새 복구 코드 */
  const newCodes = Array.from({ length: 10 }, (_unused, index) => `NEW1-000${index}-CODE`);

  it('링크를 여는 것만으로는 확인하지 않는다. [복구 계속]을 눌러야 코드를 쓴다', async () => {
    const backend = createBackend({ ...ANONYMOUS, [CONFIRM]: () => json(200, sessionBody) });
    mountApp(backend.client, '/recovery#confirm-token');

    await screen.findByRole('button', { name: '복구 계속' });

    expect(window.location.href).not.toContain('confirm-token');
    expect(backend.count(CONFIRM)).toBe(0);
    expect(screen.getByText(/새 패스키는 이 브라우저에서 등록하고/)).toBeDefined();
  });

  it('계속하기 전에 기존 패스키가 모두 무효가 된다고 알린다', async () => {
    const backend = createBackend(ANONYMOUS);
    mountApp(backend.client, '/recovery#confirm-token');

    await screen.findByRole('button', { name: '복구 계속' });

    expect(screen.getByText(/기존 패스키는 모두 무효가 되고/)).toBeDefined();
  });

  it('메일을 기다리던 화면에 확인 링크를 붙여 넣으면(주소의 # 뒤만 바뀐다) 토큰을 읽어 확인 화면으로 바꾼다', async () => {
    const backend = createBackend({
      ...ANONYMOUS,
      [CONFIRM]: () => json(200, sessionBody),
    });
    mountApp(backend.client, '/recovery');
    await screen.findByRole('button', { name: '확인 이메일 받기' });
    expect(screen.queryByRole('button', { name: '복구 계속' })).toBeNull();

    // 같은 탭의 주소 표시줄에 링크를 붙여 넣은 것: 화면을 새로 받지 않고 hashchange만 난다
    act(() => {
      window.history.replaceState(window.history.state, '', `${BASE}/recovery#pasted-token`);
      window.dispatchEvent(new HashChangeEvent('hashchange'));
    });

    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));
    await waitFor(() => {
      expect(backend.count(CONFIRM)).toBe(1);
    });
    expect(backend.bodyOf(CONFIRM)).toEqual({ token: 'pasted-token' });
    expect(window.location.href).not.toContain('pasted-token');
  });

  it('확인 → 패스키 이름 → 등록 → 새 패스키로 로그인하라고 안내한다', async () => {
    const passkey = stubPasskey();
    const backend = createBackend({
      ...ANONYMOUS,
      [CONFIRM]: () => json(200, sessionBody),
      [OPTIONS]: () => json(200, options),
      [REGISTER]: () => json(200, { recoveryCodes: newCodes }),
    });
    mountApp(backend.client, '/recovery#confirm-token');

    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));
    await screen.findByRole('heading', { name: '새 패스키 등록' });
    expect(backend.bodyOf(CONFIRM)).toEqual({ token: 'confirm-token' });
    expect(screen.getByText(/까지 등록해야 합니다/)).toBeDefined();
    expect(screen.getByText(/남은 연장 10번/)).toBeDefined();
    expect(screen.getByRole('button', { name: '시간 연장' })).toBeDefined();
    fireEvent.change(screen.getByLabelText(/패스키 이름/), { target: { value: '새 휴대폰' } });
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    const done = await screen.findByRole('heading', { name: '새 패스키를 등록했습니다' });
    await waitFor(() => {
      expect(document.activeElement).toBe(done);
    });
    expect(passkey.create).toHaveBeenCalledOnce();
    expect(backend.bodyOf(REGISTER)).toEqual({ name: '새 휴대폰', credential: credentialJson });
    expect(screen.getByText(/새 패스키로 로그인해 주세요/)).toBeDefined();
    expect(screen.getByText(/패스키를 하나 더 등록하세요/)).toBeDefined();
    // 복구 코드를 보관했다고 체크해야 넘어간다
    const go = screen.getByRole('button', { name: '로그인 화면으로' });
    expect(go.getAttribute('aria-disabled')).toBe('true');
    expect(screen.getByRole('checkbox', { name: '복구 코드를 보관했습니다' })).toBeDefined();
  });

  it('등록을 마치면 기존 패스키가 무효가 됐다고 알리고 새 복구 코드 10개를 보인다', async () => {
    stubPasskey();
    const backend = createBackend({
      ...ANONYMOUS,
      [CONFIRM]: () => json(200, sessionBody),
      [OPTIONS]: () => json(200, options),
      [REGISTER]: () => json(200, { recoveryCodes: newCodes }),
    });
    mountApp(backend.client, '/recovery#confirm-token');

    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));
    await screen.findByRole('heading', { name: '새 패스키 등록' });
    fireEvent.change(screen.getByLabelText(/패스키 이름/), { target: { value: '새 휴대폰' } });
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    await screen.findByRole('heading', { name: '새 패스키를 등록했습니다' });
    expect(screen.getByText(/기존 패스키는 모두 무효가 되었습니다/)).toBeDefined();
    const codes = within(screen.getByRole('region', { name: '복구 코드를 지금 보관하세요' }));
    expect(codes.getAllByRole('listitem').map((item) => item.textContent)).toEqual(newCodes);
    expect(codes.getByRole('button', { name: '인쇄' })).toBeDefined();
    expect(codes.getByRole('button', { name: '복사' })).toBeDefined();
  });

  it('사용할 수 없는 링크(404)는 처음부터 다시 하라고 안내한다', async () => {
    const backend = createBackend(ANONYMOUS);
    mountApp(backend.client, '/recovery#gone');

    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));

    expect(await screen.findByText('사용할 수 없는 링크입니다')).toBeDefined();
    expect(screen.getByText(/복구 코드 입력부터 다시 해 주세요/)).toBeDefined();
  });

  it('제한 세션이 끝났으면(401 recovery-session-expired) 만료를 알리고 로그아웃 창은 띄우지 않는다', async () => {
    stubPasskey();
    const backend = createBackend({
      ...ANONYMOUS,
      [CONFIRM]: () => json(200, sessionBody),
      [OPTIONS]: () => problem(401, 'recovery-session-expired'),
    });
    mountApp(backend.client, '/recovery#confirm-token');
    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));
    fireEvent.change(await screen.findByLabelText(/패스키 이름/), { target: { value: '새 키' } });

    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    expect(await screen.findByText('복구 시간이 지났습니다')).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('[시간 연장]은 제한 세션을 서버에서 늘리고 남은 연장 횟수를 고친다', async () => {
    const EXTEND = 'POST /api/admin/auth/recovery/extend';
    const backend = createBackend({
      ...ANONYMOUS,
      [CONFIRM]: () => json(200, sessionBody),
      [EXTEND]: () =>
        json(200, {
          expiresAt: new Date(Date.now() + 15 * 60_000).toISOString(),
          expiresInSeconds: 900,
          extensionsLeft: 9,
        }),
    });
    mountApp(backend.client, '/recovery#confirm-token');
    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));
    await screen.findByRole('heading', { name: '새 패스키 등록' });

    fireEvent.click(screen.getByRole('button', { name: '시간 연장' }));

    expect(await screen.findByText(/남은 연장 9번/)).toBeDefined();
    expect(backend.count(EXTEND)).toBe(1);
  });

  it('15분이 지나면 묻지 않아도 만료를 알린다', async () => {
    const backend = createBackend({
      ...ANONYMOUS,
      [CONFIRM]: () =>
        json(200, { ...sessionBody, expiresAt: new Date().toISOString(), expiresInSeconds: 0 }),
    });
    mountApp(backend.client, '/recovery#confirm-token');

    fireEvent.click(await screen.findByRole('button', { name: '복구 계속' }));
    await screen.findByRole('heading', { name: '새 패스키 등록' });

    expect(await screen.findByText('복구 시간이 지났습니다')).toBeDefined();
  });
});

describe('이메일 확인 링크', () => {
  const VERIFY = 'POST /api/admin/auth/email/verify';

  it('토큰을 보내 확인하고 결과를 알린다', async () => {
    const backend = createBackend({ ...ANONYMOUS, [VERIFY]: () => empty() });

    mountApp(backend.client, '/verify-email#mail-token');

    expect(
      await screen.findByRole('heading', { name: '이메일 주소를 확인했습니다' }),
    ).toBeDefined();
    expect(backend.bodyOf(VERIFY)).toEqual({ token: 'mail-token' });
    expect(window.location.href).not.toContain('mail-token');
    expect(screen.getByRole('link', { name: '로그인 화면으로' })).toBeDefined();
  });

  it('사용할 수 없는 링크(404)는 다시 보내라고 안내한다', async () => {
    const backend = createBackend(ANONYMOUS);

    mountApp(backend.client, '/verify-email#used');

    expect(await screen.findByText(/내 계정에서 확인 이메일을 다시 보내 주세요/)).toBeDefined();
  });
});

describe('링크로 설정: 링크 종류별 안내', () => {
  const account = { username: 'manager', displayName: '김관리' };
  const mount = (path: string, key: string, kind: string) => {
    const backend = createBackend({
      ...ANONYMOUS,
      [key]: () => json(200, { account, kind, emailRequired: false, publicKey: creationKey }),
    });
    mountApp(backend.client, path);
    return backend;
  };

  it('초대, 재설정, 기기 추가의 안내가 다르다', async () => {
    mount('/setup#t', 'POST /api/admin/setup/options', 'RESET');

    expect(
      await screen.findByText(/이전에 등록한 패스키와 복구 코드는 이미 사용할 수 없습니다/),
    ).toBeDefined();
  });

  it('초대 링크는 초대 안내를 보인다', async () => {
    mount('/setup#t', 'POST /api/admin/setup/options', 'INVITE');

    expect(await screen.findByText(/관리자 계정에 초대받았습니다/)).toBeDefined();
  });

  it('기기 추가 링크(/device)는 기기 추가 주소로 확인하고, 마치면 복구 코드 없이 안내한다', async () => {
    stubPasskey();
    const backend = mount('/device#device-token', 'POST /api/admin/device/options', 'ADD_DEVICE');
    backend.routes['POST /api/admin/device/register'] = () => empty();

    expect(await screen.findByText(/이 기기에 패스키를 하나 더 등록합니다/)).toBeDefined();
    fireEvent.change(screen.getByLabelText(/패스키 이름/), { target: { value: '내 휴대폰' } });
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    expect(await screen.findByRole('heading', { name: '패스키를 등록했습니다' })).toBeDefined();
    expect(backend.bodyOf('POST /api/admin/device/register')).toEqual({
      token: 'device-token',
      name: '내 휴대폰',
      credential: credentialJson,
    });
    expect(screen.getByText(/이 기기의 패스키로 로그인할 수 있습니다/)).toBeDefined();
    expect(screen.queryByText('복구 코드')).toBeNull();
  });

  it('쓸 수 없는 기기 추가 링크는 링크를 다시 만드는 곳을 알린다', async () => {
    const backend = createBackend(ANONYMOUS);

    mountApp(backend.client, '/device#gone');

    expect(await screen.findByText(/내 계정에서 링크를 다시 만들어 주세요/)).toBeDefined();
  });
});

describe('내 계정: 다른 기기 추가', () => {
  const LINK = 'POST /api/admin/me/device-link';
  const url = 'https://example.org/mgr-7f3k2q/device#device-token-1';

  it('QR 코드와 같은 주소의 글자 링크를 함께 보이고, 닫으면 패스키 목록을 다시 불러온다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      [LINK]: () => json(200, { url, expiresAt: new Date(Date.now() + 600_000).toISOString() }),
    });
    mountApp(backend.client, '/account?tab=login');
    await heading('내 계정');
    const section = within(screen.getByRole('region', { name: '다른 기기 추가' }));

    fireEvent.click(section.getByRole('button', { name: '다른 기기 추가' }));

    const title = await section.findByRole('heading', { name: '새 기기에서 이 주소를 여세요' });
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    const qr = section.getByRole('img', { name: /QR 코드/ });
    expect(qr.querySelector('path')?.getAttribute('d')).toMatch(/^M/);
    expect(section.getByRole('link', { name: url }).getAttribute('href')).toBe(url);
    expect(section.getByText(/까지, 한 번만 사용할 수 있습니다/)).toBeDefined();
    const before = backend.count(PASSKEYS);
    fireEvent.click(section.getByRole('button', { name: '닫기' }));
    await waitFor(() => {
      expect(backend.count(PASSKEYS)).toBeGreaterThan(before);
    });
    expect(section.queryByRole('img')).toBeNull();
  });

  it('주 조회가 없어도 패스키 목록이 늦게 와 아래 버튼을 밀지 않게 구역의 첫 응답이 모두 온 뒤 한 번에 보인다', async () => {
    const passkeys = heldRoute(() => json(200, passkeyList));
    const backend = createBackend({ ...accountRoutes(), [PASSKEYS]: passkeys.route });
    mountApp(backend.client, '/account?tab=login');
    await waitFor(() => {
      expect(backend.count(PASSKEYS)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '다른 기기 추가', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '다른 기기 추가' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      passkeys.release();
      await Promise.resolve();
    });
    await heading('내 계정');
    expect(screen.getByRole('button', { name: '다른 기기 추가' })).toBeDefined();
    expect(screen.getByText('내 휴대폰')).toBeDefined();
    expect(loadingShown()).toBe(false);
  });

  it('끝나기 1분 전이면 남은 시간 경고를 화면에도 보인다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      [LINK]: () => json(200, { url, expiresAt: new Date(Date.now() + 60_300).toISOString() }),
    });
    mountApp(backend.client, '/account?tab=login');
    await heading('내 계정');
    const section = within(screen.getByRole('region', { name: '다른 기기 추가' }));

    fireEvent.click(section.getByRole('button', { name: '다른 기기 추가' }));
    await section.findByRole('img', { name: /QR 코드/ });

    await waitFor(() => {
      expectVisibleText('기기 추가 주소를 사용할 수 있는 시간이 1분 남았습니다.');
    });
    expect(section.getByRole('img', { name: /QR 코드/ })).toBeDefined();
  });

  it('시간이 지나면 QR 코드를 감추고 다시 만들라고 알린다(남은 시간을 계속 세지 않는다)', async () => {
    // 실제 시간을 기다리지 않고 시계를 넘긴다. 짧은 유효 시간을 주면 화면이 늦게 그려질 때 이미 지난 링크가 된다
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const validity = 5 * 60_000;
    const backend = createBackend({
      ...accountRoutes(),
      [LINK]: () => json(200, { url, expiresAt: new Date(Date.now() + validity).toISOString() }),
    });
    mountApp(backend.client, '/account?tab=login');
    await heading('내 계정');
    const section = within(screen.getByRole('region', { name: '다른 기기 추가' }));

    fireEvent.click(section.getByRole('button', { name: '다른 기기 추가' }));
    await section.findByRole('img', { name: /QR 코드/ });
    expect(section.queryByText(/기기 추가 주소의 시간이 지났습니다/)).toBeNull();

    // 그린 뒤에 걸리는 타이머가 걸린 다음 시계를 넘긴다
    await act(async () => {
      await Promise.resolve();
    });
    act(() => {
      vi.advanceTimersByTime(validity);
    });

    expect(section.getByText(/기기 추가 주소의 시간이 지났습니다/)).toBeDefined();
    expect(section.queryByRole('img')).toBeNull();
    expect(section.getByRole('button', { name: '새 주소 만들기' })).toBeDefined();
  });
});

describe('내 계정: 복구 코드', () => {
  const REGENERATE = 'POST /api/admin/me/recovery-codes/regenerate';
  const codes = Array.from({ length: 10 }, (_unused, index) => `NEWA-000${index}-CODE`);

  it('3개 이하이면 재발급을 권한다', async () => {
    const backend = createBackend(accountRoutes({ recoveryCodesRemaining: 3 }));

    mountApp(backend.client, '/account?tab=login');
    await heading('내 계정');

    const section = within(screen.getByRole('region', { name: '복구 코드' }));
    expect(await section.findByText(/남은 복구 코드가 3개 이하입니다/)).toBeDefined();
    expect(section.getByText('남은 복구 코드는 3개입니다.')).toBeDefined();
  });

  it('확인 대화상자를 거쳐 재발급하고 새 코드를 한 번만 보인다', async () => {
    const backend = createBackend({ ...accountRoutes(), [REGENERATE]: () => json(200, { codes }) });
    mountApp(backend.client, '/account?tab=login');
    await heading('내 계정');

    fireEvent.click(screen.getByRole('button', { name: '복구 코드 다시 발급' }));
    const confirm = within(screen.getByRole('alertdialog'));
    expect(
      confirm.getByText(/이전에 받은 코드는 남은 것까지 모두 사용할 수 없게 됩니다/),
    ).toBeDefined();
    expect(backend.count(REGENERATE)).toBe(0);
    fireEvent.click(confirm.getByRole('button', { name: '복구 코드 다시 발급' }));

    const title = await screen.findByRole('heading', { name: '새 복구 코드' });
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    expect(screen.getByText('NEWA-0009-CODE')).toBeDefined();
    // 인쇄할 때 코드 상자만 찍히게 표시한다
    expect(document.documentElement.hasAttribute('data-kasl-print')).toBe(true);
    expect(document.querySelector('[data-kasl-print-area]')?.textContent).toContain(
      'NEWA-0000-CODE',
    );
    // 코드를 저장소에 남기지 않는다
    expect(window.localStorage).toHaveLength(0);
    expect(window.sessionStorage).toHaveLength(0);

    fireEvent.click(screen.getByRole('button', { name: /보관했습니다/ }));
    await screen.findByRole('region', { name: '복구 코드' });
    expect(screen.queryByText('NEWA-0009-CODE')).toBeNull();
    expect(document.documentElement.hasAttribute('data-kasl-print')).toBe(false);
  });
});

describe('내 계정: 이메일 변경', () => {
  const EMAIL = 'POST /api/admin/me/email';

  it('새 주소로 확인 메일을 보내고 알린다. 형식이 틀리면 보내지 않는다', async () => {
    const backend = createBackend({ ...accountRoutes(), [EMAIL]: () => empty(202) });
    mountApp(backend.client, '/account');
    await heading('내 계정');

    fireEvent.click(screen.getByRole('button', { name: '이메일 변경' }));
    const dialog = within(screen.getByRole('dialog'));
    fireEvent.change(dialog.getByLabelText(/새 이메일 주소/), { target: { value: 'wrong' } });
    fireEvent.click(dialog.getByRole('button', { name: '확인 이메일 보내기' }));
    expect(dialog.getByText(/이메일 주소를 확인해 주세요/)).toBeDefined();
    expect(backend.count(EMAIL)).toBe(0);
    fireEvent.change(dialog.getByLabelText(/새 이메일 주소/), {
      target: { value: 'new@example.org' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '확인 이메일 보내기' }));

    expect(await actionFinished(/new@example.org 주소로 확인 이메일을 보냈습니다/)).toBeDefined();
    expect(backend.bodyOf(EMAIL)).toEqual({ email: 'new@example.org' });
  });

  it('새 주소를 입력하다 닫으면 묻고, 보낸 뒤 다시 열면 묻지 않고 닫힌다', async () => {
    const backend = createBackend({ ...accountRoutes(), [EMAIL]: () => empty(202) });
    mountApp(backend.client, '/account');
    await heading('내 계정');
    const open = () => {
      fireEvent.click(screen.getByRole('button', { name: '이메일 변경' }));
    };
    await expectCloseGuarded({
      name: '이메일 변경',
      open,
      field: (dialog) => dialog.getByLabelText(/새 이메일 주소/),
      value: 'new@example.org',
    });
    open();
    const dialog = within(screen.getByRole('dialog'));
    fireEvent.change(dialog.getByLabelText(/새 이메일 주소/), {
      target: { value: 'new@example.org' },
    });
    fireEvent.click(dialog.getByRole('button', { name: '확인 이메일 보내기' }));
    await actionFinished(/new@example.org 주소로 확인 이메일을 보냈습니다/);
    open();
    fireEvent.keyDown(screen.getByRole('dialog'), { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('패스키 이름을 변경하다 닫으면 묻는다', async () => {
    const backend = createBackend(accountRoutes());
    mountApp(backend.client, '/account?tab=login');
    await heading('내 계정');
    const [rename] = await screen.findAllByRole('button', { name: / 이름 변경$/ });
    await expectCloseGuarded({
      name: '이름 변경',
      open: () => {
        fireEvent.click(rename as HTMLElement);
      },
      field: (dialog) => dialog.getByLabelText(/패스키 이름/),
      value: '새 이름',
    });
  });

  it('쓰던 주소가 있으면 떠나기 전에 묻고, 보낸 뒤에는 묻지 않는다', async () => {
    const backend = createBackend({ ...accountRoutes(), [EMAIL]: () => empty(202) });
    mountApp(backend.client, '/account');
    await heading('내 계정');
    fireEvent.click(screen.getByRole('button', { name: '이메일 변경' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(dialog.getByLabelText(/새 이메일 주소/), {
      target: { value: 'new@example.org' },
    });
    expect(asksBeforeUnload()).toBe(true);
    await leavingIsAsked(screen.getByRole('link', { name: /대시보드/, hidden: true }));
    fireEvent.click(dialog.getByRole('button', { name: '확인 이메일 보내기' }));
    await actionFinished(/new@example.org 주소로 확인 이메일을 보냈습니다/);
    expect(asksBeforeUnload()).toBe(false);
  });

  it('서버가 주소를 받아들이지 않으면 대화상자를 열어 두고 그 칸에 이유를 보이며 초점을 옮긴다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      [EMAIL]: () =>
        problem(400, 'validation-failed', {
          errors: [{ field: 'email', message: '이메일을 받을 수 없는 주소입니다.' }],
        }),
    });
    mountApp(backend.client, '/account');
    await heading('내 계정');

    fireEvent.click(screen.getByRole('button', { name: '이메일 변경' }));
    const dialog = within(screen.getByRole('dialog'));
    const input = dialog.getByLabelText<HTMLInputElement>(/새 이메일 주소/);
    fireEvent.change(input, { target: { value: 'new@example.org' } });
    fireEvent.click(dialog.getByRole('button', { name: '확인 이메일 보내기' }));

    expect(await dialog.findByText('이메일을 받을 수 없는 주소입니다.')).toBeDefined();
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(input);
    expect(input.value).toBe('new@example.org');
  });

  it('다시 보내기를 서버가 거부하면 그 까닭을 버튼 아래 상태 줄에 보인다', async () => {
    const backend = createBackend({
      ...accountRoutes({ pendingEmail: 'next@example.org' }),
      [EMAIL]: () =>
        problem(400, 'validation-failed', {
          errors: [{ field: 'email', message: '이메일을 받을 수 없는 주소입니다.' }],
        }),
    });
    mountApp(backend.client, '/account');
    await heading('내 계정');
    fireEvent.click(screen.getByRole('button', { name: '확인 이메일 다시 보내기' }));

    expect(
      await screen.findByText('처리하지 못했습니다: 이메일을 받을 수 없는 주소입니다.', {
        selector: '[data-kasl-action-status="failed"] *',
      }),
    ).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('다른 기기에서 모두 로그아웃한 결과는 그 구역의 버튼 아래에 보인다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      'POST /api/admin/me/sessions/terminate-others': () => json(200, { terminated: 2 }),
    });
    mountApp(backend.client, '/account?tab=history');
    await heading('내 계정');
    const [open] = screen.getAllByRole('button', { name: '다른 기기에서 모두 로그아웃' });
    fireEvent.click(open as HTMLElement);
    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', {
        name: '다른 기기에서 모두 로그아웃',
      }),
    );

    const done = await actionFinished(/2/);
    expect(done.closest('section')).toBe((open as HTMLElement).closest('section'));
  });

  it('확인을 기다리는 새 주소를 보인다', async () => {
    const backend = createBackend(accountRoutes({ pendingEmail: 'next@example.org' }));

    mountApp(backend.client, '/account');
    await heading('내 계정');

    expect(screen.getByText(/next@example.org 주소의 확인을 기다리고 있습니다/)).toBeDefined();
  });

  it('확인을 기다리는 새 주소로 확인 이메일을 다시 보낸다', async () => {
    const backend = createBackend({
      ...accountRoutes({ pendingEmail: 'next@example.org' }),
      [EMAIL]: () => empty(202),
    });
    mountApp(backend.client, '/account');
    await heading('내 계정');
    expect(
      screen.getByText(/다시 보내면 앞서 받은 이메일의 링크는 사용할 수 없습니다/),
    ).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '확인 이메일 다시 보내기' }));

    expect(await actionFinished(/next@example.org 주소로 확인 이메일을 보냈습니다/)).toBeDefined();
    expect(backend.bodyOf(EMAIL)).toEqual({ email: 'next@example.org' });
  });

  it('너무 자주 다시 보내면(429) 몇 분 뒤에 할 수 있는지 알린다', async () => {
    const backend = createBackend({
      ...accountRoutes({ pendingEmail: 'next@example.org' }),
      [EMAIL]: () => problem(429, 'rate-limited', {}, { 'Retry-After': '1800' }),
    });
    mountApp(backend.client, '/account');
    await heading('내 계정');

    fireEvent.click(screen.getByRole('button', { name: '확인 이메일 다시 보내기' }));

    expect(await screen.findByText(/30분 뒤/)).toBeDefined();
  });

  it('다른 탭에서 확인하고 이 탭으로 돌아오면 바뀐 주소를 보인다', async () => {
    let current = me({ pendingEmail: 'next@example.org' });
    const backend = createBackend({ ...accountRoutes(), [ME]: () => json(200, current) });
    mountApp(backend.client, '/account');
    await heading('내 계정');
    expect(screen.getByText(/next@example.org 주소의 확인을 기다리고 있습니다/)).toBeDefined();

    current = me({ email: 'next@example.org', pendingEmail: null });
    fireEvent(document, new Event('visibilitychange'));

    await waitFor(() => {
      expect(screen.queryByText(/주소의 확인을 기다리고 있습니다/)).toBeNull();
    });
    expect(screen.getByText('next@example.org')).toBeDefined();
  });
});

describe('내 계정: 로그인 기록', () => {
  const page1 = 'GET /api/admin/me/login-history?page=1&size=20';
  const page2 = 'GET /api/admin/me/login-history?page=2&size=20';
  const record = (success: boolean, reason: string | null = null) => ({
    at: '2026-11-20T01:00:00Z',
    success,
    ip: '203.0.113.10',
    reason,
  });
  const body = (page: number, items: unknown[]) => ({
    items,
    page,
    size: 20,
    totalItems: 21,
    totalPages: 2,
  });

  it('버튼을 눌렀을 때만 불러오고, 표로 보이며 쪽을 옮긴다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      [page1]: () =>
        json(200, body(1, [record(true), record(false, 'SIGNATURE'), record(false, 'OTHER')])),
      [page2]: () => json(200, body(2, [record(true)])),
    });
    mountApp(backend.client, '/account?tab=history');
    await heading('내 계정');
    expect(backend.count(page1)).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: '로그인 기록 보기' }));

    const table = within(await screen.findByRole('table', { name: /내 로그인 기록/ }));
    expect(table.getAllByRole('columnheader').map((cell) => cell.textContent)).toEqual([
      '일시',
      '결과',
      'IP 주소',
      '실패 사유',
    ]);
    expect(table.getAllByText('성공')).toHaveLength(1);
    expect(table.getByText('패스키 서명이 맞지 않음')).toBeDefined();
    expect(table.getByText('그 밖의 사유')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '2페이지' }));
    await waitFor(() => {
      expect(backend.count(page2)).toBe(1);
    });
  });

  it('본인 확인을 취소하면 이유를 알리고 다시 시도할 수 있다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      [page1]: () => problem(403, 'reauth-required'),
    });
    mountApp(backend.client, '/account?tab=history');
    await heading('내 계정');

    fireEvent.click(screen.getByRole('button', { name: '로그인 기록 보기' }));
    fireEvent.click(
      within(await screen.findByRole('dialog', { name: '본인 확인이 필요합니다' })).getByRole(
        'button',
        { name: '취소' },
      ),
    );

    expect(await screen.findByText(/로그인 기록을 보려면 본인 확인이 필요합니다/)).toBeDefined();
    expect(screen.getByRole('button', { name: '다시 시도' })).toBeDefined();
  });
});

describe('메뉴 묶음', () => {
  const menu = (
    key: string,
    group: 'CONTENT' | 'ENGAGEMENT' | 'PRIVACY' | 'SETTINGS',
    order: number,
    zone: 'CORE' | 'SITE' = 'SITE',
  ) => ({
    key,
    label: key,
    group,
    zone,
    order,
    personalData: false,
    actions: ['VIEW' as const],
  });

  it('resolveNav: 서버 메뉴의 묶음 순서 → 코어 구역 먼저 → 등록 순서로 놓고 서버의 묶음을 채운다', () => {
    const admin = me({
      menus: [
        menu('ops', 'ENGAGEMENT', 1),
        menu('b', 'CONTENT', 20),
        menu('set', 'SETTINGS', 5),
        menu('priv', 'PRIVACY', 1, 'CORE'),
        menu('a', 'CONTENT', 10),
        menu('core', 'CONTENT', 99, 'CORE'),
      ],
    });
    const items = ['a', 'b', 'set', 'ops', 'priv', 'core'].map((key) => ({
      to: `/${key}`,
      label: 'x',
      menu: key,
    }));

    const resolved = resolveNav(admin, items);

    expect(resolved.map((item) => `${item.to} ${item.group ?? ''}`)).toEqual([
      '/core content',
      '/a content',
      '/b content',
      '/ops engagement',
      '/priv privacy',
      '/set settings',
    ]);
  });

  it('메뉴 키가 있는 항목에 묶음을 적으면 컴파일 오류다: 묶음은 서버의 메뉴 등록이 정한다', () => {
    const admin = me({ menus: [menu('a', 'CONTENT', 10)] });
    // @ts-expect-error -- 서버 메뉴의 화면은 group을 적을 수 없다(권한 표와 어긋나지 않게)
    const item: AdminNavItem = { to: '/a', label: 'x', menu: 'a', group: 'settings' };

    // 적어도 서버의 묶음을 쓴다
    expect(resolveNav(admin, [item]).map((entry) => entry.group)).toEqual(['content']);
  });
});

describe('다른 탭과의 로그인·로그아웃 공유', () => {
  class FakeChannel {
    static readonly open = new Set<FakeChannel>();
    onmessage: ((event: MessageEvent) => void) | null = null;
    readonly name: string;

    constructor(name: string) {
      this.name = name;
      FakeChannel.open.add(this);
    }

    postMessage(data: unknown): void {
      for (const other of FakeChannel.open) {
        if (other !== this && other.name === this.name) {
          other.onmessage?.({ data } as MessageEvent);
        }
      }
    }

    close(): void {
      FakeChannel.open.delete(this);
    }
  }
  /** 다른 탭이 보낸 것처럼 알린다 */
  const fromOtherTab = (type: string) => {
    const tab = new FakeChannel('kasl-admin-auth');
    act(() => {
      tab.postMessage({ type });
    });
    tab.close();
  };

  beforeEach(() => {
    FakeChannel.open.clear();
    vi.stubGlobal('BroadcastChannel', FakeChannel);
  });

  it('다른 탭에서 로그아웃하면 이 탭도 로그아웃되었다고 알린다(화면은 그대로)', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    fromOtherTab('logout');

    const dialog = await screen.findByRole('alertdialog', { name: '로그아웃되었습니다' });
    expect(within(dialog).getByText(/다른 창에서 로그아웃했습니다/)).toBeDefined();
    expect(window.location.pathname).toBe(`${BASE}/notices`);
  });

  it('다른 탭에서 로그인하면 로그인 화면이던 이 탭도 로그인된다', async () => {
    let loggedIn = false;
    const backend = createBackend({
      [ME]: () => (loggedIn ? json(200, me()) : problem(401, 'unauthenticated')),
    });
    mountApp(backend.client, '/notices');
    await heading('관리자 로그인');

    loggedIn = true;
    fromOtherTab('login');

    expect(await heading('Notice admin')).toBeDefined();
  });

  it('이 탭에서 로그아웃하면 다른 탭에 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'POST /api/admin/auth/logout': () => empty(),
    });
    const received: unknown[] = [];
    const other = new FakeChannel('kasl-admin-auth');
    other.onmessage = (event) => {
      received.push(event.data);
    };
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));

    await heading('관리자 로그인');
    expect(received).toEqual([{ type: 'logout' }]);
  });

  const WAITING = /주소의 확인을 기다리고 있습니다/;
  /** 이메일을 확인하기 전의 첫 관리자. `verify()`를 부르면 서버에서 확인된다(다른 탭이나 다른 기기에서 링크를 열었다) */
  const verifiedElsewhere = (after: Partial<AdminMe> = {}) => {
    let current = me({ email: null, emailVerified: false, pendingEmail: 'first@example.org' });
    const backend = createBackend({ ...accountRoutes(), [ME]: () => json(200, current) });
    return {
      backend,
      verify: () => {
        current = me({ email: 'first@example.org', ...after });
      },
    };
  };
  const openAccount = async () => {
    fireEvent.click(screen.getByRole('link', { name: '내 계정' }));
    await heading('내 계정');
  };

  it('내 계정은 탭 셋으로 나누고, 탭 위의 안내는 처리할 탭을 여는 링크를 둔다. 보고 있는 탭의 안내에는 링크가 없다', async () => {
    const backend = createBackend({
      ...accountRoutes(),
      [ME]: () =>
        json(
          200,
          me({
            passkeyCount: 1,
            email: null,
            emailVerified: false,
            pendingEmail: 'first@example.org',
          }),
        ),
    });
    mountApp(backend.client, '/account');
    await heading('내 계정');
    const names = () => screen.getAllByRole('tab').map((tab) => tab.textContent);
    const reminders = within(screen.getByRole('region', { name: '계정 안내' }));
    const links = () => reminders.getAllByRole('link').map((link) => link.textContent);
    expect(names()).toEqual(['내 정보', '로그인 수단', '로그인 기록']);
    expect(screen.queryByRole('region', { name: '패스키' })).toBeNull();
    // 내 정보를 보고 있으므로 이메일 안내에는 링크가 없다
    expect(links()).toEqual(['로그인 수단']);

    fireEvent.click(reminders.getByRole('link', { name: '로그인 수단' }));
    expect(screen.getByRole('region', { name: '패스키' })).toBeDefined();
    expect(window.location.search).toBe('?tab=login');
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('tab', { name: '로그인 수단' }));
    });
    expect(links()).toEqual(['내 정보']);

    fireEvent.click(reminders.getByRole('link', { name: '내 정보' }));
    expect(window.location.search).toBe('?tab=info');
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('tab', { name: '내 정보' }));
    });

    // 다른 탭(로그인 기록)에서는 두 안내에 모두 링크가 있다
    fireEvent.click(screen.getByRole('tab', { name: '로그인 기록' }));
    expect(links()).toEqual(['로그인 수단', '내 정보']);
  });

  it('다른 화면에 있는 동안 다른 탭에서 이메일을 확인하면 다시 읽어, 내 계정에 확인을 기다린다고 남지 않는다', async () => {
    const { backend, verify } = verifiedElsewhere();
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    verify();
    fromOtherTab('account');
    await waitFor(() => {
      expect(backend.count(ME)).toBe(2);
    });

    await openAccount();
    await waitFor(() => {
      expect(screen.queryByText(WAITING)).toBeNull();
    });
    expect(screen.getByText('first@example.org')).toBeDefined();
  });

  it('다른 화면에서 이 탭으로 돌아온 뒤 내 계정에 들어가도 확인을 기다린다고 남지 않는다', async () => {
    const { backend, verify } = verifiedElsewhere();
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    verify();
    fireEvent(document, new Event('visibilitychange'));
    await waitFor(() => {
      expect(backend.count(ME)).toBe(2);
    });

    await openAccount();
    await waitFor(() => {
      expect(screen.queryByText(WAITING)).toBeNull();
    });
  });

  it('이 탭을 떠나지 않은 채 휴대폰에서 확인했으면 내 계정에 들어갈 때 다시 읽는다', async () => {
    const { backend, verify } = verifiedElsewhere();
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    verify();
    await openAccount();

    await waitFor(() => {
      expect(screen.queryByText(WAITING)).toBeNull();
    });
  });

  it('확인을 기다리는 이메일이 없고 패스키가 둘 이상이면 이 탭으로 돌아와도 다시 읽지 않는다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me({ passkeyCount: 2 })) });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    fireEvent(document, new Event('visibilitychange'));
    await act(() => new Promise((done) => setTimeout(done, 0)));

    expect(backend.count(ME)).toBe(1);
  });

  it('이메일 확인 링크를 연 탭은 다른 탭에 알린다', async () => {
    const backend = createBackend({
      ...ANONYMOUS,
      'POST /api/admin/auth/email/verify': () => empty(),
    });
    const received: unknown[] = [];
    const other = new FakeChannel('kasl-admin-auth');
    other.onmessage = (event) => {
      received.push(event.data);
    };
    mountApp(backend.client, '/verify-email#mail-token');

    await screen.findByText('이메일 주소를 확인했습니다');
    expect(received).toEqual([{ type: 'account' }]);
  });

  it('다시 읽어도 열어 둔 대화상자와 쓰던 주소가 그대로다', async () => {
    const { backend, verify } = verifiedElsewhere();
    mountApp(backend.client, '/account');
    await heading('내 계정');
    fireEvent.click(screen.getByRole('button', { name: '이메일 변경' }));
    const input = within(screen.getByRole('dialog')).getByLabelText<HTMLInputElement>(
      /새 이메일 주소/,
    );
    fireEvent.change(input, { target: { value: 'typing@exam' } });

    verify();
    fromOtherTab('account');

    await waitFor(() => {
      expect(screen.queryByText(WAITING)).toBeNull();
    });
    expect(input.isConnected).toBe(true);
    expect(input.value).toBe('typing@exam');
  });

  it('돌아와 다시 읽을 때 세션이 끝나 있으면 로그인 화면으로 보내지 않고 그 자리에서 알린다', async () => {
    let ended = false;
    const waiting = me({ pendingEmail: 'next@example.org' });
    const backend = createBackend({
      [ME]: () => (ended ? problem(401, 'unauthenticated') : json(200, waiting)),
    });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    ended = true;
    fireEvent(document, new Event('visibilitychange'));

    expect(await screen.findByRole('alertdialog', { name: '로그아웃되었습니다' })).toBeDefined();
    expect(window.location.pathname).toBe(`${BASE}/notices`);
    expect(screen.getByText('Notice admin')).toBeDefined();
  });

  it('돌아와 다시 읽은 계정이 다른 사람이면 화면을 그 사람의 것으로 바꾸지 않고 로그아웃을 알린다', async () => {
    let current = me({ pendingEmail: 'next@example.org' });
    const backend = createBackend({ [ME]: () => json(200, current) });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    current = me({ id: 2, displayName: '이다른' });
    fireEvent(document, new Event('visibilitychange'));

    expect(await screen.findByRole('alertdialog', { name: '로그아웃되었습니다' })).toBeDefined();
    expect(screen.queryByText('이다른')).toBeNull();
  });

  it('다시 읽은 응답이 이미 아는 활동보다 이른 시각이면 세션 시계를 되돌리지 않는다', async () => {
    const { backend, verify } = verifiedElsewhere({
      // 14분 30초 전의 활동: 시계가 여기로 돌아가면 만료 경고가 뜬다
      session: session({ lastActivityAt: '2019-12-31T23:45:30Z' }),
    });
    mountApp(backend.client, '/account');
    await heading('내 계정');

    verify();
    fromOtherTab('account');

    await waitFor(() => {
      expect(screen.queryByText(WAITING)).toBeNull();
    });
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
});
