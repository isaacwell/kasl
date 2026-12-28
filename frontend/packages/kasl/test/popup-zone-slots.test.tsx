// @vitest-environment jsdom
/**
 * 팝업존 자리를 둘 이상 둔 사이트: 자리마다 자기 위치의 공지만 보이고, 공지가 없는 자리는 자기 대체 내용을 보인다.
 * 제목을 다르게 주면 영역의 이름이 다르고, 같으면 개발할 때 콘솔에 알린다.
 */
import { act, cleanup, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { INITIAL_DATA_ELEMENT_ID } from '../src/api/query.ts';
import type { PopupZonePlacementValue } from '../src/api/types.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { defineSite } from '../src/site/define.ts';
import type { PopupZoneItem } from '../src/site/PopupZone.tsx';
import { createSitePublicApp } from '../src/site/public.tsx';
import { PopupZoneSlot, popupZoneUrl } from '../src/site-ui/PopupZoneSlot.tsx';
import { track, unmountAll } from './mounted.ts';

/** 개발 서버인지. 배포한 화면의 동작을 볼 때만 끈다 */
const development = vi.hoisted(() => ({ on: true }));
vi.mock('../src/headless/development.ts', () => ({ isDevelopment: () => development.on }));

const PLACEMENTS = ['TOP', 'LEFT', 'CONTENT'] as const satisfies PopupZonePlacementValue[];

type Placement = (typeof PLACEMENTS)[number];

const DISTINCT = { TOP: '긴급 알림', LEFT: '행사 안내' } as const;

function mount(
  notices: Record<Placement, PopupZoneItem[]>,
  titles: Partial<Record<Placement, string>>,
) {
  window.history.replaceState(null, '', '/notices');
  const root = document.createElement('div');
  root.id = 'root';
  const seed = document.createElement('script');
  seed.type = 'application/json';
  seed.id = INITIAL_DATA_ELEMENT_ID;
  seed.textContent = JSON.stringify({
    queries: PLACEMENTS.map((placement) => ({
      url: popupZoneUrl(placement),
      data: notices[placement],
    })),
  });
  document.body.append(root, seed);
  const app = createSitePublicApp(
    defineSite({
      name: () => '데모재단',
      routes: [
        {
          path: '/notices',
          page: () => (
            <>
              <PageHeading>알리는 곳</PageHeading>
              {PLACEMENTS.map((placement) => (
                <div key={placement} data-testid={placement}>
                  <PopupZoneSlot
                    placement={placement}
                    {...(titles[placement] === undefined ? {} : { title: titles[placement] })}
                    fallback={<p>{placement} 대체 내용</p>}
                  />
                </div>
              ))}
            </>
          ),
          render: 'prerender',
          title: '알리는 곳',
          description: '알리는 곳',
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
  act(() => {
    track(app.mount());
  });
}

const NONE = { TOP: [], LEFT: [], CONTENT: [] };

/** 콘솔에 나온 팝업존 자리의 알림 */
const titleErrors = () =>
  vi
    .mocked(console.error)
    .mock.calls.map(([message]) => String(message))
    .filter((message) => message.includes('PopupZoneSlot'));

beforeEach(() => {
  vi.spyOn(console, 'error').mockImplementation(() => undefined);
  vi.stubGlobal(
    'fetch',
    vi.fn(() => Promise.resolve(new Response('{}', { status: 404 }))),
  );
});

afterEach(() => {
  unmountAll();
  cleanup();
  document.body.innerHTML = '';
  vi.unstubAllGlobals();
  development.on = true;
  vi.restoreAllMocks();
});

it('자리마다 자기 위치의 공지만 보이고, 공지가 없는 자리는 자기 대체 내용을 보인다', async () => {
  mount(
    {
      TOP: [{ id: 1, title: '상단 공지' }],
      LEFT: [],
      CONTENT: [
        { id: 2, title: '본문 공지 하나' },
        { id: 3, title: '본문 공지 둘' },
      ],
    },
    DISTINCT,
  );
  await waitFor(() => {
    expect(screen.getAllByRole('region')).toHaveLength(2);
  });

  const top = screen.getByTestId('TOP');
  const left = screen.getByTestId('LEFT');
  const content = screen.getByTestId('CONTENT');
  expect(top.querySelector('section')?.dataset['placement']).toBe('top');
  expect(within(top).getByText('상단 공지')).toBeDefined();
  expect(top.textContent).not.toContain('본문 공지');
  expect(left.querySelector('section')).toBeNull();
  expect(within(left).getByText('LEFT 대체 내용')).toBeDefined();
  expect(content.querySelector('section')?.dataset['placement']).toBe('content');
  expect(content.textContent).toContain('본문 공지 둘');
  expect(content.textContent).not.toContain('상단 공지');
});

it('제목을 다르게 준 자리는 영역의 이름이 다르고, 주지 않은 자리는 "알림"이다', async () => {
  mount(
    { ...NONE, TOP: [{ id: 1, title: '상단 공지' }], CONTENT: [{ id: 2, title: '본문 공지' }] },
    DISTINCT,
  );

  const top = await screen.findByRole('region', { name: '긴급 알림' });
  const content = await screen.findByRole('region', { name: '알림' });
  expect(screen.getByTestId('TOP').contains(top)).toBe(true);
  expect(screen.getByTestId('CONTENT').contains(content)).toBe(true);
  expect(titleErrors()).toEqual([]);
});

it('공지가 없어도 제목이 같은 자리가 둘 이상이면 이유와 할 일을 콘솔에 한 번 알린다', () => {
  mount(NONE, {});

  expect(titleErrors()).toHaveLength(1);
  expect(titleErrors()[0]).toContain('"알림"');
  expect(titleErrors()[0]).toContain('화면 낭독기 사용자가 구분하지 못합니다');
  expect(titleErrors()[0]).toContain('title 속성에 서로 다른 제목을 주세요');
});

it('화면을 떠난 자리의 제목은 다음 화면의 자리와 겹친 것으로 세지 않는다', () => {
  mount(NONE, DISTINCT);
  unmountAll();
  document.body.innerHTML = '';
  mount(NONE, DISTINCT);

  expect(titleErrors()).toEqual([]);
});

it('배포한 화면에서는 제목이 같아도 콘솔에 알리지 않고 그대로 그린다', () => {
  development.on = false;
  mount(NONE, {});

  expect(titleErrors()).toEqual([]);
  expect(screen.getByText('CONTENT 대체 내용')).toBeDefined();
});
