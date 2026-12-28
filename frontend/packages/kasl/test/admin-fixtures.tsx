import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { expect, vi } from 'vitest';
import {
  ADMIN_BASE_META,
  type AdminExtensions,
  type AdminNavItem,
  type AdminRoute,
  type TranslationType,
  createAdminApp,
} from '../src/admin/index.ts';
import {
  type AdminAccount,
  type AdminMe,
  type AdminRole,
  type AdminSession,
  type ApiClient,
  CSRF_COOKIE,
  type MenuCatalog,
  createApiClient,
} from '../src/api/index.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { track, unmountAll } from './mounted.ts';

/* 관리자 화면 테스트가 함께 쓰는 견본 값과 가짜 서버 */

export const BASE = '/manage-7f3a';
const MINUTE = 60_000;
const SERVER_NOW = Date.parse('2020-01-01T00:00:00Z');
const iso = (offset: number) => new Date(SERVER_NOW + offset).toISOString();

export function session(overrides: Partial<AdminSession> = {}): AdminSession {
  return {
    now: iso(0),
    loginAt: iso(0),
    lastActivityAt: iso(0),
    idleExpiresAt: iso(15 * MINUTE),
    maxExpiresAt: iso(8 * 60 * MINUTE),
    idleTimeoutSeconds: 900,
    maxLifetimeSeconds: 28_800,
    reauthValidUntil: null,
    reauthValiditySeconds: 300,
    ...overrides,
  };
}

/** 최고관리자. 계정·역할 관리 화면을 볼 수 있다 */
export function me(overrides: Partial<AdminMe> = {}): AdminMe {
  return {
    id: 1,
    username: 'manager',
    displayName: '김관리',
    email: 'manager@example.org',
    emailVerified: true,
    pendingEmail: null,
    role: { id: 1, name: '최고관리자' },
    superAdmin: true,
    permissions: ['notice:VIEW', 'notice:UPDATE'],
    menus: [
      {
        key: 'notice',
        label: '공지 관리',
        group: 'CONTENT',
        zone: 'SITE',
        order: 10,
        personalData: false,
        actions: ['VIEW', 'UPDATE'],
      },
    ],
    superAdminFeatures: [
      { key: 'accounts', label: '계정 관리' },
      { key: 'roles', label: '역할과 권한' },
      { key: 'audit-log', label: '감사 로그' },
    ],
    trash: true,
    credentialId: 3,
    passkeyCount: 2,
    recoveryCodesRemaining: 10,
    session: session(),
    ...overrides,
  };
}

export function account(overrides: Partial<AdminAccount> = {}): AdminAccount {
  return {
    id: 2,
    username: 'writer',
    displayName: '이글쓴',
    email: 'writer@example.org',
    emailVerified: true,
    roleId: 2,
    roleName: '콘텐츠 담당자',
    superAdmin: false,
    status: 'ACTIVE',
    lockedUntil: null,
    expiresOn: null,
    lastLoginAt: '2026-11-20T01:00:00Z',
    passkeyCount: 2,
    pendingEmail: null,
    linkMailStatus: 'SENT',
    version: 4,
    ...overrides,
  };
}

export function role(overrides: Partial<AdminRole> = {}): AdminRole {
  return {
    id: 2,
    name: '콘텐츠 담당자',
    description: '콘텐츠를 쓰는 사람',
    system: false,
    permissions: ['notice:VIEW', 'notice:UPDATE'],
    orphanedPermissions: [],
    accountCount: 2,
    version: 7,
    ...overrides,
  };
}

export const SYSTEM_ROLE = role({
  id: 1,
  name: '최고관리자',
  description: null,
  system: true,
  permissions: [],
  accountCount: 1,
});

export const CATALOG: MenuCatalog = {
  menus: [
    {
      key: 'popupzone',
      label: '팝업존',
      group: 'CONTENT',
      zone: 'CORE',
      order: 10,
      personalData: false,
      actions: ['VIEW', 'UPDATE'],
    },
    {
      key: 'notice',
      label: '공지 관리',
      group: 'CONTENT',
      zone: 'SITE',
      order: 10,
      personalData: false,
      actions: ['VIEW', 'CREATE', 'UPDATE', 'DELETE'],
    },
    {
      key: 'event',
      label: '행사 신청 관리',
      group: 'CONTENT',
      zone: 'SITE',
      order: 20,
      personalData: true,
      actions: ['VIEW', 'UPDATE', 'EXPORT'],
    },
  ],
  unassignedMenus: ['popupzone'],
  superAdminOnlyMenus: [],
};

