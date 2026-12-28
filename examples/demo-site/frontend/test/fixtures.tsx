import {
  ADMIN_BASE_META,
  type BodyFieldHandle,
  type BodyFieldProps,
  createAdminApp,
} from '@isaacwell/kasl/admin';
import type { AdminMe } from '@isaacwell/kasl/api';
import { act, cleanup, screen, waitFor, within } from '@testing-library/react';
import { useImperativeHandle, useState } from 'react';
import type { FeatureAdmin } from '@isaacwell/kasl/site/admin';
import { expect, vi } from 'vitest';

/*
 * 화면 테스트가 함께 쓰는 것: 가짜 서버(전역 `fetch`), 로그인한 관리자, 관리자 앱 띄우기, 가짜 본문 칸.
 * 코어 테스트(`frontend/packages/kasl/test/admin-fixtures.tsx`)와 같은 방식이다.
 * 기능의 이름을 적지 않는다: 테스트 파일이 맨 위에서 `registerFeatures`로 자기 기능을 알린다. 그래서 기능마다 테스트 파일을 복사해도
 * (`./kasl new feature`) 이 파일은 그대로 쓴다.
 */

/** 테스트에서 쓰는 관리자 주소 */
export const BASE = '/manage-7f3a';

type Menu = AdminMe['menus'][number];

/** 이 테스트 파일이 띄우는 기능의 관리자 쪽과, 로그인한 관리자가 기본으로 보는 메뉴 */
let features: readonly FeatureAdmin[] = [];
let defaultMenus: Menu[] = [];

/**
 * 테스트 파일 맨 위에서 한 번 부른다: 관리자 앱에 그 기능(`admin/index.ts`의 `default`)만 등록하고,
 * 로그인한 관리자(`me()`)가 기본으로 그 메뉴를 본다.
 */
export function registerFeatures(admin: readonly FeatureAdmin[], menus: Menu[]): void {
  features = admin;
  defaultMenus = menus;
}

/** 이 관리자가 볼 수 있는 사이트 메뉴 하나. `actions`는 그 메뉴에서 할 수 있는 동작이다(기본은 전부) */
export const siteMenu = (
  key: string,
  label: string,
  actions: Menu['actions'] = ['VIEW', 'CREATE', 'UPDATE', 'DELETE'],
): Menu => ({
  key,
  label,
  group: 'CONTENT',
  zone: 'SITE',
  order: 10,
  personalData: false,
  actions,
});

/** 로그인한 관리자. 기본은 최고관리자다: 서버는 최고관리자의 `permissions`에 모든 메뉴의 모든 동작을 싣는다 */
export function me(overrides: Partial<AdminMe> = {}): AdminMe {
  const now = Date.parse('2026-11-27T00:00:00Z');
  const iso = (minutes: number) => new Date(now + minutes * 60_000).toISOString();
  const menus = overrides.menus ?? defaultMenus;
  return {
    id: 1,
    username: 'manager',
    displayName: '김관리',
    email: 'manager@example.org',
    emailVerified: true,
    pendingEmail: null,
    role: { id: 1, name: '최고관리자' },
    superAdmin: true,
    permissions: menus.flatMap((menu) => menu.actions.map((action) => `${menu.key}:${action}`)),
    menus,
    superAdminFeatures: [],
    trash: true,
    credentialId: 3,
    passkeyCount: 2,
    recoveryCodesRemaining: 10,
    session: {
      now: iso(0),
      loginAt: iso(0),
      lastActivityAt: iso(0),
      idleExpiresAt: iso(15),
      maxExpiresAt: iso(480),
      idleTimeoutSeconds: 900,
      maxLifetimeSeconds: 28_800,
      reauthValidUntil: null,
      reauthValiditySeconds: 300,
    },
    ...overrides,
  };
}

export const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
export const empty = (status = 204) => new Response(null, { status });
export const problem = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  new Response(JSON.stringify({ status, code, detail: `detail of ${code}`, ...extra }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  });
/** 쪽 나눔 응답 */
export const paged = <Item,>(items: Item[], totalPages = 1) => ({
  items,
  page: 1,
  size: 20,
  totalItems: items.length,
  totalPages,
});

type Route = (body: unknown) => Response;

/**
 * 주소별 응답을 가진 가짜 서버. 전역 `fetch`를 바꿔 끼우고, 보낸 요청을 `METHOD 주소`로 적어 둔다.
 * 없는 주소는 404다. 로그인한 관리자(`GET /api/admin/auth/me`)는 기본으로 최고관리자다.
 */
