// @vitest-environment jsdom
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { SiteConfig } from '../src/config/site-config.ts';
import { renderPath } from '../src/prerender/index.tsx';
import { SignupLink } from '../src/member/index.ts';
import { member } from '../src/member/site.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { defineSite } from '../src/site/define.ts';
import { createSitePublicApp } from '../src/site/public.tsx';
import { track, unmountAll } from './mounted.ts';

/*
 * 기본 배치의 머리글과 바닥글에 보이는 사이트 이름. 관리자가 사이트 설정에서 바꾼 이름(서버가 첫 HTML의 메타에 적는다)이
 * 빌드에 든 이름보다 먼저다. 미리 만든 HTML 위에 이을 때 어긋나지 않아야 한다.
 */

const config: SiteConfig = {
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
  theme: { dark: 'off' },
  imageSlots: {},
};
const app = createSitePublicApp(
  defineSite({
    name: (locale) => (locale === 'en' ? 'Built-in name' : '빌드에 든 이름'),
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
  { config },
);
const header = () => within(screen.getByRole('banner')).getAllByRole('link')[0]?.textContent;
const footer = () => screen.getByRole('contentinfo').querySelector('p')?.textContent;

function mount(
  path: string,
  served: string | null,
  html?: string,
  others: Readonly<Record<string, string>> = {},
): void {
  window.history.replaceState(null, '', path);
  document.head.innerHTML =
    served === null
      ? ''
      : `<meta name="kasl-site-name" content="${served}">` +
        Object.entries(others)
          .map(([locale, name]) => `<meta name="kasl-site-name-${locale}" content="${name}">`)
          .join('');
  const root = document.createElement('div');
  root.id = 'root';
  if (html !== undefined) {
    root.setAttribute('data-kasl-render', 'prerender');
    root.innerHTML = html;
  }
  document.body.append(root);
  act(() => {
    track(app.mount());
  });
}

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  vi.stubGlobal(
    'fetch',
    vi.fn(() => Promise.resolve(new Response(null, { status: 404 }))),
  );
});

