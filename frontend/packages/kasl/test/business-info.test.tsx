// @vitest-environment jsdom
import { act, cleanup, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { INITIAL_DATA_ELEMENT_ID } from '../src/api/query.ts';
import type { PublicBusinessInfo } from '../src/api/types.ts';
import type { SiteConfig } from '../src/config/site-config.ts';
import { renderPath } from '../src/prerender/index.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { SafePurchaseNotice } from '../src/site/BusinessInfo.tsx';
import { defineSite } from '../src/site/define.ts';
import { createSitePublicApp } from '../src/site/public.tsx';
import { track, unmountAll } from './mounted.ts';

/*
 * 푸터의 사업자 정보와 구매안전서비스 표시(전자상거래법 제10조 ①, 제13조 ①, 제24조 ②). 물건이나 유료 서비스를 파는 사이트에만 있고,
 * 값은 관리자가 적었을 때만 첫 HTML에 실려 온다.
 */

const INFO: PublicBusinessInfo = {
  tradeName: '데모재단',
  representative: '김하늘',
  address: '서울특별시 중구 세종대로 110',
  complaintAddress: null,
  phone: '02-0000-0000',
  email: 'help@example.org',
  registrationNumber: '123-45-67891',
  mailOrder: { exempt: false, number: '제2026-서울중구-0000호', agency: '서울특별시 중구청' },
  hostingProvider: '견본호스팅',
  purchaseSafety: {
    provider: '견본페이',
    registrationNumber: '02-004-00000',
    url: 'https://example.org/escrow',
  },
};

function createApp(sells: boolean) {
  const config: SiteConfig = {
    i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
    theme: { dark: 'off' },
    imageSlots: {},
    ...(sells ? { sells: true } : {}),
  };
  return createSitePublicApp(
    defineSite({
      name: () => '데모재단',
      routes: [
        {
          path: '/about',
          page: () => (
            <>
              <PageHeading>소개</PageHeading>
              <SafePurchaseNotice />
            </>
          ),
          render: 'prerender',
          title: '소개',
          description: '소개',
        },
      ],
    }),
    { config },
  );
}

function mount(app: ReturnType<typeof createApp>, path: string, seed: unknown, html?: string) {
  window.history.replaceState(null, '', path);
  const root = document.createElement('div');
  root.id = 'root';
  if (html !== undefined) {
    root.setAttribute('data-kasl-render', 'prerender');
    root.innerHTML = html;
  }
  document.body.append(root);
  if (seed !== undefined) {
    const script = document.createElement('script');
    script.type = 'application/json';
    script.id = INITIAL_DATA_ELEMENT_ID;
    script.textContent = JSON.stringify({ queries: [seed] });
    document.body.append(script);
  }
  act(() => {
    track(app.mount());
  });
}

const seedOf = (info: PublicBusinessInfo | null, url = '/api/public/business-info') => ({
  url,
  data: { info },
});
const place = () =>
  screen.getByRole('contentinfo').querySelector<HTMLElement>('[data-kasl-business-info]');
const requests = () =>
  vi
    .mocked(fetch)
    .mock.calls.map(([input]) => (input instanceof Request ? input.url : String(input)));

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
  window.history.replaceState(null, '', '/');
});

