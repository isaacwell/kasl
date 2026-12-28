// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type {
  PublicPolicyComparisonView,
  PublicPolicyVersionView,
  PublicPolicyView,
} from '../src/api/types.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import {
  CHILD_PRIVACY_PATH,
  CHILD_PRIVACY_URL,
  PRIVACY_POLICY_URL,
  createPrivacyPolicyRoutes,
  privacyPolicyComparisonUrl,
  privacyPolicyVersionUrl,
} from '../src/site/PrivacyPolicy.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { PRIVACY_REQUEST_PATH as COMMENT_PRIVACY_REQUEST_PATH } from '../src/comment/api.ts';
import { PRIVACY_REQUEST_PATH } from '../src/site/PrivacyPolicy.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { rendered } from '../styleguide/rendered-html.ts';

/*
 * 처리방침의 공개 화면. 주소·제목·초기 데이터의 주소가 백엔드(`PolicyPublicPages`)와 같은 글자인지와,
 * 시행 중인 버전·예고·이전 버전을 어떻게 보이는지 본다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};
const fetchMock = vi.fn<typeof fetch>();
const NotFound = () => <PageHeading>not found</PageHeading>;
const routes = createPrivacyPolicyRoutes({
  loading: () => <p role="status">loading</p>,
  failed: ({ onRetry }) => <button onClick={onRetry}>retry</button>,
  notFound: NotFound,
  classNames: { title: 'title', link: 'link' },
});

const current = (overrides: Partial<PublicPolicyView> = {}): PublicPolicyView => ({
  version: 2,
  effectiveFrom: '2026-08-01T15:00:00Z',
  renderedHtml: rendered('<h2>처리 목적</h2><p>문의 응대</p>'),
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
const scrollIntoView = vi.fn();
const h1 = (name: string) => screen.findByRole('heading', { level: 1, name });

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
  // jsdom에는 scrollIntoView가 없다
  scrollIntoView.mockReset();
  Element.prototype.scrollIntoView = scrollIntoView;
});

afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

describe('라우트', () => {
  it('주소와 첫 HTML 유형이 백엔드의 제공자와 같다', () => {
    expect(routes.map((route) => [route.path, route.render])).toEqual([
      ['/privacy', 'server'],
      ['/privacy/children', 'server'],
      ['/privacy/:version', 'server'],
      ['/privacy/:version/comparison', 'server'],
    ]);
    // 아동용 개인정보 안내: 백엔드 `ChildPrivacyPublicPages.PATH`, `PolicyPublicController.CHILD`
    expect(CHILD_PRIVACY_PATH).toBe('/privacy/children');
    // 댓글 모듈이 주소만 따로 둔 비회원 요구 화면은 코어와 같다
    expect(COMMENT_PRIVACY_REQUEST_PATH).toBe(PRIVACY_REQUEST_PATH);
    expect(CHILD_PRIVACY_URL).toBe('/api/public/child-privacy');
    expect(PRIVACY_POLICY_URL).toBe('/api/public/privacy-policy');
    // 서버가 초기 데이터에 적는 주소는 버전 번호 그대로다
    expect(privacyPolicyVersionUrl('007')).toBe('/api/public/privacy-policy/versions/7');
    expect(privacyPolicyComparisonUrl('007')).toBe(
      '/api/public/privacy-policy/versions/7/comparison',
    );
    expect(privacyPolicyVersionUrl(3)).toBe('/api/public/privacy-policy/versions/3');
  });
});

describe('시행 중인 처리방침 (/privacy)', () => {
  it('그 버전을 만들 때의 처리자 이름이 있으면 제목을 "〈이름〉 개인정보 처리방침"으로 한다', async () => {
    open('/privacy', {
      [PRIVACY_POLICY_URL]: () => json(current({ processorName: '예시문화재단' })),
    });

    await h1('예시문화재단 개인정보 처리방침');
    await waitFor(() => {
      expect(document.title).toBe('예시문화재단 개인정보 처리방침 - KASL');
    });
  });

  it('제목, 시행일(한국 시간), 본문, 이전 버전의 목록을 보인다', async () => {
    open('/privacy', { [PRIVACY_POLICY_URL]: () => json(current()) });

    await h1('개인정보 처리방침');
    await waitFor(() => {
      expect(document.title).toBe('개인정보 처리방침 - KASL');
    });
    // 2026-08-01T15:00Z = 8월 2일 0시 KST
    expect(screen.getByText(/제2판 · 시행일/).querySelector('time')?.dateTime).toBe('2026-08-02');
    expect(screen.getByRole('heading', { level: 2, name: '처리 목적' })).toBeDefined();
    const history = within(screen.getByRole('navigation', { name: '이전 개인정보 처리방침' }));
    expect(
      history
        .getByRole('link', { name: '이전 제1판 (2025. 1. 2. ~ 2026. 8. 2.)' })
        .getAttribute('href'),
    ).toBe('/privacy/1');
  });

  it('다음 버전이 예고 중이면 알리고 그 버전으로 가는 링크를 둔다', async () => {
    open('/privacy', {
      [PRIVACY_POLICY_URL]: () =>
        json(
          current({
            previousVersions: [],
            upcoming: {
              version: 3,
              effectiveFrom: '2026-12-31T15:00:00Z',
              majorChange: true,
              reconsentRequired: true,
              changeReason: null,
            },
          }),
        ),
    });

    await h1('개인정보 처리방침');
    expect(
      screen.getByText(
        /이 처리방침은 곧 변경됩니다\. 중요한 내용이 변경됩니다\. 이미 동의한 분에게는 변경되는 내용에 다시 동의를 받습니다\./,
      ),
    ).toBeDefined();
    expect(
      screen
        .getByRole('link', { name: '시행 예정인 제3판 (2027. 1. 1. 시행)' })
        .getAttribute('href'),
    ).toBe('/privacy/3');
    expect(screen.queryByRole('navigation', { name: '이전 개인정보 처리방침' })).toBeNull();
  });

  it('시행 중인 처리방침이 없으면(404) 404 화면이 아니라 "준비 중"을 그린다(푸터·양식의 링크가 404로 가지 않게)', async () => {
    open('/privacy', {});

    await h1('개인정보 처리방침');
    expect(screen.getByText(/^개인정보 처리방침을 준비하고 있습니다/)).toBeDefined();
    expect(screen.queryByText('not found')).toBeNull();
  });

  it('다른 언어의 화면에서는 둘레의 문구만 그 언어이고 API에 언어를 붙인다', async () => {
    open('/en/privacy', { [`${PRIVACY_POLICY_URL}?locale=en`]: () => json(current()) });

    await h1('Privacy Policy');
    expect(screen.getByRole('link', { name: /^Previous version 1/ }).getAttribute('href')).toBe(
      '/en/privacy/1',
    );
  });

  it('한국어 본문은 lang="ko"로 감싸고 영어 화면에서만 한국어로만 있다고 알린다', async () => {
    open('/en/privacy', {
      [`${PRIVACY_POLICY_URL}?locale=en`]: () => json(current({ processorName: '예시문화재단' })),
    });
    const body = await screen.findByRole('heading', { level: 2, name: '처리 목적' });
    expect(body.closest('[lang]')?.getAttribute('lang')).toBe('ko');
    expect(document.querySelector('[data-kasl-single-language]')?.textContent).toBe(
      'This page is only available in Korean',
    );
    // 제목에 든 처리자 이름도 한국어로 읽는다
    const title = screen.getByRole('heading', { level: 1 });
    expect(title.querySelector('[lang="ko"]')?.textContent).toBe('예시문화재단');
    cleanup();

    open('/privacy', { [PRIVACY_POLICY_URL]: () => json(current()) });
    const korean = await screen.findByRole('heading', { level: 2, name: '처리 목적' });
    expect(korean.closest('#root [lang], section [lang]')).toBeNull();
    expect(document.querySelector('[data-kasl-single-language]')).toBeNull();
  });
});

describe('버전 하나 (/privacy/:version)', () => {
  it('이전 버전: 적용 기간과 "지금은 적용하지 않는다"를 알리고 시행 중인 버전으로 가는 링크를 둔다', async () => {
    open('/privacy/1', { [privacyPolicyVersionUrl(1)]: () => json(version()) });

    await h1('개인정보 처리방침 (제1판)');
    await waitFor(() => {
      expect(document.title).toBe('개인정보 처리방침 (제1판) - KASL');
    });
    expect(screen.getByText('현재는 적용하지 않는 이전 버전입니다.')).toBeDefined();
    expect(screen.getByText('옛 본문')).toBeDefined();
    expect(
      screen
        .getByRole('link', { name: '현재 시행 중인 개인정보 처리방침 보기' })
        .getAttribute('href'),
    ).toBe('/privacy');
  });

  it('예고 중인 버전: 제목과 안내가 "시행 예정"이다', async () => {
    open('/privacy/3', {
      [privacyPolicyVersionUrl(3)]: () =>
        json(
          version({
            version: 3,
            status: 'SCHEDULED',
            effectiveFrom: '2026-12-31T15:00:00Z',
            effectiveTo: null,
            majorChange: true,
          }),
        ),
    });

    await h1('개인정보 처리방침 (제3판, 시행 예정)');
    expect(
      screen.getByText(/^아직 시행하지 않은 버전입니다\..*중요한 내용이 변경됩니다\.$/),
    ).toBeDefined();
    expect(screen.getByText('시행 예정일').querySelector('time')?.dateTime).toBe('2027-01-01');
  });

  it('수가 아닌 버전 번호도, 없는 버전도 404 화면이다', async () => {
    open('/privacy/abc', {});
    await h1('not found');
    cleanup();

    open('/privacy/9', {});
    await h1('not found');
  });
});

describe('아동용 개인정보 안내 (/privacy/children)', () => {
  it('시행 중인 버전의 제목, 시행일, 본문과 처리방침으로 가는 링크를 보인다', async () => {
    open('/privacy/children', {
      [CHILD_PRIVACY_URL]: () =>
        json({
          current: {
            version: 1,
            effectiveFrom: '2026-08-01T15:00:00Z',
            renderedHtml: '<h2>내 정보는 무엇에 이용되나요?</h2><p>가입에 써요.</p>',
          },
        }),
    });

    await h1('아동용 개인정보 안내');
    await waitFor(() => {
      expect(document.title).toBe('아동용 개인정보 안내 - KASL');
    });
    expect(screen.getByText(/제1판 · 시행일/).querySelector('time')?.dateTime).toBe('2026-08-02');
    expect(
      screen.getByRole('heading', { level: 2, name: '내 정보는 무엇에 이용되나요?' }),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: '개인정보 처리방침 보기' }).getAttribute('href')).toBe(
      '/privacy',
    );
  });

  it('버전 번호 주소(/privacy/:version)가 아니라 아동용 안내를 연다', async () => {
    open('/privacy/children', { [CHILD_PRIVACY_URL]: () => json({ current: null }) });

    await h1('아동용 개인정보 안내');
    expect(
      fetchMock.mock.calls.map(([input]) =>
        input instanceof Request ? input.url : input.toString(),
      ),
    ).not.toContain(privacyPolicyVersionUrl('children'));
  });

  it('시행한 버전이 없으면(current: null) 준비 중과 처리방침 링크를 보인다', async () => {
    open('/privacy/children', { [CHILD_PRIVACY_URL]: () => json({ current: null }) });

    await h1('아동용 개인정보 안내');
    expect(
      screen.getByText(
        '아동용 개인정보 안내를 준비하고 있습니다. 그동안은 개인정보 처리방침을 확인해 주세요.',
      ),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: '개인정보 처리방침 보기' })).toBeDefined();
  });

  it('만 14세 미만 가입을 켜지 않은 사이트(404)는 사이트의 404 화면이다', async () => {
    open('/privacy/children', {});

    await h1('not found');
  });
});

describe('자동 목차', () => {
  // 서버(`PolicyContents`)가 넣어 주는 본문의 모양: 서문, 목차, id가 붙은 제목
  const sectioned =
    '<p>서문</p><nav data-kasl-toc="" aria-labelledby="kasl-toc-label"><details open>' +
    '<summary id="kasl-toc-label">목차</summary><ol>' +
    '<li><a href="#sec-처리-목적">처리 목적</a></li><li><a href="#sec-보유-기간">보유 기간</a></li>' +
    '</ol></details></nav><h2 id="sec-처리-목적">처리 목적</h2><p>가</p>' +
    '<h2 id="sec-보유-기간">보유 기간</h2><p>나</p>';

  it('목차 링크를 누르면 주소의 조각을 바꾸고 그 제목에 초점을 옮긴다(Tab 순서에는 넣지 않는다)', async () => {
    const { router } = open('/privacy', {
      [PRIVACY_POLICY_URL]: () => json(current({ renderedHtml: rendered(sectioned) })),
    });
    await h1('개인정보 처리방침');
    const toc = within(screen.getByRole('navigation', { name: '목차' }));

    fireEvent.click(toc.getByRole('link', { name: '보유 기간' }));

    const heading = screen.getByRole('heading', { level: 2, name: '보유 기간' });
    await waitFor(() => {
      expect(document.activeElement).toBe(heading);
    });
    expect(router.state.location.hash).toBe('#sec-보유-기간');
    expect(scrollIntoView).toHaveBeenCalledWith({ block: 'start' });
    expect(heading.getAttribute('tabindex')).toBe('-1');
    heading.blur();
    expect(heading.hasAttribute('tabindex')).toBe(false);
  });

  it('다른 페이지에서 조각이 붙은 주소로 오면 <h1>이 아니라 그 제목에 초점이 간다', async () => {
    const { router } = open('/privacy/1', {
      [privacyPolicyVersionUrl(1)]: () => json(version()),
      [PRIVACY_POLICY_URL]: () => json(current({ renderedHtml: rendered(sectioned) })),
    });
    await h1('개인정보 처리방침 (제1판)');

    await router.navigate('/privacy#sec-처리-목적');

    const heading = await screen.findByRole('heading', { level: 2, name: '처리 목적' });
    await waitFor(() => {
      expect(document.activeElement).toBe(heading);
    });
  });

  it('조각이 없는 이동은 <h1>에 초점이 간다', async () => {
    const { router } = open('/privacy/1', {
      [privacyPolicyVersionUrl(1)]: () => json(version()),
      [PRIVACY_POLICY_URL]: () => json(current({ renderedHtml: rendered(sectioned) })),
    });
    await h1('개인정보 처리방침 (제1판)');

    await router.navigate('/privacy');

    const title = await h1('개인정보 처리방침');
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
  });

  it('수정 키를 누른 채 누르면(새 탭 등) 브라우저에 맡긴다', async () => {
    const { router } = open('/privacy', {
      [PRIVACY_POLICY_URL]: () => json(current({ renderedHtml: rendered(sectioned) })),
    });
    await h1('개인정보 처리방침');

    fireEvent.click(screen.getByRole('link', { name: '처리 목적' }), { ctrlKey: true });

    expect(router.state.location.hash).toBe('');
  });
});

describe('변경 전후 비교 (/privacy/:version/comparison)', () => {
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
    open('/privacy', { [PRIVACY_POLICY_URL]: () => json(current()) });
    await screen.findByRole('heading', { level: 1 });
    expect(link()?.getAttribute('href')).toBe('/privacy/2/comparison');
    cleanup();

    open('/privacy/3', {
      [privacyPolicyVersionUrl(3)]: () =>
        json(version({ version: 3, status: 'SCHEDULED', previousVersion: 2 })),
    });
    await screen.findByRole('heading', { level: 1 });
    expect(link()?.textContent).toBe('이전 버전과 비교 (제2판)');
    expect(link()?.getAttribute('href')).toBe('/privacy/3/comparison');
    cleanup();

    // 첫 버전
    open('/privacy/1', { [privacyPolicyVersionUrl(1)]: () => json(version()) });
    await screen.findByRole('heading', { level: 1 });
    expect(link()).toBeNull();
  });

  it('제목에 문서 이름과 두 버전을 적고, 달라진 줄과 두 버전의 링크를 보인다', async () => {
    open('/privacy/2/comparison', { [privacyPolicyComparisonUrl(2)]: () => json(comparison()) });

    await h1('개인정보 처리방침 제2판과 제1판의 비교');
    await waitFor(() => {
      expect(document.title).toBe('개인정보 처리방침 제2판과 제1판의 비교 - KASL');
    });
    expect(screen.getByText(/^달라진 곳이 1곳 있습니다\./)).toBeDefined();
    const table = screen.getByRole('table', {
      name: '제1판(2025. 1. 2. 시행)과 제2판(2026. 8. 2. 시행)의 비교',
    });
    expect(table.querySelector('del')?.textContent).toBe('6개월');
    expect(table.querySelector('ins')?.textContent).toBe('1년');
    expect(screen.getByRole('link', { name: '제2판 전체 보기' }).getAttribute('href')).toBe(
      '/privacy',
    );
    expect(screen.getByRole('link', { name: '제1판 전체 보기' }).getAttribute('href')).toBe(
      '/privacy/1',
    );
  });

  it('시행 예정인 버전은 표 제목에서 시행 예정이라고 알린다', async () => {
    open('/privacy/2/comparison', {
      [privacyPolicyComparisonUrl(2)]: () => json(comparison('SCHEDULED')),
    });

    await h1('개인정보 처리방침 제2판과 제1판의 비교');
    expect(screen.getByRole('table', { name: /제2판\(2026\. 8\. 2\. 시행 예정\)/ })).toBeDefined();
  });

  it('첫 버전·초안·없는 버전(404)과 수가 아닌 버전 번호는 404 화면이다', async () => {
    open('/privacy/1/comparison', {});
    await h1('not found');
    cleanup();

    open('/privacy/abc/comparison', {});
    await h1('not found');
  });

  it('다른 언어의 화면: 문구는 그 언어이고, 문서의 글에는 lang을 붙인다', async () => {
    open('/en/privacy/2/comparison', {
      [`${privacyPolicyComparisonUrl(2)}?locale=en`]: () => json(comparison()),
    });

    await h1('Privacy Policy: version 2 compared with version 1');
    expect(screen.getByRole('checkbox', { name: 'Also show unchanged parts' })).toBeDefined();
    expect(document.querySelector('ins')?.closest('[lang]')?.getAttribute('lang')).toBe('ko');
    expect(screen.getByText('Changed').closest('[lang="ko"]')).toBeNull();
    expect(document.querySelector('[data-kasl-single-language]')?.textContent).toBe(
      'This page is only available in Korean',
    );
  });
});