afterEach(() => {
  unmountAll();
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('머리글과 바닥글의 사이트 이름', () => {
  it('서버가 준 이름이 있으면 머리글·바닥글과 제목이 그 이름이다', async () => {
    mount('/about', '하늘 협회');

    await waitFor(() => {
      expect(header()).toBe('하늘 협회');
    });
    expect(footer()).toBe('하늘 협회');
    expect(document.title).toBe('소개 - 하늘 협회');
  });

  it('서버가 채우지 않은 HTML(개발 서버)이면 빌드에 든 이름이다', async () => {
    mount('/about', null);

    await waitFor(() => {
      expect(header()).toBe('빌드에 든 이름');
    });
    expect(footer()).toBe('빌드에 든 이름');
  });

  it('서버의 이름이 비었으면 머리글의 링크를 비우지 않고 빌드에 든 이름을 쓴다', async () => {
    mount('/about', '');

    await waitFor(() => {
      expect(header()).toBe('빌드에 든 이름');
    });
  });

  it('미리 만든 HTML 위에 이을 때 hydration 오류 없이 서버의 이름으로 바뀐다', async () => {
    const html = await renderPath(app, '/about');
    expect(html).toContain('빌드에 든 이름');

    const errors = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    mount('/about', '하늘 협회', html);

    await waitFor(() => {
      expect(header()).toBe('하늘 협회');
    });
    expect(footer()).toBe('하늘 협회');
    // 한 프로세스에서 서버 렌더러와 브라우저 렌더러를 함께 쓴 데서 나는 경고만 뺀다(배포에서는 따로 돈다)
    const reported = errors.mock.calls.filter(
      ([first]) => !String(first).startsWith('Detected multiple renderers concurrently'),
    );
    expect(reported).toEqual([]);
  });

  it('화면에서 다른 언어로 옮겨 가면 서버가 준 그 언어의 이름을 쓰고, 돌아오면 앞 언어의 이름이다', async () => {
    mount('/about', '하늘 협회', undefined, { en: 'Sky Association' });
    await waitFor(() => {
      expect(header()).toBe('하늘 협회');
    });

    fireEvent.click(screen.getByRole('link', { name: 'English' }));
    await waitFor(() => {
      expect(header()).toBe('Sky Association');
    });
    expect(footer()).toBe('Sky Association');
    await waitFor(() => {
      expect(document.title).toBe('소개 - Sky Association');
    });

    fireEvent.click(screen.getByRole('link', { name: '한국어' }));
    await waitFor(() => {
      expect(header()).toBe('하늘 협회');
    });
  });

  it('다른 언어의 이름이 비었으면 머리글은 빌드에 든 그 언어의 이름이고 제목에는 이름을 붙이지 않는다', async () => {
    mount('/about', '', undefined, { en: '' });
    await waitFor(() => {
      expect(header()).toBe('빌드에 든 이름');
    });

    fireEvent.click(screen.getByRole('link', { name: 'English' }));
    await waitFor(() => {
      expect(header()).toBe('Built-in name');
    });
    await waitFor(() => {
      expect(document.title).toBe('소개');
    });
  });

  it('영어 주소로 열면 서버가 준 영어 이름이다', async () => {
    mount('/en/about', 'Sky Association');

    await waitFor(() => {
      expect(header()).toBe('Sky Association');
    });
  });
});

describe('이용약관을 만들 수 없는 사이트의 이용약관 링크', () => {
  const site = createSitePublicApp(
    defineSite({
      name: '하늘 협회',
      routes: [],
      footer: {
        links: [
          { path: '/terms', label: '이용약관' },
          { path: '/privacy', label: '개인정보처리방침' },
        ],
      },
    }),
    { config },
  );
  const open = (noTerms: boolean, html?: string) => {
    window.history.replaceState(null, '', '/site-map');
    document.head.innerHTML = noTerms ? '<meta name="kasl-no-terms" content="true">' : '';
    const root = document.createElement('div');
    root.id = 'root';
    if (html !== undefined) {
      root.setAttribute('data-kasl-render', 'prerender');
      root.innerHTML = html;
    }
    document.body.append(root);
    act(() => {
      track(site.mount());
    });
  };
  const count = (name: string) => screen.queryAllByRole('link', { name }).length;

  it('서버가 없다고 적으면 바닥글과 사이트맵에서 빠지고 다른 링크는 남는다', async () => {
    const html = await renderPath(site, '/site-map');
    expect(html).toContain('이용약관');
    const errors = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    open(true, html);

    await waitFor(() => {
      expect(count('이용약관')).toBe(0);
    });
    expect(count('개인정보처리방침')).toBe(2);
    expect(
      errors.mock.calls.filter(
        ([first]) => !String(first).startsWith('Detected multiple renderers concurrently'),
      ),
    ).toEqual([]);
  });

  it('적지 않으면 바닥글과 사이트맵에 그대로 있다', async () => {
    open(false);

    await waitFor(() => {
      expect(count('이용약관')).toBe(2);
    });
  });
});

describe('방문자의 회원 가입을 받지 않는 사이트의 회원 가입 링크', () => {
  const site = createSitePublicApp(
    defineSite({ name: '하늘 협회', routes: [], modules: [member()] }),
    { config },
  );
  const open = (closed: boolean, html?: string) => {
    window.history.replaceState(null, '', '/member/login');
    document.head.innerHTML = closed ? '<meta name="kasl-no-signup" content="true">' : '';
    const root = document.createElement('div');
    root.id = 'root';
    if (html !== undefined) {
      root.setAttribute('data-kasl-render', 'prerender');
      root.innerHTML = html;
    }
    document.body.append(root);
    act(() => {
      track(site.mount());
    });
  };
  const signupLinks = () => screen.queryAllByRole('link', { name: '회원 가입' }).length;

  it('미리 만든 로그인 화면에 이을 때 hydration 오류 없이 머리글과 본문에서 빠지고 로그인 링크는 남는다', async () => {
    const html = await renderPath(site, '/member/login');
    // 이은 뒤에 빼기 전까지 스타일이 숨길 수 있게 두 자리 모두 표시가 있다
    expect(html.match(/data-kasl-signup-entry/g)).toHaveLength(2);
    const errors = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    open(true, html);

    await waitFor(() => {
      expect(signupLinks()).toBe(0);
    });
    expect(screen.queryByText(/처음 오셨나요/)).toBeNull();
    expect(within(screen.getByRole('banner')).getByRole('link', { name: '로그인' })).toBeTruthy();
    expect(
      errors.mock.calls.filter(
        ([first]) => !String(first).startsWith('Detected multiple renderers concurrently'),
      ),
    ).toEqual([]);
  });

  it('새로 그리는 화면은 처음부터 링크를 그리지 않는다', () => {
    open(true);
    expect(signupLinks()).toBe(0);
  });

  it('사이트가 자기 화면에 둔 `SignupLink`도 첫 HTML부터 숨길 수 있게 표시가 있고, 이은 뒤에 빠진다', async () => {
    const own = createSitePublicApp(
      defineSite({
        name: '하늘 협회',
        routes: [
          {
            path: '/start',
            page: () => (
              <>
                <PageHeading>시작하기</PageHeading>
                <SignupLink className="start">가입하고 시작하기</SignupLink>
              </>
            ),
            render: 'prerender',
            title: '시작하기',
            description: '시작하기',
          },
        ],
        modules: [member()],
      }),
      { config },
    );
    const html = await renderPath(own, '/start');
    const template = document.createElement('div');
    template.innerHTML = html;
    const link = template.querySelector('a.start');
    expect(link?.getAttribute('href')).toBe('/member/signup');
    expect(link?.hasAttribute('data-kasl-signup-entry')).toBe(true);

    window.history.replaceState(null, '', '/start');
    document.head.innerHTML = '<meta name="kasl-no-signup" content="true">';
    const root = document.createElement('div');
    root.id = 'root';
    root.setAttribute('data-kasl-render', 'prerender');
    root.innerHTML = html;
    document.body.append(root);
    act(() => {
      track(own.mount());
    });
    await waitFor(() => {
      expect(screen.queryByRole('link', { name: '가입하고 시작하기' })).toBeNull();
    });
    expect(screen.getByRole('heading', { name: '시작하기' })).toBeDefined();
  });

  it('가입을 받는 사이트에는 머리글과 로그인 화면에 그대로 있다', async () => {
    open(false);

    await waitFor(() => {
      expect(signupLinks()).toBe(2);
    });
  });
});