describe('푸터의 사업자 정보', () => {
  it('팔지 않는 사이트에는 자리도, 값도, 요청도 없다', async () => {
    const app = createApp(false);
    expect(await renderPath(app, '/about')).not.toContain('data-kasl-business-info');

    mount(app, '/about', seedOf(INFO));

    await screen.findByRole('heading', { name: '소개' });
    expect(place()).toBeNull();
    expect(document.body.textContent).not.toMatch(/사업자등록번호|구매안전서비스/);
    expect(requests().filter((url) => url.includes('business-info'))).toEqual([]);
  });

  it('파는 사이트의 미리 만든 HTML에는 빈 자리만 있고, 첫 HTML에 실려 온 값을 hydration 오류 없이 그린다', async () => {
    const app = createApp(true);
    const html = await renderPath(app, '/about');
    expect(html).toContain('data-kasl-business-info');
    expect(html).not.toContain('사업자등록번호');
    const errors = vi.spyOn(console, 'error').mockImplementation(() => undefined);

    mount(app, '/about', seedOf(INFO), html);

    await waitFor(() => {
      expect(place()?.textContent).toContain('123-45-67891');
    });
    // 한 프로세스에서 서버 렌더러와 브라우저 렌더러를 함께 쓴 데서 나는 경고만 뺀다(배포에서는 따로 돈다)
    expect(
      errors.mock.calls.filter(
        ([first]) => !String(first).startsWith('Detected multiple renderers concurrently'),
      ),
    ).toEqual([]);
  });

  it('상호부터 호스팅서비스 제공자까지 표시하고, 전화·메일·사업자정보 확인을 링크로 준다', async () => {
    mount(createApp(true), '/about', seedOf(INFO));

    await waitFor(() => {
      expect(place()?.textContent).toContain('김하늘');
    });
    const info = within(place() as HTMLElement);
    const terms = info.getAllByRole('term').map((term) => term.textContent);
    expect(terms).toEqual([
      '상호',
      '대표자',
      '주소',
      '전화',
      '전자우편',
      '사업자등록번호',
      '통신판매업 신고',
      '호스팅서비스 제공자',
      '제공 사업자',
      '전자금융업 등록번호',
    ]);
    expect(info.getByText('제2026-서울중구-0000호 (서울특별시 중구청)')).toBeDefined();
    const href = (name: RegExp | string) => info.getByRole('link', { name }).getAttribute('href');
    expect(href('02-0000-0000')).toBe('tel:0200000000');
    expect(href('help@example.org')).toBe('mailto:help@example.org');
    expect(href(/^사업자정보 확인/)).toBe('https://www.ftc.go.kr/bizCommPop.do?wrkr_no=1234567891');
    expect(href(/^가입 사실 확인/)).toBe('https://example.org/escrow');
  });

  it('신고 면제는 그렇게 표시하고, 아직 신고하지 않았거나 구매안전서비스 대상이 아니면 그 줄이 없다', async () => {
    mount(
      createApp(true),
      '/about',
      seedOf({
        ...INFO,
        mailOrder: { exempt: true, number: null, agency: null },
        purchaseSafety: null,
      }),
    );
    await waitFor(() => {
      expect(place()?.textContent).toContain('신고 면제 대상');
    });
    expect(document.body.textContent).not.toContain('구매안전서비스');

    unmountAll();
    document.body.replaceChildren();
    mount(createApp(true), '/about', seedOf({ ...INFO, mailOrder: null }));
    await waitFor(() => {
      expect(place()?.textContent).toContain('김하늘');
    });
    expect(place()?.textContent).not.toContain('통신판매업');
  });

  it('다른 언어의 화면은 이름을 그 언어로 적고 한국어로 적은 값에 lang을 붙인다', async () => {
    mount(createApp(true), '/en/about', seedOf(INFO, '/api/public/business-info?locale=en'));

    await waitFor(() => {
      expect(place()?.textContent).toContain('Representative');
    });
    const value = within(place() as HTMLElement).getByText('김하늘');
    expect(value.closest('[lang]')?.getAttribute('lang')).toBe('ko');
    expect(screen.getAllByText('Representative')[0]?.closest('[lang="ko"]')).toBeNull();
  });
});

describe('결제 화면의 구매안전서비스 고지 (SafePurchaseNotice)', () => {
  it('제공 사업자와 확인 주소에 더해, 등록 여부를 확인하는 금융감독원 주소를 알린다', async () => {
    mount(createApp(true), '/about', seedOf(INFO));

    const notice = within(
      await within(screen.getByRole('main')).findByRole('group', { name: '구매안전서비스' }),
    );
    expect(notice.getByText('견본페이')).toBeDefined();
    expect(
      notice.getByRole('link', { name: /^https:\/\/www\.fss\.or\.kr/ }).getAttribute('href'),
    ).toBe('https://www.fss.or.kr');
  });

  it('소비자피해보상보험이면 등록번호와 금융감독원 안내가 없다', async () => {
    mount(
      createApp(true),
      '/about',
      seedOf({
        ...INFO,
        purchaseSafety: {
          provider: '견본보험',
          registrationNumber: null,
          url: 'https://example.org/insurance',
        },
      }),
    );

    const notice = await within(screen.getByRole('main')).findByRole('group', {
      name: '구매안전서비스',
    });
    expect(notice.textContent).toContain('견본보험');
    expect(notice.textContent).not.toMatch(/등록번호|금융감독원/);
  });
});
