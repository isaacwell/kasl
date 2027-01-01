// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  PublicPolicyComparisonView,
  PublicPolicyVersionView,
  PublicPolicyView,
} from '../src/api/types.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { member } from '../src/member/site.tsx';
import { moderation } from '../src/moderation/site.ts';
import {
  TERMS_PATH,
  TERMS_URL,
  TERMS_VERSION_PATH,
  createTermsRoutes,
  termsComparisonUrl,
  termsVersionUrl,
} from '../src/site/Terms.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { rendered } from '../styleguide/rendered-html.ts';

/*
 * 이용약관의 공개 화면. 주소·제목·초기 데이터의 주소가 백엔드(`TermsPublicPages`)와 같은 글자인지와,
 * 시행 중인 버전·예고·이전 버전·준비 중을 어떻게 보이는지 본다. 처리방침과 같은 부품이라 목차는 `public-privacy.test.tsx`가 본다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};
const fetchMock = vi.fn<typeof fetch>();
const NotFound = () => <PageHeading>not found</PageHeading>;
const routes = createTermsRoutes({
  loading: () => <p role="status">loading</p>,
  failed: ({ onRetry }) => <button onClick={onRetry}>retry</button>,
  notFound: NotFound,
  classNames: { title: 'title', link: 'link' },
});

const current = (overrides: Partial<PublicPolicyView> = {}): PublicPolicyView => ({
  version: 2,
  effectiveFrom: '2026-08-01T15:00:00Z',
  renderedHtml: rendered('<h2>제1조(목적)</h2><p>이용 조건</p>'),
  previousVersions: [
    { version: 1, effectiveFrom: '2025-01-01T15:00:00Z', effectiveTo: '2026-08-01T15:00:00Z' },
  ],
  upcoming: null,
  processorName: null,
  ...overrides,
});
const version = (overrides: Partial<PublicPolicyVersionView> = {}): PublicPolicyVersionView => ({
  version: 1,
  status: 'ARCHIVED',
  effectiveFrom: '2025-01-01T15:00:00Z',
  effectiveTo: '2026-08-01T15:00:00Z',
  renderedHtml: rendered('<p>옛 본문</p>'),
  majorChange: false,
  reconsentRequired: false,
  changeReason: null,
  currentVersion: 2,
  previousVersion: null,
  processorName: null,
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
  const view = render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { router, view };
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

describe('라우트', () => {
  it('주소와 첫 HTML 유형이 백엔드의 제공자와 같다', () => {
    expect(routes.map((route) => [route.path, route.render])).toEqual([
      [TERMS_PATH, 'server'],
      [TERMS_VERSION_PATH, 'server'],
      ['/terms/:version/comparison', 'server'],
    ]);
    // 백엔드 `TermsPublicPages.PATH`, `PolicyPublicController.TERMS`·`TERMS_VERSIONS`
    expect(TERMS_PATH).toBe('/terms');
    expect(TERMS_VERSION_PATH).toBe('/terms/:version');
    expect(TERMS_URL).toBe('/api/public/terms');
    expect(termsVersionUrl('007')).toBe('/api/public/terms/versions/7');
  });

  it('라우트와 푸터 링크는 신고 모듈의 묶음이 더한다: 회원 모듈이 없는 사이트에도 있고, 둘 다 넣어도 한 번이다', () => {
    const pathsOf = (module: ReturnType<typeof member>) => [
      module.routes.map((route) => route.path),
      (module.footerLinks ?? []).map((link) => link.path),
    ];
    for (const paths of pathsOf(moderation())) {
      expect(paths.filter((path) => path === TERMS_PATH)).toHaveLength(1);
    }
    for (const paths of pathsOf(member())) expect(paths).not.toContain(TERMS_PATH);
  });
});

describe('시행 중인 이용약관 (/terms)', () => {
  it('제목(그때의 처리자 이름), 시행일(한국 시간), 본문, 이전 버전의 목록을 보이고 개인정보 요구 링크는 없다', async () => {
    open('/terms', {
      [TERMS_URL]: () => json({ current: current({ processorName: '데모재단' }) }),
    });

    await h1('데모재단 이용약관');
    await waitFor(() => {
      expect(document.title).toBe('데모재단 이용약관 - KASL');
    });
    // 2026-08-01T15:00Z = 8월 2일 0시 KST
    expect(document.querySelector('time')?.dateTime).toBe('2026-08-02');
    expect(screen.getByText(/^버전 2 · /).textContent).toBe('버전 2 · 2026. 8. 2.부터 시행');
    expect(screen.getByRole('heading', { level: 2, name: '제1조(목적)' })).toBeDefined();
    const history = within(screen.getByRole('navigation', { name: '이전 버전' }));
    expect(
      history
        .getByRole('link', { name: '버전 1 (2025. 1. 2. ~ 2026. 8. 2.)' })
        .getAttribute('href'),
    ).toBe('/terms/1');
    expect(screen.queryByRole('link', { name: /개인정보/ })).toBeNull();
  });

  it('다음 버전이 예고 중이면 시행일을 알리고 그 버전으로 가는 링크를 둔다', async () => {
    open('/terms', {
      [TERMS_URL]: () =>
        json({
          current: current({
            previousVersions: [],
            upcoming: {
              version: 3,
              effectiveFrom: '2026-12-31T15:00:00Z',
              majorChange: false,
              reconsentRequired: false,
              changeReason: null,
            },
          }),
        }),
    });

    await h1('이용약관');
    expect(
      screen.getByText(/2027\. 1\. 1\.부터 새 이용약관\(버전 3\)이 시행됩니다\./),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: '시행 예정인 약관 보기' }).getAttribute('href')).toBe(
      '/terms/3',
    );
    expect(screen.queryByRole('navigation', { name: '이전 버전' })).toBeNull();
    expect(screen.queryByText(/회원에게 불리한 변경/)).toBeNull();
  });

  it('예고한 변경이 회원에게 불리하면 그 사실과 다시 동의를 받는다는 것을 함께 알린다', async () => {
    open('/terms', {
      [TERMS_URL]: () =>
        json({
          current: current({
            upcoming: {
              version: 3,
              effectiveFrom: '2026-12-31T15:00:00Z',
              majorChange: true,
              reconsentRequired: true,
              changeReason: null,
            },
          }),
        }),
    });

    await h1('이용약관');
    expect(
      screen.getByText(
        /시행됩니다\. 불리한 변경이 있습니다\. 시행되면 로그인한 회원에게 다시 동의를 받습니다\./,
      ),
    ).toBeDefined();
  });

  it('회원이 없는 사이트의 불리한 변경은 다시 동의를 말하지 않는다: 시행 중인 버전의 예고와 예고 중인 버전', async () => {
    const upcoming = {
      version: 3,
      effectiveFrom: '2026-12-31T15:00:00Z',
      majorChange: true,
      reconsentRequired: false,
      changeReason: null,
    };
    open('/terms', { [TERMS_URL]: () => json({ current: current({ upcoming }) }) });
    await h1('이용약관');
    expect(
      screen.getByText(/시행됩니다\. 이 사이트를 이용하는 사람에게 불리한 변경이 있습니다\./),
    ).toBeDefined();
    expect(screen.queryByText(/회원/)).toBeNull();
    cleanup();

    open('/terms/3', {
      [termsVersionUrl(3)]: () =>
        json(version({ ...upcoming, status: 'SCHEDULED', effectiveTo: null })),
    });
    await h1('시행 예정인 이용약관(버전 3)');
    expect(
      screen.getByText(/이 사이트를 이용하는 사람에게 불리한 변경이 있습니다\.$/),
    ).toBeDefined();
  });

  it('파는 사이트가 약관을 변경하는 이유는 예고와 예고 중인 버전의 화면에 보인다', async () => {
    const upcoming = {
      version: 3,
      effectiveFrom: '2026-12-31T15:00:00Z',
      majorChange: false,
      reconsentRequired: false,
      changeReason: '청약철회 기간을 14일로 늘립니다.',
    };
    open('/terms', { [TERMS_URL]: () => json({ current: current({ upcoming }) }) });
    await h1('이용약관');
    expect(
      screen.getByText(/시행됩니다\. 변경하는 이유: 청약철회 기간을 14일로 늘립니다\./),
    ).toBeDefined();
    cleanup();

    open('/terms/3', {
      [termsVersionUrl(3)]: () =>
        json(version({ ...upcoming, status: 'SCHEDULED', effectiveTo: null })),
    });
    await h1('시행 예정인 이용약관(버전 3)');
    expect(screen.getByText(/변경하는 이유: 청약철회 기간을 14일로 늘립니다\.$/)).toBeDefined();
  });

  it('시행한 버전이 없으면(current: null) "준비 중"을 보인다', async () => {
    open('/terms', { [TERMS_URL]: () => json({ current: null }) });

    await h1('이용약관');
    expect(screen.getByText('이용약관을 준비하고 있습니다.')).toBeDefined();
  });

  it('약관을 둘 수 없는 서버(404)면 사이트의 404 화면이다', async () => {
    open('/terms', {});

    await h1('not found');
  });

  it('다른 언어의 화면에서는 둘레의 문구만 그 언어이고 API에 언어를 붙인다', async () => {
    open('/en/terms', { [`${TERMS_URL}?locale=en`]: () => json({ current: current() }) });

    await h1('Terms of Use');
    expect(screen.getByRole('heading', { level: 2, name: '제1조(목적)' })).toBeDefined();
  });
});

describe('버전 하나 (/terms/:version)', () => {
  it('이전 버전: 지금은 적용하지 않는다고 알리고 시행 중인 버전으로 가는 링크를 둔다', async () => {
    open('/terms/1', { [termsVersionUrl(1)]: () => json(version()) });

    await h1('이용약관 버전 1');
    expect(screen.getByText('지금은 적용하지 않는 이전 버전입니다.')).toBeDefined();
    expect(screen.getByText('옛 본문')).toBeDefined();
    expect(
      screen.getByRole('link', { name: '지금 시행 중인 이용약관 보기' }).getAttribute('href'),
    ).toBe('/terms');
  });

  it('예고 중인 버전: 제목과 안내가 "시행 예정"이다', async () => {
    open('/terms/3', {
      [termsVersionUrl(3)]: () =>
        json(
          version({
            version: 3,
            status: 'SCHEDULED',
            effectiveFrom: '2026-12-31T15:00:00Z',
            effectiveTo: null,
          }),
        ),
    });

    await h1('시행 예정인 이용약관(버전 3)');
    expect(screen.getByText(/^아직 시행 전인 이용약관입니다\./)).toBeDefined();
  });

  it('수가 아닌 버전 번호도, 없는 버전도 404 화면이다', async () => {
    open('/terms/abc', {});
    await h1('not found');
    cleanup();

    open('/terms/9', {});
    await h1('not found');
  });
});

describe('변경 전후 비교 (/terms/:version/comparison)', () => {
  const comparison = (status: 'CURRENT' | 'SCHEDULED' = 'CURRENT'): PublicPolicyComparisonView => ({
    previous: {
      version: 1,
      status: status === 'CURRENT' ? 'ARCHIVED' : 'CURRENT',
      effectiveFrom: '2025-01-01T15:00:00Z',
      renderedHtml: rendered('<h2>보유 기간</h2><p>문의는 6개월 보관한 뒤 파기합니다.</p>'),
    },
    target: {
      version: 2,
      status,
      effectiveFrom: '2026-08-01T15:00:00Z',
      renderedHtml: rendered('<h2>보유 기간</h2><p>문의는 1년 보관한 뒤 파기합니다.</p>'),
    },
  });

  it('앞선 버전이 있으면 시행 중인 화면과 버전 하나의 화면에 "이전 버전과 비교" 링크를 둔다', async () => {
    const link = () => screen.queryByRole('link', { name: /이전 버전과 비교/ });
    open('/terms', { [TERMS_URL]: () => json({ current: current() }) });
    await screen.findByRole('heading', { level: 1 });
    expect(link()?.getAttribute('href')).toBe('/terms/2/comparison');
    cleanup();

    open('/terms/3', {
      [termsVersionUrl(3)]: () =>
        json(version({ version: 3, status: 'SCHEDULED', previousVersion: 2 })),
    });
    await screen.findByRole('heading', { level: 1 });
    expect(link()?.textContent).toBe('이전 버전과 비교 (버전 2)');
    expect(link()?.getAttribute('href')).toBe('/terms/3/comparison');
    cleanup();

    // 첫 버전
    open('/terms/1', { [termsVersionUrl(1)]: () => json(version()) });
    await screen.findByRole('heading', { level: 1 });
    expect(link()).toBeNull();
  });

  it('제목에 문서 이름과 두 버전을 적고, 달라진 줄과 두 버전의 링크를 보인다', async () => {
    open('/terms/2/comparison', { [termsComparisonUrl(2)]: () => json(comparison()) });

    await h1('이용약관 버전 2와 버전 1의 비교');
    await waitFor(() => {
      expect(document.title).toBe('이용약관 버전 2와 버전 1의 비교 - KASL');
    });
    expect(screen.getByText(/^달라진 곳이 1곳 있습니다\./)).toBeDefined();
    const table = screen.getByRole('table', {
      name: '버전 1(2025. 1. 2. 시행)과 버전 2(2026. 8. 2. 시행)의 비교',
    });
    expect(table.querySelector('del')?.textContent).toBe('6개월');
    expect(table.querySelector('ins')?.textContent).toBe('1년');
    expect(screen.getByRole('link', { name: '버전 2 전체 보기' }).getAttribute('href')).toBe(
      '/terms',
    );
    expect(screen.getByRole('link', { name: '버전 1 전체 보기' }).getAttribute('href')).toBe(
      '/terms/1',
    );
  });

  it('시행 예정인 버전은 표 제목에서 시행 예정이라고 알린다', async () => {
    open('/terms/2/comparison', { [termsComparisonUrl(2)]: () => json(comparison('SCHEDULED')) });

    await h1('이용약관 버전 2와 버전 1의 비교');
    expect(screen.getByRole('table', { name: /버전 2\(2026\. 8\. 2\. 시행 예정\)/ })).toBeDefined();
  });

  it('첫 버전·초안·없는 버전(404)과 수가 아닌 버전 번호는 404 화면이다', async () => {
    open('/terms/1/comparison', {});
    await h1('not found');
    cleanup();

    open('/terms/abc/comparison', {});
    await h1('not found');
  });
});