export const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
export const empty = (status = 204) => new Response(null, { status });
export const problem = (
  status: number,
  code: string,
  extra: Record<string, unknown> = {},
  headers: Record<string, string> = {},
) =>
  new Response(JSON.stringify({ status, code, detail: `detail of ${code}`, ...extra }), {
    status,
    headers: { 'Content-Type': 'application/problem+json', ...headers },
  });

/** 응답을 늦추려면 Promise를 돌려준다 */
type Route = (body: unknown) => Response | Promise<Response>;

/** 주소별 응답을 가진 가짜 서버. 보낸 요청을 `METHOD 주소`로 적어 둔다. 없는 주소는 404다 */
export function createBackend(routes: Record<string, Route>) {
  const calls: { key: string; body: unknown }[] = [];
  const fetchMock = vi.fn<typeof fetch>((input, init) => {
    const key = `${init?.method ?? 'GET'} ${input instanceof Request ? input.url : input.toString()}`;
    const body: unknown = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    calls.push({ key, body });
    const route = routes[key];
    return Promise.resolve(route === undefined ? problem(404, 'not-found') : route(body));
  });
  const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
  const count = (key: string) => calls.filter((call) => call.key === key).length;
  const bodyOf = (key: string) => calls.findLast((call) => call.key === key)?.body;
  return { client, calls, count, bodyOf, routes };
}

/**
 * 풀 때까지 답하지 않는 주소 (늦은 응답의 테스트). `route`를 `createBackend`에 주고, 풀 때는 `release()`를 `act` 안에서 부른다
 */
export function heldRoute(answer: () => Response) {
  let resolve: (response: Response) => void = () => undefined;
  const response = new Promise<Response>((done) => {
    resolve = done;
  });
  return {
    route: () => response,
    release: () => {
      resolve(answer());
    },
  };
}

/** 화면의 첫 조회가 모두 올 때까지 보이는 불러오는 중 (`WhenSettled`) */
export const loadingShown = () =>
  screen.queryAllByRole('status').some((element) => element.textContent === '불러오는 중');

/**
 * 지금부터 불러오는 중(`WhenSettled`)이 한 번이라도 문서에 붙는지 지켜본다. 붙었다가 같은 차례에 떨어져도 잡는다.
 * `stop()`이 그동안 붙은 적이 있는지 돌려준다
 */
export function watchLoading(): { stop: () => boolean } {
  let seen = false;
  const isLoading = (node: Node) =>
    node instanceof HTMLElement &&
    [node, ...node.querySelectorAll('[role="status"]')].some(
      (element) =>
        element.getAttribute('role') === 'status' && element.textContent === '불러오는 중',
    );
  const observer = new MutationObserver((records) => {
    if (records.some((record) => [...record.addedNodes].some(isLoading))) seen = true;
  });
  observer.observe(document.body, { childList: true, subtree: true });
  return {
    stop: () => {
      observer.takeRecords().forEach((record) => {
        if ([...record.addedNodes].some(isLoading)) seen = true;
      });
      observer.disconnect();
      return seen;
    },
  };
}

export const ME = 'GET /api/admin/auth/me';
export const REAUTH_OPTIONS = 'POST /api/admin/auth/reauth/options';
export const REAUTH_VERIFY = 'POST /api/admin/auth/reauth/verify';
export const publicKey = { challenge: 'AQID', rpId: 'localhost', timeout: 300_000 };
/** 패스키를 만들 때의 옵션(등록) */
export const creationKey = {
  ...publicKey,
  rp: { id: 'localhost', name: 'localhost' },
  user: { id: 'dXNlcg', name: 'manager', displayName: '김관리' },
  pubKeyCredParams: [{ type: 'public-key', alg: -7 }],
};
export const credentialJson = { id: 'cred-1', type: 'public-key', response: {} };

