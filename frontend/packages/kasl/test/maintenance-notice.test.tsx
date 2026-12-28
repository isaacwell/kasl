// @vitest-environment jsdom
import { act, cleanup, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { INITIAL_DATA_ELEMENT_ID } from '../src/api/query.ts';
import type { MaintenanceNotice } from '../src/api/types.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { defineSite } from '../src/site/define.ts';
import { MAINTENANCE_NOTICE_URL } from '../src/site/MaintenanceNotice.tsx';
import { createSitePublicApp } from '../src/site/public.tsx';
import { track, unmountAll } from './mounted.ts';

/*
 * 공개 화면의 시스템 점검 안내: 안내가 실려 온 탭을 열어 두면 관리자가 일정을 변경하거나 취소한 것이 5분 안에 반영된다.
 */

const NOW = new Date('2027-03-02T10:00:00+09:00');
const NOTICE: MaintenanceNotice = {
  startsAt: '2027-03-02T22:00:00+09:00',
  endsAt: '2027-03-02T23:00:00+09:00',
  reason: '서버를 교체합니다.',
};
const FIVE_MINUTES = 5 * 60_000;

/** 안내 API의 다음 답. `null`이면 요청이 실패한다 */
let answer: { notice: MaintenanceNotice | null } | null;

const place = () => screen.queryByRole('region', { name: '시스템 점검 안내' });
const requests = () =>
  vi
    .mocked(fetch)
    .mock.calls.map(([input]) => (input instanceof Request ? input.url : String(input)))
    .filter((url) => url.includes(MAINTENANCE_NOTICE_URL));

async function open(seed?: { notice: MaintenanceNotice | null }) {
  const app = createSitePublicApp(
    defineSite({
      name: () => '데모재단',
      routes: [
        {
          path: '/about',
          page: () => <PageHeading>소개</PageHeading>,
          render: 'prerender',
          title: '소개',
          description: '소개',
        },
      ],
    }),
    {
      config: {
        i18n: { defaultLocale: 'ko', locales: ['ko'] },
        theme: { dark: 'off' },
        imageSlots: {},
      },
    },
  );
  window.history.replaceState(null, '', '/about');
  const root = document.createElement('div');
  root.id = 'root';
  document.body.append(root);
  if (seed !== undefined) {
    const script = document.createElement('script');
    script.type = 'application/json';
    script.id = INITIAL_DATA_ELEMENT_ID;
    script.textContent = JSON.stringify({
      queries: [{ url: MAINTENANCE_NOTICE_URL, data: seed }],
    });
    document.body.append(script);
  }
  act(() => {
    track(app.mount());
  });
  await pass(100);
}

const pass = (ms: number) =>
  act(async () => {
    await vi.advanceTimersByTimeAsync(ms);
  });

beforeEach(() => {
  vi.useFakeTimers({ now: NOW });
  answer = { notice: NOTICE };
  vi.stubGlobal('scrollTo', vi.fn());
  vi.stubGlobal(
    'fetch',
    vi.fn((input: RequestInfo | URL) => {
      const url = input instanceof Request ? input.url : String(input);
      if (!url.includes(MAINTENANCE_NOTICE_URL)) {
        return Promise.resolve(new Response(null, { status: 404 }));
      }
      return answer === null
        ? Promise.resolve(new Response(null, { status: 503 }))
        : Promise.resolve(Response.json(answer));
    }),
  );
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.useRealTimers();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('열어 둔 공개 화면의 시스템 점검 안내', () => {
  it('관리자가 일정을 취소하면 5분 안에 사라진다', async () => {
    await open({ notice: NOTICE });
    expect(place()?.textContent).toContain('서버를 교체합니다.');
    expect(requests()).toEqual([]);

    answer = { notice: null };
    await pass(FIVE_MINUTES + 1000);

    expect(requests()).toHaveLength(1);
    expect(place()).toBeNull();
  });

  it('관리자가 일정을 변경하면 새 내용으로 바뀐다', async () => {
    await open({ notice: NOTICE });

    answer = { notice: { ...NOTICE, reason: '일정을 하루 미뤘습니다.' } };
    await pass(FIVE_MINUTES + 1000);

    expect(place()?.textContent).toContain('일정을 하루 미뤘습니다.');
  });

  it('다시 묻는 요청이 실패하면(점검이 시작돼 서버가 답하지 않음) 앞의 안내를 그대로 둔다', async () => {
    await open({ notice: NOTICE });

    answer = null;
    await pass(FIVE_MINUTES + 1000);

    expect(requests()).toHaveLength(1);
    expect(place()?.textContent).toContain('서버를 교체합니다.');
  });

  it('안내가 실려 오지 않은 화면은 묻지 않는다', async () => {
    await open();

    await pass(FIVE_MINUTES * 2);

    expect(place()).toBeNull();
    expect(requests()).toEqual([]);
  });
});
