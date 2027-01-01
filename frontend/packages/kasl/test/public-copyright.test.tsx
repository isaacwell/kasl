// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { COPYRIGHT_AGENT_URL, type CopyrightAgent } from '../src/moderation/CopyrightPage.tsx';
import { COPYRIGHT_PATH, createCopyrightRoutes } from '../src/moderation/routes.tsx';
import { moderation } from '../src/moderation/site.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';

/*
 * 공개 페이지 "저작권 보호 안내" (`/copyright`, 저작권법 제103조 ④, 시행령 제44조).
 * 주소와 API가 백엔드(`CopyrightPublicPages.PATH`, `LegalRequestController.PUBLIC_AGENT`)와 같은 글자인지,
 * 수령인을 적었을 때와 적지 않았을 때 무엇을 보이는지, 사이트 묶음이 라우트와 푸터 링크를 더하는지 본다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};
const fetchMock = vi.fn<typeof fetch>();
const NotFound = () => <PageHeading>not found</PageHeading>;
const routes = createCopyrightRoutes({
  loading: () => <p role="status">loading</p>,
  failed: ({ onRetry }) => <button onClick={onRetry}>retry</button>,
  classNames: { title: 'title' },
});

const agent = (overrides: Partial<CopyrightAgent> = {}): CopyrightAgent => ({
  configured: true,
  name: '홍길동',
  department: '운영팀',
  phone: '02-123-4567',
  fax: null,
  faxNoneReason: '팩스를 쓰지 않음',
  email: 'copyright@example.org',
  address: '서울시 종로구 1',
  resumeRequestDays: 30,
  ...overrides,
});

const json = (body: unknown, status = 200) =>
  Promise.resolve(
    new Response(JSON.stringify(body), {
      status,
      headers: { 'Content-Type': status === 200 ? 'application/json' : 'application/problem+json' },
    }),
  );

function open(path: string, replies: Record<string, () => Promise<Response>>) {
  fetchMock.mockImplementation((input) => {
    const url = input instanceof Request ? input.url : input.toString();
    return replies[url]?.() ?? json({ status: 404, code: 'not-found' }, 404);
  });
  const router = createMemoryRouter(
    createPublicRoutes(routes, { config, siteName: 'KASL', layout: Outlet, notFound: NotFound }),
    { initialEntries: [path] },
  );
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}
const h1 = (name: string) => screen.findByRole('heading', { level: 1, name });

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

describe('저작권 보호 안내 (/copyright)', () => {
  it('주소와 API가 백엔드와 같고, 첫 HTML은 서버가 그린다', () => {
    expect(COPYRIGHT_PATH).toBe('/copyright');
    expect(COPYRIGHT_AGENT_URL).toBe('/api/public/copyright-agent');
    expect(routes.map((route) => [route.path, route.render])).toEqual([['/copyright', 'server']]);
  });

  it('수령인의 성명·소속, 연락처와 중단·재개 요청 방법을 보인다. 팩스가 없으면 그 까닭을 적는다', async () => {
    open('/copyright', { [COPYRIGHT_AGENT_URL]: () => json(agent()) });

    await h1('저작권 보호 안내');
    await waitFor(() => {
      expect(document.title).toBe('저작권 보호 안내 - KASL');
    });
    const section = within(
      screen.getByRole('region', { name: '중단·재개 요청을 받는 사람(수령인)' }),
    );
    expect(
      section.getAllByRole('term').map((term) => [term.textContent, term.nextSibling?.textContent]),
    ).toEqual([
      ['성명·소속', '홍길동 (운영팀)'],
      ['전화번호', '02-123-4567'],
      ['팩스번호', '없음(팩스를 쓰지 않음)'],
      ['이메일', 'copyright@example.org'],
      ['우편물을 받을 주소', '서울시 종로구 1'],
    ]);
    expect(screen.queryByText('수령인 정보를 준비하고 있습니다.')).toBeNull();
    expect(screen.getByText(/별지 제40호서식/)).toBeDefined();
    // 재개 요청 기간은 서버가 준 값(시행령 제42조 ①)으로 적는다
    expect(screen.getByText(/중단 통보를 받은 날부터 30일 안에/)).toBeDefined();
    expect(screen.getByText(/제103조 제6항/)).toBeDefined();
  });

  it('다른 언어의 화면에서는 관리자가 적은 값의 언어를 lang으로 알린다. 화면의 언어로 된 말과 번호에는 붙이지 않는다', async () => {
    open('/en/copyright', { [`${COPYRIGHT_AGENT_URL}?locale=en`]: () => json(agent()) });
    await screen.findByText('홍길동 (운영팀)');

    const written = [...document.querySelectorAll('dl [lang]')].map((value) => [
      value.getAttribute('lang'),
      value.textContent,
    ]);
    expect(written).toEqual([
      ['ko', '홍길동 (운영팀)'],
      ['ko', '팩스를 쓰지 않음'],
      ['ko', '서울시 종로구 1'],
    ]);
    expect(screen.getByText(/^None \(/).textContent).toBe('None (팩스를 쓰지 않음)');
  });

  it('기본 언어의 화면에는 lang을 붙이지 않는다', async () => {
    open('/copyright', { [COPYRIGHT_AGENT_URL]: () => json(agent()) });
    await screen.findByText('홍길동 (운영팀)');

    expect(document.querySelector('dl [lang]')).toBeNull();
  });

  it('수령인을 다 적지 않았으면 "준비 중"을 보이고 연락처 목록은 없다', async () => {
    open('/copyright', {
      [COPYRIGHT_AGENT_URL]: () =>
        json(
          agent({
            configured: false,
            name: null,
            department: null,
            phone: null,
            email: null,
            address: null,
            faxNoneReason: null,
          }),
        ),
    });

    await h1('저작권 보호 안내');
    expect(await screen.findByText('수령인 정보를 준비하고 있습니다.')).toBeDefined();
    expect(screen.queryAllByRole('term')).toHaveLength(0);
  });

  it('불러오지 못하면 사이트의 실패 화면을 보인다', async () => {
    open('/copyright', {
      [COPYRIGHT_AGENT_URL]: () => json({ status: 500, code: 'internal' }, 500),
    });

    expect(await screen.findByRole('button', { name: 'retry' })).toBeDefined();
  });
});

describe('신고 모듈의 사이트 묶음', () => {
  it('이용약관과 "저작권 보호 안내"의 라우트와 푸터 링크(데이터)를 더한다', () => {
    const module = moderation();
    expect(module.id).toBe('moderation');
    expect(module.routes.map((route) => [route.path, route.render])).toEqual([
      ['/terms', 'server'],
      ['/terms/:version', 'server'],
      ['/terms/:version/comparison', 'server'],
      ['/copyright', 'server'],
    ]);
    // 푸터와 사이트맵에 저작권 보호 안내, 이용약관의 차례로 나온다
    expect(module.footerLinks?.map((link) => link.path)).toEqual(['/copyright', '/terms']);
    expect(module.layout).toBeUndefined();
  });
});