/** 패스키 창을 대신하는 가짜 */
export function stubPasskey() {
  const credential = { toJSON: () => credentialJson } as unknown as Credential;
  const get = vi.fn(() => Promise.resolve(credential));
  const create = vi.fn(() => Promise.resolve(credential));
  vi.stubGlobal('PublicKeyCredential', vi.fn());
  Object.defineProperty(navigator, 'credentials', { configurable: true, value: { get, create } });
  return { get, create };
}

function NoticePage() {
  return <PageHeading>Notice admin</PageHeading>;
}

/** 테스트가 더 얹는 사이트 기능의 메뉴와 라우트 */
export interface ExtraApp {
  nav?: readonly AdminNavItem[];
  routes?: readonly AdminRoute[];
  /** 선택 모듈이 코어 화면에 끼우는 부품 */
  extensions?: AdminExtensions;
  /** "번역 만들기"가 아는 종류 */
  translations?: readonly TranslationType[];
  /** 사이트의 언어. 주지 않으면 앱의 기본(한국어 하나) */
  locales?: readonly string[];
}

/** 관리자 앱을 그 주소에서 띄운다. 주소에 `#토큰`을 붙일 수 있다. `extra`로 테스트용 화면을 더 얹는다 */
export function mountApp(client: ApiClient, path: string, extra: ExtraApp = {}): void {
  // 한 테스트 안에서 다시 띄우면 앞의 앱을 먼저 내린다(같은 #root에 두 번째 React 루트를 만들지 않게)
  unmountAll();
  const meta = document.createElement('meta');
  meta.name = ADMIN_BASE_META;
  meta.content = BASE;
  document.head.append(meta);
  const root = document.createElement('div');
  root.id = 'root';
  document.body.append(root);
  window.history.replaceState(null, '', `${BASE}${path}`);
  act(() => {
    track(
      createAdminApp({
        client,
        nav: [{ to: '/notices', label: 'Notices', menu: 'notice' }, ...(extra.nav ?? [])],
        routes: [
          { path: '/notices', page: NoticePage, title: 'Notice admin', menu: 'notice' },
          ...(extra.routes ?? []),
        ],
        ...(extra.extensions === undefined ? {} : { extensions: extra.extensions }),
        ...(extra.locales === undefined ? {} : { locales: extra.locales }),
        ...(extra.translations === undefined ? {} : { translations: extra.translations }),
      }).mount(),
    );
  });
}

export const heading = (name: string | RegExp) => screen.findByRole('heading', { level: 1, name });

/**
 * 버튼 아래 상태 줄에 끝난 시각과 함께 뜬 완료 문구를 찾는다. `text`는 "…에 " 뒤의 문장이다.
 * 같은 화면에 머무는 저장의 성공은 이 줄만 알리므로, 알림 영역에 같은 문장이 없는지도 함께 본다.
 */
export async function actionDone(text: string): Promise<HTMLElement> {
  const found = await screen.findByText(
    (content, element) =>
      element?.getAttribute('data-kasl-action-status') === 'done' && content.endsWith(`에 ${text}`),
  );
  const region = screen.queryByRole('region', { name: '알림' });
  if (region?.textContent.includes(text)) {
    throw new Error(`알림 영역에도 같은 문장이 있습니다: ${text}`);
  }
  return found;
}

/**
 * 버튼 아래 상태 줄에 뜬 처리 결과를 찾는다. 그 화면의 문장 뒤에 끝난 시각이 괄호로 붙는다("홍길동 계정을 정지했습니다. (오후 3:04:12)").
 * 결과는 이 줄만 알리므로, 알림 영역에 같은 문장이 없는지도 함께 본다.
 */
export async function actionFinished(text: string | RegExp): Promise<HTMLElement> {
  const matches = (content: string) =>
    typeof text === 'string' ? content === text : text.test(content);
  const found = await screen.findByText(
    (content, element) =>
      element?.getAttribute('data-kasl-action-status') === 'done' && matches(content),
  );
  if (!/ \([^()]*\d{1,2}:\d{2}:\d{2}[^()]*\)$/.test(found.textContent)) {
    throw new Error(`끝난 시각이 붙지 않았습니다: ${found.textContent}`);
  }
  const region = screen.queryByRole('region', { name: '알림' });
  if (region !== null && within(region).queryByText(text) !== null) {
    throw new Error(`알림 영역에도 같은 문장이 있습니다: ${found.textContent}`);
  }
  return found;
}