export function createBackend(routes: Record<string, Route>) {
  const all: Record<string, Route> = { 'GET /api/admin/auth/me': () => json(200, me()), ...routes };
  const calls: { key: string; body: unknown }[] = [];
  const fetchMock = vi.fn<typeof fetch>((input, init) => {
    const key = `${init?.method ?? 'GET'} ${input instanceof Request ? input.url : input.toString()}`;
    const body: unknown = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    calls.push({ key, body });
    const route = all[key];
    return Promise.resolve(route === undefined ? problem(404, 'not-found') : route(body));
  });
  vi.stubGlobal('fetch', fetchMock);
  // 쓰기 요청이 CSRF 토큰을 받으러 가지 않게 쿠키를 미리 둔다
  document.cookie = 'XSRF-TOKEN=t';
  return {
    routes: all,
    count: (key: string) => calls.filter((call) => call.key === key).length,
    bodyOf: (key: string) => calls.findLast((call) => call.key === key)?.body,
  };
}

/** 첫 화면을 기다리는 이벤트 루프의 차례 수. 보통 스무 번 안쪽이다. 넘으면 그대로 두어 테스트의 단언이 무엇이 없는지 알린다 */
const MOUNT_TURNS = 500;

/** 띄운 관리자 앱을 내리는 함수. `cleanup()`은 `render()`로 그린 것만 내리므로 `resetPage`가 따로 내린다 */
let unmountAdmin: (() => void) | null = null;

/**
 * 사이트의 관리자 앱(진입 파일과 같은 등록)을 그 주소에서 띄우고, 로그인 확인과 첫 조회를 거쳐 화면(`<h1>`)이 그려질 때까지 기다린다.
 *
 * 시간이 아니라 이벤트 루프의 차례를 센다. 파일의 첫 테스트는 앱 전체를 처음 실행하느라 화면이 늦게 뜨는데, 그것을
 * `findBy…`(1초)로 기다리면 CPU가 바쁠 때만 실패한다. 할 일이 밀려 있는 동안에는 차례도 넘어가지 않으므로 부하에 따라 결과가 바뀌지 않는다.
 */
export async function mountAdmin(path: string): Promise<void> {
  const meta = document.createElement('meta');
  meta.name = ADMIN_BASE_META;
  meta.content = BASE;
  document.head.append(meta);
  const root = document.createElement('div');
  root.id = 'root';
  document.body.append(root);
  window.history.replaceState(null, '', `${BASE}${path}`);
  act(() => {
    unmountAdmin = createAdminApp({
      nav: features.flatMap((feature) => feature.nav ?? []),
      routes: features.flatMap((feature) => feature.routes),
    }).mount();
  });
  for (let turn = 0; turn < MOUNT_TURNS && document.querySelector('h1') === null; turn += 1) {
    await act(() => new Promise<void>((resolve) => setTimeout(resolve, 0)));
  }
}

/** 테스트 하나가 끝난 뒤의 정리 */
export function resetPage(): void {
  // 늦게 불러온 화면·조회가 남긴 렌더가 jsdom을 내린 뒤에 돌지 않게 앱을 내린다
  const unmount = unmountAdmin;
  unmountAdmin = null;
  if (unmount !== null) act(unmount);
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
}

export const heading = (name: string | RegExp) => screen.findByRole('heading', { level: 1, name });
/** 본문 위의 알림 영역(`useNotify`)에 그 글이 나타날 때까지 기다린다 */
export const notice = async (text: string | RegExp) =>
  within(await screen.findByRole('region', { name: '알림' })).findByText(text);

/** 같은 화면에 머무는 저장의 결과를 알리는 버튼 옆 상태 줄. 끝난 뒤의 글을 기다린다. */
export const actionStatus = async (text: RegExp) =>
  waitFor(() => {
    const done = document.querySelector('[role="status"][data-kasl-action-status="done"]');
    expect(done?.textContent).toMatch(text);
    return done;
  });

/**
 * 가짜 본문 칸. 에디터(Tiptap)는 jsdom에서 무거워 본문 칸이 폼과 주고받는 약속만 흉내 낸다:
 * 처음 값, `onChange`, 저장할 때 꺼내는 창구(`read`). 에디터 자체는 코어의 테스트와 E2E가 본다.
 * 테스트 파일이 `vi.mock('@isaacwell/kasl/admin', …)`으로 `BodyField` 자리에 끼운다.
 */
export function FakeBodyField({ label, initialValue, handleRef, error, onChange }: BodyFieldProps) {
  const [html, setHtml] = useState(initialValue?.html ?? '');
  const handle: BodyFieldHandle = {
    read: () => ({ html, images: initialValue?.images ?? [] }),
    check: () => true,
    snapshot: () => null,
    focus: () => undefined,
    goToFillIn: () => undefined,
    goToImageNeedingDescription: () => false,
    replace: (document) => {
      setHtml(document.html);
      onChange?.();
    },
    saved: () => undefined,
    baseVersion: (loaded) => loaded,
  };
  useImperativeHandle(handleRef, () => handle);
  return (
    <>
      <textarea
        aria-label={label}
        value={html}
        onChange={(event) => {
          setHtml(event.target.value);
          onChange?.();
        }}
      />
      {error !== undefined && <p>{error}</p>}
    </>
  );
}
