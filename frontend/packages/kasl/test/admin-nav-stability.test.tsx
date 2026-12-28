// @vitest-environment jsdom
import { act, cleanup, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdminExtensions, AdminNavItem } from '../src/admin/index.ts';
import type { AdminRoute } from '../src/routing/routes.ts';
import { createAiAdmin } from '../src/ai/admin/index.ts';
import { AI_NAV_STATUS_DEADLINE_MS } from '../src/ai/admin/HeaderLinks.tsx';
import { createBoardAdmin } from '../src/board/admin/index.ts';
import { createCommentAdmin } from '../src/comment/admin/index.ts';
import { createMemberAdmin } from '../src/member/admin/index.ts';
import { createModerationAdmin } from '../src/moderation/admin/index.ts';
import { mergeExtensions } from '../src/site/admin/index.ts';
import { ME, createBackend, json, me, mountApp, problem } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 관리자 메뉴는 한 번 그린 링크의 순서와 위치가 바뀌지 않는다.
 *
 * 메뉴를 그린 뒤에 늦게 온 응답(모듈의 메뉴 거르기, 점검 안내)이 링크를 끼워 넣으면 그 아래 링크가 밀려
 * 누르던 링크가 포인터 밑에서 빠진다. 선택 모듈 모두의 끼우는 부품(`extensions`)을 실제 사이트처럼 합쳐 끼우고,
 * 첫 화면 정보(`me`) 밖의 응답을 모두 붙잡아 두었다가 하나씩 풀면서 매번 "앞서 그린 링크가 그대로 앞에 있다"를 본다.
 * 모듈이 늘거나 모듈이 묻는 API가 늘어도 이 검사가 함께 돈다.
 */

const STATUS = 'GET /api/admin/ai/status';
const NOTICE = 'GET /api/public/maintenance-notice';

const glossaryMenu = {
  key: 'ai-glossary',
  label: 'AI 번역 용어집',
  group: 'SETTINGS' as const,
  zone: 'CORE' as const,
  order: 400,
  personalData: false,
  actions: ['VIEW' as const, 'UPDATE' as const],
};
const aiStatus = {
  enabled: true,
  paused: false,
  available: true,
  provider: 'fake',
  tasks: [{ key: 'translate', runnable: false, inputs: [] }],
  limit: { dailyLimit: 50, usedToday: 3 },
};

/** 실제 사이트처럼 모든 선택 모듈의 메뉴·라우트·끼우는 부품을 합친다(`createSiteAdminApp`과 같은 합치기) */
function allModules(): {
  nav: AdminNavItem[];
  routes: AdminRoute[];
  extensions: AdminExtensions;
} {
  const modules: readonly {
    nav: readonly AdminNavItem[];
    routes: readonly AdminRoute[];
    extensions?: AdminExtensions;
  }[] = [
    createBoardAdmin(),
    createMemberAdmin(),
    createModerationAdmin(),
    createCommentAdmin(),
    createAiAdmin(),
  ];
  return {
    nav: modules.flatMap((module) => module.nav),
    routes: modules.flatMap((module) => module.routes),
    extensions: mergeExtensions(modules.map((module) => module.extensions ?? {})),
  };
}

type Answer = () => Response;

/**
 * `me` 밖의 요청을 모두 붙잡아 두는 가짜 서버. `answers`에 없는 주소는 풀 때 404다.
 * 붙잡은 요청은 `held`에 들어온 차례로 쌓이고 `release`로 하나씩 푼다.
 */
function heldBackend(answers: Record<string, Answer>) {
  const held: { key: string; release: () => void }[] = [];
  const routes = new Proxy<Record<string, () => Response | Promise<Response>>>(
    {},
    {
      get(_target, key) {
        if (typeof key !== 'string') return undefined;
        if (key === ME) return () => json(200, me({ menus: [...me().menus, glossaryMenu] }));
        return () =>
          new Promise<Response>((resolve) => {
            held.push({
              key,
              release: () => {
                resolve(answers[key]?.() ?? problem(404, 'not-found'));
              },
            });
          });
      },
    },
  );
  const backend = createBackend(routes);
  return { ...backend, held };
}

/** 대기 중인 응답·렌더를 흘려보낸다 */
async function settle() {
  await act(async () => {
    for (let i = 0; i < 5; i += 1) {
      await new Promise((resolve) => {
        setTimeout(resolve, 0);
      });
    }
  });
}

const navigation = () => screen.getByRole('navigation', { name: '관리자 메뉴' });
/** 메뉴의 링크 모두(접힌 묶음의 것도) */
const navLinks = () => Array.from(navigation().querySelectorAll('a'));
const labels = (links: readonly HTMLAnchorElement[]) => links.map((link) => link.textContent);

/** 앞서 그린 링크가 그대로(같은 요소, 같은 순서) 앞에 있고 새 링크는 끝에만 붙었는지 */
function expectStable(before: readonly HTMLAnchorElement[], after: readonly HTMLAnchorElement[]) {
  expect(labels(after.slice(0, before.length))).toEqual(labels(before));
  expect(after.slice(0, before.length).every((link, index) => link === before[index])).toBe(true);
}