/**
 * 관리자 메뉴의 링크를 누른다. 메뉴는 지금 화면이 든 묶음만 펼치므로, 링크가 든 묶음이 접혀 있으면 묶음 이름의 버튼으로
 * 먼저 편다
 */
export function clickMenuLink(nav: HTMLElement, name: string | RegExp): void {
  const link = within(nav).getByRole('link', { name, hidden: true });
  const list = link.closest('ul');
  if (list?.hidden === true) {
    const toggle = nav.querySelector<HTMLButtonElement>(`button[aria-controls="${list.id}"]`);
    if (toggle === null) throw new Error(`묶음 버튼이 없습니다: ${list.id}`);
    fireEvent.click(toggle);
  }
  fireEvent.click(within(nav).getByRole('link', { name }));
}

/** 목록 위의 버튼(`opener`)을 눌러 대화상자(제목 `title`)를 열고 그 안을 돌려준다. 초점은 연 버튼에 두고 누른다 */
export function openDialog(opener: string, title = opener) {
  const button = screen.getByRole('button', { name: opener });
  button.focus();
  fireEvent.click(button);
  return within(screen.getByRole('dialog', { name: title }));
}

/** 대화상자에서 Esc를 누르면 닫히고 초점이 연 버튼(`opener`)으로 돌아온다 */
export async function escapeToOpener(opener: string, title = opener): Promise<void> {
  fireEvent.keyDown(screen.getByRole('dialog', { name: title }), { key: 'Escape' });
  await waitFor(() => {
    if (screen.queryByRole('dialog') !== null) throw new Error(`닫히지 않았습니다: ${title}`);
    if (document.activeElement !== screen.getByRole('button', { name: opener })) {
      throw new Error(`초점이 연 버튼으로 돌아오지 않았습니다: ${opener}`);
    }
  });
}

/** 첫 요청만 서버가 거절하고 그 뒤로는 `answer`대로 답하는 주소. `retryInDialog`와 짝이다 */
export function refusedFirst(answer: Route): Route {
  let refused = false;
  return (body) => {
    if (refused) return answer(body);
    refused = true;
    return problem(422, 'refused');
  };
}

/**
 * 방금 확인을 누른 대화상자가 서버의 결과를 볼 때까지 열려 있는지 보고 다시 누른다(주소는 `refusedFirst`): 처리 중에는 Esc로 닫히지
 * 않고, 거절되면 그 안에 이유가 보이며 입력한 사유가 남는다.
 */
export async function retryInDialog(name: string, confirmLabel = name): Promise<void> {
  const open = () =>
    [
      ...screen.queryAllByRole('dialog', { name }),
      ...screen.queryAllByRole('alertdialog', { name }),
    ][0];
  const typed = () =>
    within(open() as HTMLElement)
      .queryAllByRole<HTMLInputElement>('textbox')
      .map((field) => field.value);
  const before = open();
  if (before === undefined) throw new Error(`대화상자가 요청을 보내면서 닫혔습니다: ${name}`);
  const entered = typed();
  fireEvent.keyDown(before, { key: 'Escape' });
  if (open() === undefined) throw new Error(`처리 중에 Esc로 닫혔습니다: ${name}`);
  await within(before).findByText('detail of refused');
  if (typed().join('|') !== entered.join('|'))
    throw new Error(`입력한 사유가 지워졌습니다: ${name}`);
  if (screen.queryByRole('alertdialog', { name: '처리하지 못했습니다' }) !== null) {
    throw new Error(`오류 대화상자가 겹쳐 열렸습니다: ${name}`);
  }
  fireEvent.click(within(before).getByRole('button', { name: confirmLabel }));
}

/** 창을 닫거나 새로 고치려 할 때 브라우저가 묻는지(`beforeunload`) */
export function asksBeforeUnload(): boolean {
  const event = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(event);
  return event.defaultPrevented;
}

/** 링크로 떠나려 하면 묻고, [계속 편집]을 누르면 이 화면에 남는다 */
export async function leavingIsAsked(link: HTMLElement): Promise<void> {
  const before = window.location.href;
  fireEvent.click(link);
  const asked = within(
    await screen.findByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' }),
  );
  fireEvent.click(asked.getByRole('button', { name: '계속 편집' }));
  await waitFor(() => {
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });
  expect(window.location.href).toBe(before);
}