/** 붙잡은 요청을 `pick`이 고른 차례로 하나씩 풀며 매번 메뉴가 밀리지 않았는지 본다. 푼 뒤 새로 온 요청도 푼다 */
async function releaseAll(
  backend: ReturnType<typeof heldBackend>,
  pick: (keys: readonly string[]) => number,
  skip: (key: string) => boolean = () => false,
) {
  let before = navLinks();
  for (;;) {
    const candidates = backend.held.filter((entry) => !skip(entry.key));
    if (candidates.length === 0) break;
    const next = candidates[pick(candidates.map((entry) => entry.key))];
    if (next === undefined) break;
    backend.held.splice(backend.held.indexOf(next), 1);
    next.release();
    await settle();
    const after = navLinks();
    expectStable(before, after);
    before = after;
  }
  return before;
}

const fifo = () => 0;
const lifo = (keys: readonly string[]) => keys.length - 1;

/** 처음 그려진 메뉴를 기다린다: 메뉴 상자가 생긴 바로 그때를 기준으로 삼는다 */
async function firstMenu() {
  await screen.findByRole('navigation', { name: '관리자 메뉴' });
  return navLinks();
}

const busy = () => navigation().querySelector('[aria-busy="true"]');

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  sessionStorage.clear();
  localStorage.clear();
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  localStorage.clear();
  window.history.replaceState(null, '', '/');
});

describe('관리자 메뉴는 그린 링크를 밀지 않는다', () => {
  const normal: Record<string, Answer> = {
    [STATUS]: () => json(200, aiStatus),
    [NOTICE]: () => json(200, { notice: null }),
  };

  for (const [order, pick] of [
    ['먼저 온 요청부터', fifo],
    ['나중에 온 요청부터', lifo],
  ] as const) {
    it(`정상 응답(${order} 풂): AI 항목은 메뉴가 확정된 뒤에 함께 그려진다`, async () => {
      const backend = heldBackend(normal);
      mountApp(backend.client, '/notices', allModules());
      const first = await firstMenu();
      // AI의 상태를 묻는 동안은 대시보드까지만 그리고 묶음 목록 자리는 기다린다
      expect(labels(first)).toEqual(['대시보드']);
      expect(busy()).not.toBeNull();

      const last = await releaseAll(backend, pick);

      expect(busy()).toBeNull();
      const names = labels(last);
      expect(names).toContain('AI 번역 용어집');
      expect(names).toContain('AI 사용량');
    });
  }

  it('오류: AI 항목을 감춘 채 바로 확정하고 그린 링크를 밀지 않는다', async () => {
    const backend = heldBackend({ ...normal, [STATUS]: () => problem(500, 'internal') });
    mountApp(backend.client, '/notices', allModules());
    await firstMenu();

    const last = await releaseAll(backend, fifo);

    expect(busy()).toBeNull();
    expect(labels(last)).not.toContain('AI 번역 용어집');
    expect(labels(last)).not.toContain('AI 사용량');
  });

  it('시간 초과: 기한이 지나면 AI 항목을 감춘 채 그리고, 뒤늦게 온 답은 이 화면에서 쓰지 않는다', async () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'], shouldAdvanceTime: true });
    const backend = heldBackend(normal);
    mountApp(backend.client, '/notices', allModules());
    await firstMenu();

    // AI의 상태만 답하지 않는다
    await releaseAll(backend, fifo, (key) => key === STATUS);
    expect(busy()).not.toBeNull();
    expect(labels(navLinks())).toEqual(['대시보드']);

    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_NAV_STATUS_DEADLINE_MS);
    });
    expect(busy()).toBeNull();
    const drawn = labels(navLinks());
    expect(drawn).toContain('사이트 설정');
    expect(drawn).not.toContain('AI 번역 용어집');

    // 뒤늦은 답(AI를 켰다)이 와도 메뉴는 그대로다
    const last = await releaseAll(backend, fifo);
    expect(labels(last)).toEqual(drawn);
  });

  it('AI 모듈이 없는 사이트: 기다리지 않고 처음부터 묶음 목록을 그리며 AI의 상태를 묻지 않는다', async () => {
    const backend = heldBackend(normal);
    mountApp(backend.client, '/notices');
    const first = await firstMenu();
    expect(busy()).toBeNull();
    expect(labels(first)).toContain('사이트 설정');

    const last = await releaseAll(backend, fifo);

    expect(backend.count(STATUS)).toBe(0);
    expect(labels(last)).toEqual(labels(first));
  });

  it('확정 전 목록에 없던 화면(AI 번역 용어집)으로 바로 들어오면 메뉴가 확정될 때 그 묶음을 편다', async () => {
    const backend = heldBackend(normal);
    mountApp(backend.client, '/ai/glossary', allModules());
    await firstMenu();

    await releaseAll(backend, fifo);

    const settings = screen.getByRole('button', { name: '설정' });
    expect(settings.getAttribute('aria-expanded')).toBe('true');
    const group = within(navigation());
    expect(group.getByRole('link', { name: 'AI 번역 용어집' }).getAttribute('aria-current')).toBe(
      'page',
    );
  });
});
